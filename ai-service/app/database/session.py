import os
from urllib.parse import quote_plus
from sqlalchemy import create_engine
from sqlalchemy.orm import declarative_base, sessionmaker

DB_HOST = os.getenv("DB_HOST", os.getenv("POSTGRES_HOST", "localhost"))
DB_PORT = os.getenv("DB_PORT", os.getenv("POSTGRES_PORT", "5432"))
AI_DB_NAME = os.getenv("AI_DB_NAME", "ai_db")
AI_DB_USER = os.getenv("AI_DB_USER", "ai_svc")
AI_DB_PASSWORD = os.getenv("AI_DB_PASSWORD", "ai_svc_pass_dev")

DATABASE_URL = (
    f"postgresql+psycopg2://{quote_plus(AI_DB_USER)}:{quote_plus(AI_DB_PASSWORD)}"
    f"@{DB_HOST}:{DB_PORT}/{AI_DB_NAME}"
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
