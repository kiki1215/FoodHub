from typing import Optional
from fastapi import APIRouter, Depends, Header, HTTPException, Query, status
from sqlalchemy.orm import Session

from app.database.session import get_db
from app.schemas.recommendation import (
    ApiResponseSchema,
    InteractionCreateRequest,
    InternalBatchInteractionRequest,
)
from app.services.recommender_service import recommender_service

router = APIRouter(tags=["recommendation-controller"])


def _require_gateway_user_id(x_user_id: Optional[str]) -> int:
    if not x_user_id or not x_user_id.strip():
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Thiếu thông tin người dùng xác thực từ API Gateway",
        )
    try:
        uid = int(x_user_id.strip())
        if uid <= 0:
            raise ValueError()
        return uid
    except ValueError:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Mã người dùng xác thực không hợp lệ",
        )


@router.post(
    "/api/recommendations/interactions",
    status_code=status.HTTP_201_CREATED,
    response_model=ApiResponseSchema,
    summary="Ghi nhận tương tác người dùng (VIEW_PRODUCT, CLICK_PRODUCT, ADD_TO_CART, PURCHASE)",
)
def track_interaction(
    payload: InteractionCreateRequest,
    x_user_id: Optional[str] = Header(default=None, alias="X-User-Id"),
    db: Session = Depends(get_db),
):
    """
    Ghi nhận tương tác người dùng (VIEW_PRODUCT, CLICK_PRODUCT, ADD_TO_CART, PURCHASE).
    Bắt buộc lấy User ID từ Header X-User-Id đã được API Gateway xác thực (chống giả mạo).
    """
    user_id = _require_gateway_user_id(x_user_id)
    saved = recommender_service.record_interaction(
        db=db,
        user_id=user_id,
        product_id=payload.productId,
        event_type=payload.eventType.value,
    )
    return ApiResponseSchema(
        success=True,
        message="Ghi nhận tương tác người dùng thành công",
        data={
            "id": saved.id,
            "userId": saved.user_id,
            "productId": saved.product_id,
            "eventType": saved.event_type,
            "timeSlot": saved.time_slot,
        },
    )


@router.get(
    "/api/recommendations/me",
    response_model=ApiResponseSchema,
    summary="Lấy danh sách gợi ý món ăn cá nhân hóa (Hybrid) cho người dùng đang đăng nhập",
)
def get_my_recommendations(
    limit: int = Query(default=4, ge=1, le=20),
    timeSlot: Optional[str] = Query(default=None),
    x_user_id: Optional[str] = Header(default=None, alias="X-User-Id"),
    db: Session = Depends(get_db),
):
    """
    Gợi ý món ăn cá nhân hóa cho khách hàng đang đăng nhập (lấy User ID từ X-User-Id).
    Nếu khách mới chưa có lịch sử -> tự động xử lý Cold-Start theo khung giờ.
    """
    user_id = _require_gateway_user_id(x_user_id)
    result = recommender_service.recommend_for_user(
        db=db, user_id=user_id, limit=limit, time_slot=timeSlot
    )
    return ApiResponseSchema(
        success=True,
        message="Lấy danh sách gợi ý cá nhân hóa thành công",
        data=result.model_dump(),
    )


@router.get(
    "/api/recommendations/users/{user_id}",
    response_model=ApiResponseSchema,
    summary="Lấy danh sách gợi ý món ăn theo User ID (chính chủ hoặc ADMIN)",
)
def get_user_recommendations(
    user_id: int,
    limit: int = Query(default=4, ge=1, le=20),
    timeSlot: Optional[str] = Query(default=None),
    x_user_id: Optional[str] = Header(default=None, alias="X-User-Id"),
    x_user_role: Optional[str] = Header(default=None, alias="X-User-Role"),
    db: Session = Depends(get_db),
):
    """
    Gợi ý món ăn theo User ID (chỉ chính chủ hoặc ADMIN mới được phép truy xuất).
    """
    caller_id = _require_gateway_user_id(x_user_id)
    is_admin = (x_user_role or "").strip().upper() == "ADMIN"
    if caller_id != user_id and not is_admin:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Bạn không có quyền xem danh sách gợi ý của người dùng khác",
        )
    result = recommender_service.recommend_for_user(
        db=db, user_id=user_id, limit=limit, time_slot=timeSlot
    )
    return ApiResponseSchema(
        success=True,
        message="Lấy danh sách gợi ý theo người dùng thành công",
        data=result.model_dump(),
    )


@router.get(
    "/api/recommendations/time-based",
    response_model=ApiResponseSchema,
    summary="Gợi ý món ăn theo khung giờ truy cập (Cold-Start cho khách vãng lai)",
)
def get_time_based_recommendations(
    limit: int = Query(default=4, ge=1, le=20),
    timeSlot: Optional[str] = Query(default=None),
):
    """
    Gợi ý món ăn theo khung giờ truy cập (dành cho Guest hoặc chế độ Cold-Start).
    """
    result = recommender_service.recommend_for_time_slot(limit=limit, time_slot=timeSlot)
    return ApiResponseSchema(
        success=True,
        message="Lấy danh sách gợi ý theo khung giờ thành công",
        data=result.model_dump(),
    )


@router.get(
    "/api/recommendations/similar/{product_id}",
    response_model=ApiResponseSchema,
    summary="Gợi ý món ăn tương tự / ăn kèm theo Product ID bằng TF-IDF Cosine Similarity",
)
def get_similar_recommendations(
    product_id: int,
    limit: int = Query(default=4, ge=1, le=20),
    timeSlot: Optional[str] = Query(default=None),
):
    """
    Gợi ý món ăn tương tự / ăn kèm theo Product ID bằng Scikit-learn TF-IDF Cosine Similarity.
    """
    result = recommender_service.recommend_similar_products(
        product_id=product_id, limit=limit, time_slot=timeSlot
    )
    return ApiResponseSchema(
        success=True,
        message="Lấy danh sách món ăn tương tự thành công",
        data=result.model_dump(),
    )


# ==================== INTERNAL SERVICE-TO-SERVICE API ====================
@router.post(
    "/internal/ai/interactions/batch",
    response_model=ApiResponseSchema,
    tags=["internal-ai-controller"],
    summary="Đồng bộ hàng loạt sự kiện PURCHASE từ Order Service (nội bộ)",
)
def record_internal_batch(
    payload: InternalBatchInteractionRequest,
    db: Session = Depends(get_db),
):
    """
    API nội bộ để Order Service đồng bộ sự kiện PURCHASE sau khi đặt hàng thành công.
    Không public qua API Gateway.
    """
    entries = [
        (it.userId, it.productId, it.eventType.value, it.quantity)
        for it in payload.items
    ]
    count = recommender_service.record_batch_interactions(db=db, entries=entries)
    return ApiResponseSchema(
        success=True,
        message="Đồng bộ tương tác đơn hàng nội bộ thành công",
        data={"recordedCount": count},
    )
