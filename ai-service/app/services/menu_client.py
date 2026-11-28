import logging
import os
import time
from typing import Any, Dict, List
import httpx

logger = logging.getLogger("foodhub.ai.menu_client")

MENU_SERVICE_URL = os.getenv("MENU_SERVICE_URL", "http://localhost:8082").rstrip("/")
CACHE_TTL_SECONDS = 30.0


class MenuCatalogClient:
    """
    Lấy danh sách món đang kinh doanh (AVAILABLE) và món bán chạy từ Menu Service
    để xây dựng ma trận TF-IDF (Content-Based) và xử lý Cold-Start.
    Có cache ngắn hạn (30s) để đảm bảo phản hồi cực nhanh (< 100ms).
    """

    def __init__(self) -> None:
        self._catalog_cache: List[Dict[str, Any]] = []
        self._cache_expiry: float = 0.0

    def get_available_products(self) -> List[Dict[str, Any]]:
        now = time.monotonic()
        if self._catalog_cache and now < self._cache_expiry:
            return self._catalog_cache

        url = f"{MENU_SERVICE_URL}/api/products"
        try:
            with httpx.Client(timeout=1.2) as client:
                resp = client.get(
                    url,
                    params={"status": "AVAILABLE", "page": 0, "size": 50, "sortBy": "soldCount", "sortDir": "desc"},
                )
                resp.raise_for_status()
                payload = resp.json()
                items = payload.get("data", {}).get("content", [])
                if isinstance(items, list):
                    self._catalog_cache = items
                    self._cache_expiry = now + CACHE_TTL_SECONDS
                    return items
        except Exception as exc:
            logger.warning("Không thể đồng bộ thực đơn từ Menu Service: %s", exc)

        return self._catalog_cache

    def get_best_sellers_by_timeslot(self, time_slot: str, limit: int = 8) -> List[Dict[str, Any]]:
        url = f"{MENU_SERVICE_URL}/internal/products/best-sellers"
        try:
            with httpx.Client(timeout=1.2) as client:
                resp = client.get(url, params={"limit": limit, "timeSlot": time_slot})
                resp.raise_for_status()
                payload = resp.json()
                items = payload.get("data", [])
                if isinstance(items, list) and items:
                    return items
        except Exception as exc:
            logger.warning("Lỗi gọi internal best-sellers từ Menu Service: %s", exc)

        # Fallback từ cache sản phẩm sẵn có nếu cần
        cached = self.get_available_products()
        sorted_cached = sorted(cached, key=lambda p: int(p.get("soldCount") or 0), reverse=True)
        return sorted_cached[:limit]


menu_catalog_client = MenuCatalogClient()
