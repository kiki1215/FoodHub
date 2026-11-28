from enum import Enum
from typing import Any, List, Optional
from pydantic import BaseModel, Field


class InteractionType(str, Enum):
    VIEW_PRODUCT = "VIEW_PRODUCT"
    CLICK_PRODUCT = "CLICK_PRODUCT"
    ADD_TO_CART = "ADD_TO_CART"
    PURCHASE = "PURCHASE"


class TimeSlot(str, Enum):
    MORNING = "MORNING"
    LUNCH = "LUNCH"
    AFTERNOON = "AFTERNOON"
    DINNER = "DINNER"


class InteractionCreateRequest(BaseModel):
    productId: int = Field(..., gt=0, description="ID món ăn khách hàng tương tác")
    eventType: InteractionType = Field(..., description="Loại hành vi tương tác")


class InternalBatchInteractionItem(BaseModel):
    userId: int = Field(..., gt=0)
    productId: int = Field(..., gt=0)
    eventType: InteractionType = InteractionType.PURCHASE
    quantity: int = Field(default=1, ge=1, le=99)


class InternalBatchInteractionRequest(BaseModel):
    items: List[InternalBatchInteractionItem]


class RecommendationItem(BaseModel):
    productId: int
    score: float
    reason: str


class RecommendationListData(BaseModel):
    strategy: str
    timeSlot: str
    items: List[RecommendationItem]


class ApiResponseSchema(BaseModel):
    success: bool
    message: str
    data: Optional[Any] = None
