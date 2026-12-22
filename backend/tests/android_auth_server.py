"""Serve the Android authentication integration test using rollback-isolated data."""

import os
from asyncio import Lock
from collections.abc import Iterator
from pathlib import Path
from secrets import token_hex
from threading import Lock as ThreadLock
from typing import NoReturn

import uvicorn
from dotenv import dotenv_values
from fastapi import Request
from sqlalchemy import create_engine
from sqlalchemy.orm import Session
from sqlalchemy.pool import NullPool
from starlette.middleware.base import RequestResponseEndpoint
from starlette.responses import Response

from app.auth.schemas import RegisterRequest
from app.auth.service import register_user
from app.core.config import get_auth_settings
from app.db.session import get_session, postgres_url
from app.exercises.models import EquipmentType, ExerciseCategory
from app.exercises.schemas import ExerciseWrite, MuscleGroupWrite
from app.exercises.service import save_exercise, save_group
from app.main import app
from app.users.models import UserRole
from app.validation import provider
from app.validation.schemas import PhotoAssessment
from app.workouts.schemas import CardioWrite, PlannedExerciseWrite, WorkoutPlanCreate, WorkoutWrite
from app.workouts.service import create_plan


def main() -> None:
    settings = dotenv_values(Path(__file__).resolve().parents[1] / ".env.test")
    if settings.get("NEON_BRANCH") != "testing":
        raise ValueError("The Android authentication test requires the testing branch.")
    direct_url = settings.get("DATABASE_URL_UNPOOLED")
    if not direct_url:
        raise ValueError("The isolated test URL is missing.")

    os.environ["AUTH_JWT_SECRET"] = token_hex(48)
    os.environ["DATABASE_URL"] = direct_url
    get_auth_settings.cache_clear()

    def disabled() -> NoReturn:
        raise provider.ProviderUnavailable()

    provider.get_client = disabled
    mvp_mode = os.environ.get("GYM_TEST_MVP") == "true"
    if mvp_mode:
        outcomes = iter(("rejected", "inconclusive", "approved"))

        def simulated(image: bytes, criterion: str, model: str) -> PhotoAssessment:
            status = next(outcomes, "approved")
            return PhotoAssessment(status=status, reason="Resultado simulado para o teste integrado.")

        provider.is_configured = lambda: True
        provider.analyze_photo = simulated

    engine = create_engine(postgres_url(direct_url), poolclass=NullPool)
    request_lock = Lock()
    session_lock = ThreadLock()

    @app.middleware("http")
    async def serialize_requests(
        request: Request, call_next: RequestResponseEndpoint
    ) -> Response:
        async with request_lock:
            return await call_next(request)

    try:
        with engine.connect() as connection:
            transaction = connection.begin()

            def test_session() -> Iterator[Session]:
                # The connection and transaction belong to this isolated test server.
                # Hold the gate until FastAPI closes the dependency and its savepoint.
                with session_lock:
                    with Session(
                        bind=connection, join_transaction_mode="create_savepoint"
                    ) as db:
                        yield db

            app.dependency_overrides[get_session] = test_session
            try:
                email = os.environ.get("GYM_TEST_ADMIN_EMAIL")
                password = os.environ.get("GYM_TEST_ADMIN_PASSWORD")
                if email and password:
                    with Session(
                        bind=connection, join_transaction_mode="create_savepoint"
                    ) as db:
                        admin = register_user(
                            db,
                            RegisterRequest(
                                name="Android test admin",
                                email=email,
                                password=password,
                            ),
                            role=UserRole.ADMIN,
                        )
                        group = save_group(
                            db, MuscleGroupWrite(name="Android teste músculos")
                        )
                        exercises = []
                        for name, category in (
                            ("Android teste força", ExerciseCategory.STRENGTH),
                            ("Android teste cardio", ExerciseCategory.CARDIO),
                        ):
                            exercises.append(save_exercise(
                                db,
                                ExerciseWrite(
                                    name=name,
                                    primary_muscle_group_id=group.id,
                                    category=category,
                                    equipment_type=EquipmentType.MACHINE,
                                ),
                            ))
                        if mvp_mode:
                            create_plan(db, admin, WorkoutPlanCreate(
                                name="Ficha MVP teste", is_template=True,
                                workouts=[WorkoutWrite(
                                    name="Treino MVP A", rest_between_sets_seconds=6,
                                    rest_between_exercises_seconds=5,
                                    exercises=[PlannedExerciseWrite(exercise_id=exercises[0].id, sets=2)],
                                    cardio=CardioWrite(exercise_id=exercises[1].id, duration_seconds=3, distance_meters=10),
                                ), WorkoutWrite(
                                    name="Treino MVP B", exercises=[PlannedExerciseWrite(exercise_id=exercises[0].id, sets=1)],
                                )],
                            ))
                uvicorn.run(app, host="127.0.0.1", port=8000, access_log=mvp_mode)
            finally:
                app.dependency_overrides.pop(get_session, None)
                transaction.rollback()
    finally:
        engine.dispose()


if __name__ == "__main__":
    main()
