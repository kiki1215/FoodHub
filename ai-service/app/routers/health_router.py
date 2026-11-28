from fastapi import APIRouter, Depends
from sqlalchemy import text
from sqlalchemy.orm import Session

from app.database.session import get_db
from app.schemas.recommendation import ApiResponseSchema
from app.services.recommender_service import detect_current_time_slot

router = APIRouter(tags=["health-controller"])


@router.get(
    "/api/recommendations/health",
    response_model=ApiResponseSchema,
    summary="Kiểm tra trạng thái hoạt động AI Service và kết nối ai_db (qua Gateway)",
)
@router.get(
    "/health",
    response_model=ApiResponseSchema,
    summary="Kiểm tra trạng thái hoạt động nội bộ AI Service",
)
def health_check(db: Session = Depends(get_db)):
    db.execute(text("SELECT 1"))
    return ApiResponseSchema(
        success=True,
        message="AI Service đang hoạt động ổn định",
        data={
            "service": "ai-service",
            "status": "UP",
            "engine": "scikit-learn-tfidf-hybrid",
            "currentTimeSlot": detect_current_time_slot(),
        },
    )
