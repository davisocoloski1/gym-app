from datetime import date, datetime, timedelta
from hashlib import sha256
from json import dumps
from uuid import UUID
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from fastapi import HTTPException
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.auth.security import utc_now
from app.sessions.models import (
    SessionExercise,
    SessionPhotoProof,
    SessionSet,
    WorkoutSession,
)
from app.sessions.planning import plan_response, verify_plan
from app.sessions.schemas import DailyStatus, ProofKind, SessionResponse, SessionSync
from app.users.models import User
from app.validation.linking import attach_existing_analyses
from app.workouts.models import WorkoutPlan
from app.workouts.schemas import WorkoutResponse
from app.workouts.service import lock_user


def training_day(instant: datetime, timezone: str) -> date:
    try:
        local = instant.astimezone(ZoneInfo(timezone))
    except (ZoneInfoNotFoundError, ValueError):
        raise HTTPException(status_code=422, detail="Invalid IANA timezone.") from None
    return local.date() - timedelta(days=int(local.hour < 3))


def fingerprint(data: SessionSync) -> str:
    content = data.model_dump(mode="json", exclude={"signed_plan"})
    content["signed_plan_digest"] = sha256(
        data.signed_plan.get_secret_value().encode()
    ).hexdigest()
    content["exercises"].sort(key=lambda item: item["planned_exercise_id"])
    content["proofs"].sort(key=lambda item: item["id"])
    return sha256(
        dumps(content, sort_keys=True, separators=(",", ":")).encode()
    ).hexdigest()


def get_session(db: Session, session_id: UUID, user: User) -> WorkoutSession:
    session = db.scalar(
        select(WorkoutSession).where(
            WorkoutSession.id == session_id, WorkoutSession.user_id == user.id
        )
    )
    if session is None:
        raise HTTPException(status_code=404, detail="Workout session not found.")
    return session


def daily_status(db: Session, user: User, timezone: str) -> DailyStatus:
    day = training_day(utc_now(), timezone)
    session_id = db.scalar(
        select(WorkoutSession.id).where(
            WorkoutSession.user_id == user.id, WorkoutSession.training_date == day
        )
    )
    return DailyStatus(
        training_date=day, session_id=session_id, can_start=session_id is None
    )


def session_response(db: Session, session: WorkoutSession) -> SessionResponse:
    response = SessionResponse.model_validate(session)
    plan = db.get(WorkoutPlan, session.plan_id)
    if plan is not None and not plan.is_archived:
        response.next_workout_id = plan_response(db, plan).next_workout_id
    return response


def build_exercises(
    data: SessionSync, workout: WorkoutResponse
) -> list[SessionExercise]:
    logged = {result.planned_exercise_id: result for result in data.exercises}
    if len(logged) != len(data.exercises):
        raise HTTPException(status_code=422, detail="Duplicate exercise results.")
    if not logged.keys() <= {planned.id for planned in workout.exercises}:
        raise HTTPException(
            status_code=422, detail="Exercise is outside the signed workout."
        )

    exercises = []
    for planned in workout.exercises:
        if planned.sets is None:
            raise HTTPException(
                status_code=422, detail="Workout planning is incomplete."
            )
        result = logged.get(planned.id)
        sets = result.sets if result else []
        exercises.append(
            SessionExercise(
                planned_exercise_id=planned.id,
                exercise_id=planned.exercise.id,
                position=planned.position,
                planned_sets=planned.sets,
                is_complete=len(sets) >= planned.sets,
                sets=[
                    SessionSet(
                        position=index,
                        repetitions=item.repetitions,
                        weight_kg=item.weight_kg,
                    )
                    for index, item in enumerate(sets)
                ],
            )
        )
    return exercises


def validate_activities(data: SessionSync, workout: WorkoutResponse) -> None:
    if workout.cardio is None:
        if data.cardio is not None:
            raise HTTPException(status_code=422, detail="Cardio was not planned.")
    elif (
        data.cardio is None
        or data.cardio.distance_meters is None
        or workout.cardio.duration_seconds is None
        or workout.cardio.distance_meters is None
        or data.cardio.duration_seconds < workout.cardio.duration_seconds
        or data.cardio.distance_meters < workout.cardio.distance_meters
    ):
        raise HTTPException(
            status_code=422,
            detail="Planned cardio must be completed in duration and distance.",
        )
    if data.warmup and (workout.warmup is None or data.warmup.duration_seconds > 600):
        raise HTTPException(
            status_code=422, detail="Warmup must be planned and limited to 10 minutes."
        )
    elapsed = (data.finished_at - data.started_at).total_seconds()
    activity_seconds = sum(
        activity.duration_seconds for activity in (data.cardio, data.warmup) if activity
    )
    if activity_seconds > elapsed:
        raise HTTPException(
            status_code=422, detail="Activity durations exceed the session duration."
        )


def build_proofs(
    data: SessionSync, exercises: list[SessionExercise], workout: WorkoutResponse
) -> list[SessionPhotoProof]:
    required = {(ProofKind.GYM, None)}
    required.update(
        (ProofKind.EXERCISE, exercise.planned_exercise_id)
        for exercise in exercises
        if exercise.is_complete
    )
    if workout.cardio is not None:
        required.add((ProofKind.CARDIO, None))
    captured = {(proof.kind, proof.planned_exercise_id) for proof in data.proofs}
    if captured != required or len(captured) != len(data.proofs):
        raise HTTPException(
            status_code=422, detail="Exactly one photo per required proof is needed."
        )
    if len({proof.id for proof in data.proofs}) != len(data.proofs):
        raise HTTPException(status_code=422, detail="Duplicate photo IDs.")
    if any(
        not data.started_at <= proof.captured_at <= data.finished_at
        for proof in data.proofs
    ):
        raise HTTPException(
            status_code=422, detail="Photo capture must occur during the session."
        )
    return [
        SessionPhotoProof(
            id=proof.id,
            kind=proof.kind.value,
            planned_exercise_id=proof.planned_exercise_id,
            captured_at=proof.captured_at,
            status="pending",
        )
        for proof in data.proofs
    ]


def sync_session(
    db: Session, user: User, data: SessionSync
) -> tuple[WorkoutSession, bool]:
    lock_user(db, user)
    digest = fingerprint(data)
    existing = db.get(WorkoutSession, data.id)
    if existing is not None:
        if existing.user_id != user.id or existing.request_fingerprint != digest:
            raise HTTPException(
                status_code=409, detail="Session ID already registered."
            )
        return existing, False

    if data.finished_at < data.started_at or data.finished_at > utc_now() + timedelta(
        minutes=5
    ):
        raise HTTPException(status_code=422, detail="Invalid session time range.")
    day = training_day(data.started_at, data.timezone)
    if (
        db.scalar(
            select(WorkoutSession.id).where(
                WorkoutSession.user_id == user.id, WorkoutSession.training_date == day
            )
        )
        is not None
    ):
        raise HTTPException(
            status_code=409,
            detail="A workout has already been completed for this training day.",
        )

    plan = verify_plan(data.signed_plan.get_secret_value(), user.id, data.started_at)
    if not plan.has_cardio:
        raise HTTPException(status_code=422, detail="The signed plan requires cardio.")
    workout = next((item for item in plan.workouts if item.id == data.workout_id), None)
    if workout is None or not workout.is_complete:
        raise HTTPException(
            status_code=422, detail="Workout missing or incomplete in signed plan."
        )
    exercises = build_exercises(data, workout)
    completed = sum(exercise.is_complete for exercise in exercises)
    if not exercises or 4 * completed < 3 * len(exercises):
        raise HTTPException(
            status_code=422,
            detail="At least 75% of strength exercises must be completed.",
        )
    validate_activities(data, workout)
    proofs = build_proofs(data, exercises, workout)
    session = WorkoutSession(
        id=data.id,
        user_id=user.id,
        plan_id=plan.id,
        workout_id=workout.id,
        started_at=data.started_at,
        finished_at=data.finished_at,
        training_date=day,
        timezone=data.timezone,
        plan_snapshot=plan.model_dump(mode="json"),
        request_fingerprint=digest,
        planned_exercise_count=len(exercises),
        completed_exercise_count=completed,
        cardio_duration_seconds=data.cardio.duration_seconds if data.cardio else None,
        cardio_distance_meters=data.cardio.distance_meters if data.cardio else None,
        warmup_duration_seconds=data.warmup.duration_seconds if data.warmup else None,
        warmup_distance_meters=data.warmup.distance_meters if data.warmup else None,
        exercises=exercises,
        proofs=proofs,
    )
    attach_existing_analyses(db, session)
    db.add(session)
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(
            status_code=409, detail="Session or photo identifiers conflict."
        ) from None
    db.refresh(session)
    return session, True
