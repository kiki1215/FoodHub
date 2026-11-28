import os
from urllib.parse import quote_plus
from sqlalchemy import create_engine
from sqlalchemy.orm import declarative_base, sessionmaker

MYSQL_HOST = os.getenv("MYSQL_HOST", "localhost")
MYSQL_PORT = os.getenv("MYSQL_PORT", "3306")
AI_DB_NAME = os.getenv("AI_DB_NAME", "ai_db")
AI_DB_USER = os.getenv("AI_DB_USER", "ai_svc")
AI_DB_PASSWORD = os.getenv("AI_DB_PASSWORD", "ai_svc_pass_dev")

DATABASE_URL = (
    f"mysql+pymysql://{quote_plus(AI_DB_USER)}:{quote_plus(AI_DB_PASSWORD)}"
    f"@{MYSQL_HOST}:{MYSQL_PORT}/{AI_DB_NAME}?charset=utf8mb4"
)

engine = create_engine(
    DATABASE_URL,
    pool_pre_ping=True,
    pool_recycle=1800,
    pool_size=5,
    max_overflow=10,
)

SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)
Base = declarative_base()


def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()
