import logging
from contextlib import asynccontextmanager
from fastapi import FastAPI, HTTPException, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.database.session import Base, engine
import app.models.interaction  # noqa: F401 - đăng ký bảng SQLAlchemy
from app.routers import health_router, recommendation_router

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
)
logger = logging.getLogger("foodhub.ai")


@asynccontextmanager
async def lifespan(_app: FastAPI):
    Base.metadata.create_all(bind=engine)
    logger.info("Đã khởi tạo schema bảng user_interactions trong PostgreSQL ai_db.")
    yield


app = FastAPI(
    title="FOODHUB - AI Recommendation Service",
    version="1.0",
    description="Dịch vụ gợi ý món ăn cá nhân hóa bằng FastAPI & Scikit-learn (TF-IDF Cosine + Behavior + Time-Slot)",
    servers=[
        {"url": "http://localhost:8080", "description": "FOODHUB API Gateway"},
    ],
    lifespan=lifespan,
)


@app.exception_handler(HTTPException)
async def http_exception_handler(_request: Request, exc: HTTPException):
    return JSONResponse(
        status_code=exc.status_code,
        content={
            "success": False,
            "message": str(exc.detail),
            "data": None,
        },
    )


@app.exception_handler(RequestValidationError)
async def validation_exception_handler(_request: Request, _exc: RequestValidationError):
    return JSONResponse(
        status_code=400,
        content={
            "success": False,
            "message": "Dữ liệu đầu vào gửi tới AI Service không hợp lệ",
            "data": None,
        },
    )


@app.exception_handler(Exception)
async def generic_exception_handler(_request: Request, exc: Exception):
    logger.error("Lỗi không mong muốn trong AI Service: %s", exc)
    return JSONResponse(
        status_code=500,
        content={
            "success": False,
            "message": "AI Service tạm thời gián đoạn, hệ thống sẽ chuyển sang chế độ dự phòng",
            "data": None,
        },
    )


app.include_router(health_router)
app.include_router(recommendation_router)
