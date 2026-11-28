from datetime import datetime
from sqlalchemy import BigInteger, Column, DateTime, Index, String
from app.database.session import Base


class UserInteraction(Base):
    __tablename__ = "user_interactions"

    id = Column(BigInteger, primary_key=True, autoincrement=True)
    user_id = Column(BigInteger, nullable=False, index=True)
    product_id = Column(BigInteger, nullable=False, index=True)
    event_type = Column(String(30), nullable=False)
    time_slot = Column(String(20), nullable=False)
    created_at = Column(DateTime, nullable=False, default=datetime.now)

    __table_args__ = (
        Index("idx_ai_user_created", "user_id", "created_at"),
        Index("idx_ai_product_event", "product_id", "event_type"),
    )
