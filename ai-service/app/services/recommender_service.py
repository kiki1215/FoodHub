from datetime import datetime
import math
from typing import Any, Dict, List, Optional, Tuple
import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics.pairwise import cosine_similarity
from sqlalchemy.orm import Session

from app.models.interaction import UserInteraction
from app.schemas.recommendation import RecommendationItem, RecommendationListData
from app.services.menu_client import menu_catalog_client

# ==============================================================================
# TRỌNG SỐ HÀNH VI & CÔNG THỨC TÍNH ĐIỂM KẾT HỢP (HYBRID SCORING)
# ==============================================================================
# 1. Trọng số hành vi (PURCHASE > ADD_TO_CART > CLICK_PRODUCT > VIEW_PRODUCT):
EVENT_WEIGHTS: Dict[str, float] = {
    "PURCHASE": 5.0,
    "ADD_TO_CART": 3.0,
    "CLICK_PRODUCT": 1.5,
    "VIEW_PRODUCT": 1.0,
}

# 2. Trọng số kết hợp 3 thành phần khi người dùng đã có lịch sử tương tác:
#    Score(u, i, t) = W_CONTENT * S_content(u, i)
#                   + W_BEHAVIOR * S_behavior(u, i)
#                   + W_TIME * S_time(i, t)
W_CONTENT = 0.45
W_BEHAVIOR = 0.35
W_TIME = 0.20

TIME_SLOT_LABELS = {
    "MORNING": "bữa sáng",
    "LUNCH": "bữa trưa",
    "AFTERNOON": "buổi chiều",
    "DINNER": "bữa tối",
}


def detect_current_time_slot(override_slot: Optional[str] = None) -> str:
    if override_slot:
        upper = override_slot.strip().upper()
        if upper in TIME_SLOT_LABELS:
            return upper
    hour = datetime.now().hour
    if 5 <= hour < 11:
        return "MORNING"
    if 11 <= hour < 14:
        return "LUNCH"
    if 14 <= hour < 18:
        return "AFTERNOON"
    return "DINNER"


def _compute_time_score(product_meal_tag: Optional[str], current_slot: str) -> float:
    tag = (product_meal_tag or "ALL_DAY").strip().upper()
    if tag == current_slot:
        return 1.0
    if tag == "ALL_DAY":
        return 0.65
    return 0.25


def _build_tfidf_similarity(products: List[Dict[str, Any]]) -> np.ndarray:
    """
    Xây dựng ma trận tương đồng Cosine dựa trên TfidfVectorizer (ngram 1-2)
    trên tổ hợp: Tên món (nhân đôi trọng số) + Danh mục (nhân đôi) + Mô tả.
    Giải quyết đồng thời bài toán Cold-Start cho MÓN ĂN MỚI (chưa có lượt mua).
    """
    if len(products) <= 1:
        return np.ones((len(products), len(products)), dtype=float)

    corpus: List[str] = []
    for p in products:
        name = str(p.get("name") or "")
        cat = str(p.get("categoryName") or "")
        desc = str(p.get("description") or "")
        meal_tag = str(p.get("mealTimeTag") or "")
        doc = f"{name} {name} {cat} {cat} {desc} {meal_tag}".strip().lower()
        corpus.append(doc if doc else "mon an foodhub")

    vectorizer = TfidfVectorizer(ngram_range=(1, 2), sublinear_tf=True)
    tfidf_matrix = vectorizer.fit_transform(corpus)
    return cosine_similarity(tfidf_matrix, tfidf_matrix)


class RecommenderService:
    def record_interaction(
        self,
        db: Session,
        user_id: int,
        product_id: int,
        event_type: str,
        time_slot: Optional[str] = None,
    ) -> UserInteraction:
        resolved_slot = detect_current_time_slot(time_slot)
        record = UserInteraction(
            user_id=user_id,
            product_id=product_id,
            event_type=event_type,
            time_slot=resolved_slot,
            created_at=datetime.now(),
        )
        db.add(record)
        db.commit()
        db.refresh(record)
        return record

    def record_batch_interactions(
        self,
        db: Session,
        entries: List[Tuple[int, int, str, int]],
    ) -> int:
        resolved_slot = detect_current_time_slot()
        now = datetime.now()
        created_count = 0
        for user_id, product_id, event_type, quantity in entries:
            repeat = min(max(quantity, 1), 5)
            for _ in range(repeat):
                db.add(
                    UserInteraction(
                        user_id=user_id,
                        product_id=product_id,
                        event_type=event_type,
                        time_slot=resolved_slot,
                        created_at=now,
                    )
                )
                created_count += 1
        db.commit()
        return created_count

    def recommend_for_time_slot(
        self,
        limit: int = 4,
        time_slot: Optional[str] = None,
    ) -> RecommendationListData:
        """
        Gợi ý theo khung giờ & mức độ phổ biến (cũng dùng cho Cold-Start khách mới).
        Chỉ trả về productId, score và reason.
        """
        slot = detect_current_time_slot(time_slot)
        slot_label = TIME_SLOT_LABELS.get(slot, "hôm nay")
        candidates = menu_catalog_client.get_best_sellers_by_timeslot(slot, limit=max(limit * 2, 8))

        if not candidates:
            return RecommendationListData(strategy="COLD_START_TIME_BASED", timeSlot=slot, items=[])

        max_sold = max(int(p.get("soldCount") or 1) for p in candidates) or 1
        scored: List[Tuple[int, float, str]] = []

        for p in candidates:
            pid = int(p["id"])
            sold = int(p.get("soldCount") or 0)
            pop_score = sold / max_sold
            t_score = _compute_time_score(p.get("mealTimeTag"), slot)
            final_score = round(0.65 * pop_score + 0.35 * t_score, 4)

            if (p.get("mealTimeTag") or "").upper() == slot:
                reason = f"Món bán chạy phù hợp cho {slot_label}"
            else:
                reason = "Món được đặt nhiều nhất tại FOODHUB"
            scored.append((pid, final_score, reason))

        scored.sort(key=lambda x: x[1], reverse=True)
        items = [
            RecommendationItem(productId=pid, score=sc, reason=rsn)
            for pid, sc, rsn in scored[:limit]
        ]
        return RecommendationListData(strategy="COLD_START_TIME_BASED", timeSlot=slot, items=items)

    def recommend_for_user(
        self,
        db: Session,
        user_id: int,
        limit: int = 4,
        time_slot: Optional[str] = None,
    ) -> RecommendationListData:
        """
        Gợi ý cá nhân hóa kết hợp 3 thành phần:
        Content-Based (TF-IDF Cosine) + Behavior-Based + Time-Based.
        Nếu user chưa có lịch sử trong ai_db -> chuyển sang Cold-Start theo khung giờ.
        """
        slot = detect_current_time_slot(time_slot)
        slot_label = TIME_SLOT_LABELS.get(slot, "hiện tại")

        history: List[UserInteraction] = (
            db.query(UserInteraction)
            .filter(UserInteraction.user_id == user_id)
            .order_by(UserInteraction.created_at.desc())
            .limit(150)
            .all()
        )

        if not history:
            return self.recommend_for_time_slot(limit=limit, time_slot=slot)

        products = menu_catalog_client.get_available_products()
        if not products:
            return RecommendationListData(strategy="HYBRID_PERSONALIZED", timeSlot=slot, items=[])

        id_to_idx = {int(p["id"]): idx for idx, p in enumerate(products)}
        now = datetime.now()

        # Tính điểm hành vi tích lũy P(u, j) có suy giảm theo thời gian & thưởng cùng khung giờ
        product_affinity: Dict[int, float] = {}
        purchased_ids = set()
        carted_ids = set()

        for ev in history:
            pid = int(ev.product_id)
            base_w = EVENT_WEIGHTS.get(ev.event_type, 1.0)
            if ev.event_type == "PURCHASE":
                purchased_ids.add(pid)
            elif ev.event_type == "ADD_TO_CART":
                carted_ids.add(pid)

            age_days = max(0.0, (now - ev.created_at).total_seconds() / 86400.0) if ev.created_at else 0.0
            recency_factor = 1.0 / (1.0 + 0.05 * age_days)
            slot_bonus = 1.25 if ev.time_slot == slot else 1.0

            product_affinity[pid] = product_affinity.get(pid, 0.0) + (base_w * recency_factor * slot_bonus)

        # Lọc các món có trong catalog hiện tại
        valid_affinities = {pid: val for pid, val in product_affinity.items() if pid in id_to_idx}
        if not valid_affinities:
            return self.recommend_for_time_slot(limit=limit, time_slot=slot)

        sim_matrix = _build_tfidf_similarity(products)
        max_log_beh = max(math.log1p(v) for v in valid_affinities.values()) or 1.0
        total_affinity = sum(valid_affinities.values()) or 1.0

        scored_items: List[Tuple[int, float, str]] = []
        for idx, prod in enumerate(products):
            pid = int(prod["id"])

            # 1. Content-Based score từ độ tương đồng TF-IDF với các món user từng tương tác
            weighted_sim = 0.0
            best_source_pid: Optional[int] = None
            best_sim_val = -1.0
            for hist_pid, weight in valid_affinities.items():
                h_idx = id_to_idx[hist_pid]
                sim_val = float(sim_matrix[idx, h_idx])
                weighted_sim += weight * sim_val
                if hist_pid != pid and sim_val > best_sim_val:
                    best_sim_val = sim_val
                    best_source_pid = hist_pid

            s_content = min(1.0, max(0.0, weighted_sim / total_affinity))

            # 2. Behavior-Based score
            raw_beh = valid_affinities.get(pid, 0.0)
            s_behavior = math.log1p(raw_beh) / max_log_beh if raw_beh > 0 else 0.0

            # 3. Time-Based score
            s_time = _compute_time_score(prod.get("mealTimeTag"), slot)

            # Tổng hợp theo công thức Hybrid
            total_score = round(
                W_CONTENT * s_content + W_BEHAVIOR * s_behavior + W_TIME * s_time,
                4,
            )

            # Sinh lý do gợi ý minh bạch bằng tiếng Việt
            if pid in purchased_ids:
                reason = "Món quen bạn từng đặt và yêu thích"
            elif pid in carted_ids:
                reason = "Món bạn đã quan tâm trong giỏ hàng"
            elif best_source_pid is not None and best_sim_val >= 0.18:
                src_cat = prod.get("categoryName") or "khẩu vị của bạn"
                reason = f"Tương đồng khẩu vị nhóm {src_cat}"
            elif s_time >= 1.0:
                reason = f"Gợi ý phù hợp cho {slot_label}"
            else:
                reason = "Phù hợp sở thích ẩm thực của bạn"

            scored_items.append((pid, total_score, reason))

        scored_items.sort(key=lambda x: x[1], reverse=True)
        result_items = [
            RecommendationItem(productId=pid, score=sc, reason=rsn)
            for pid, sc, rsn in scored_items[:limit]
        ]
        return RecommendationListData(strategy="HYBRID_PERSONALIZED", timeSlot=slot, items=result_items)

    def recommend_similar_products(
        self,
        product_id: int,
        limit: int = 4,
        time_slot: Optional[str] = None,
    ) -> RecommendationListData:
        """
        Gợi ý món tương tự / ăn kèm theo Product ID bằng TF-IDF Cosine Similarity + Time Context.
        Giải quyết luôn gợi ý cho món mới vừa thêm vào thực đơn.
        """
        slot = detect_current_time_slot(time_slot)
        products = menu_catalog_client.get_available_products()
        if not products:
            return RecommendationListData(strategy="CONTENT_SIMILAR", timeSlot=slot, items=[])

        id_to_idx = {int(p["id"]): idx for idx, p in enumerate(products)}
        if product_id not in id_to_idx:
            return self.recommend_for_time_slot(limit=limit, time_slot=slot)

        target_idx = id_to_idx[product_id]
        target_prod = products[target_idx]
        target_cat = target_prod.get("categoryName") or ""

        sim_matrix = _build_tfidf_similarity(products)
        scored: List[Tuple[int, float, str]] = []

        for idx, cand in enumerate(products):
            cid = int(cand["id"])
            if cid == product_id:
                continue

            c_sim = float(sim_matrix[target_idx, idx])
            t_score = _compute_time_score(cand.get("mealTimeTag"), slot)
            score = round(0.80 * c_sim + 0.20 * t_score, 4)

            cand_cat = cand.get("categoryName") or ""
            if cand_cat and cand_cat == target_cat:
                reason = f"Cùng nhóm {cand_cat} & hương vị tương đồng"
            elif t_score >= 1.0:
                reason = f"Món ăn kèm hợp {TIME_SLOT_LABELS.get(slot, 'bữa ăn')}"
            else:
                reason = "Gợi ý kết hợp thêm cho bữa ăn"

            scored.append((cid, score, reason))

        scored.sort(key=lambda x: x[1], reverse=True)
        items = [
            RecommendationItem(productId=cid, score=sc, reason=rsn)
            for cid, sc, rsn in scored[:limit]
        ]
        return RecommendationListData(strategy="CONTENT_SIMILAR", timeSlot=slot, items=items)


recommender_service = RecommenderService()
