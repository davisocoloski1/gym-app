from datetime import UTC, datetime, timedelta
from hmac import digest
from uuid import UUID

import jwt
from fastapi import HTTPException
from pydantic import ValidationError
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.auth.security import utc_now
from app.core.config import get_auth_settings
from app.sessions.models import WorkoutSession
from app.workouts.models import WorkoutPlan
from app.workouts.schemas import WorkoutPlanResponse

PLAN_AUDIENCE = "gym-app-offline-plan"
PLAN_ISSUER = "gym-app"


def plan_key() -> bytes:
    secret = get_auth_settings().auth_jwt_secret.get_secret_value().encode()
    return digest(secret, b"gym-app-offline-plan-v1", "sha256")


def plan_response(db: Session, plan: WorkoutPlan) -> WorkoutPlanResponse:
    result = WorkoutPlanResponse.model_validate(plan)
    if plan.owner_id is not None:
        latest = db.scalar(
            select(WorkoutSession.workout_id)
            .where(
                WorkoutSession.user_id == plan.owner_id,
                WorkoutSession.plan_id == plan.id,
            )
            .order_by(
                WorkoutSession.started_at.desc(),
                WorkoutSession.finished_at.desc(),
                WorkoutSession.id.desc(),
            )
            .limit(1)
        )
        result.next_workout_id = plan.next_workout_after(latest)
    return result


def sign_plan(plan: WorkoutPlanResponse, user_id: UUID) -> str:
    return jwt.encode(
        {
            "sub": str(user_id),
            "iss": PLAN_ISSUER,
            "aud": PLAN_AUDIENCE,
            "iat": utc_now(),
            "type": "workout-plan",
            "plan": plan.model_dump(mode="json"),
        },
        plan_key(),
        algorithm="HS256",
    )


def verify_plan(token: str, user_id: UUID, started_at: datetime) -> WorkoutPlanResponse:
    try:
        payload = jwt.decode(
            token,
            plan_key(),
            algorithms=["HS256"],
            audience=PLAN_AUDIENCE,
            issuer=PLAN_ISSUER,
            options={"require": ["sub", "iss", "aud", "iat", "type", "plan"]},
        )
        if payload["sub"] != str(user_id) or payload["type"] != "workout-plan":
            raise ValueError("Invalid plan owner or token type.")
        issued_at = datetime.fromtimestamp(payload["iat"], UTC)
        if issued_at > started_at + timedelta(minutes=5):
            raise ValueError("Planning was issued after the session started.")
        plan = WorkoutPlanResponse.model_validate(payload["plan"])
        if plan.is_template or not plan.is_active:
            raise ValueError("Invalid offline plan.")
        return plan
    except (
        jwt.InvalidTokenError,
        ValidationError,
        ValueError,
        TypeError,
        OverflowError,
        OSError,
    ):
        raise HTTPException(
            status_code=422, detail="Invalid signed workout plan."
        ) from None
