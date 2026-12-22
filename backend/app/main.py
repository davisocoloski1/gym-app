from fastapi import FastAPI, HTTPException, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from pydantic import ValidationError
from sqlalchemy import text
from sqlalchemy.exc import SQLAlchemyError

from app.auth.router import router as auth_router
from app.db.session import get_engine
from app.exercises.router import router as exercises_router
from app.sessions.router import router as sessions_router
from app.users.router import router as users_router
from app.validation.router import router as validation_router
from app.workouts.router import router as workouts_router

app = FastAPI(title="Gym App API", version="0.1.0")
app.include_router(auth_router)
app.include_router(users_router)
app.include_router(exercises_router)
app.include_router(workouts_router)
app.include_router(sessions_router)
app.include_router(validation_router)


@app.exception_handler(RequestValidationError)
async def validation_error(
    request: Request, exc: RequestValidationError
) -> JSONResponse:
    errors = [
        {"loc": error["loc"], "msg": error["msg"], "type": error["type"]}
        for error in exc.errors()
    ]
    return JSONResponse(status_code=422, content={"detail": errors})


@app.get("/api/v1/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.get("/api/v1/health/db")
def database_health() -> dict[str, str]:
    try:
        with get_engine().connect() as connection:
            connection.execute(text("SELECT 1"))
    except (SQLAlchemyError, ValidationError, ValueError):
        raise HTTPException(status_code=503, detail="Database unavailable.") from None
    return {"status": "ok", "database": "connected"}
