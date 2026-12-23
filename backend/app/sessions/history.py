from uuid import UUID

from sqlalchemy import func, select
from sqlalchemy.orm import Session, raiseload

from app.exercises.schemas import Page
from app.sessions.models import SessionExercise, SessionSet, WorkoutSession
from app.sessions.schemas import ExerciseHistoryItem, HistoryFilters, SessionHistoryItem
from app.users.models import User


def session_history(
    db: Session, user: User, filters: HistoryFilters
) -> Page[SessionHistoryItem]:
    query = select(WorkoutSession).where(WorkoutSession.user_id == user.id)
    if filters.date_from:
        query = query.where(WorkoutSession.training_date >= filters.date_from)
    if filters.date_to:
        query = query.where(WorkoutSession.training_date <= filters.date_to)
    total = db.scalar(select(func.count()).select_from(query.subquery())) or 0
    sessions = db.scalars(
        query.options(raiseload("*"))
        .order_by(WorkoutSession.training_date.desc())
        .limit(filters.limit)
        .offset(filters.offset)
    ).all()
    items = []
    for session in sessions:
        workout = next(
            workout
            for workout in session.plan_snapshot["workouts"]
            if workout["id"] == str(session.workout_id)
        )
        items.append(
            SessionHistoryItem(
                id=session.id,
                plan_id=session.plan_id,
                workout_id=session.workout_id,
                plan_name=session.plan_snapshot["name"],
                workout_name=workout["name"],
                started_at=session.started_at,
                finished_at=session.finished_at,
                training_date=session.training_date,
                timezone=session.timezone,
                strength_completion_percent=session.strength_completion_percent,
                cardio_completion_percent=session.cardio_completion_percent,
                cardio_duration_seconds=session.cardio_duration_seconds,
                cardio_distance_meters=session.cardio_distance_meters,
                validation_status=session.validation_status,
                sync_complete=session.validation_status != "pending",
                administrative_actions=session.administrative_actions,
            )
        )
    return Page[SessionHistoryItem](
        items=items,
        total=total,
        limit=filters.limit,
        offset=filters.offset,
    )


def exercise_history(
    db: Session, user: User, exercise_id: UUID, filters: HistoryFilters
) -> Page[ExerciseHistoryItem]:
    query = (
        select(
            WorkoutSession.id.label("session_id"),
            WorkoutSession.training_date,
            WorkoutSession.started_at,
            WorkoutSession.validation_status,
            func.count(SessionSet.id).label("set_count"),
            func.sum(SessionSet.repetitions).label("total_repetitions"),
            func.max(SessionSet.weight_kg).label("max_weight_kg"),
            func.max(SessionSet.weight_kg)
            .filter(SessionSet.weight_per_side.is_(False))
            .label("max_total_weight_kg"),
            func.max(SessionSet.weight_kg)
            .filter(SessionSet.weight_per_side.is_(True))
            .label("max_per_side_weight_kg"),
            func.max(SessionSet.weight_kg)
            .filter(SessionSet.weight_per_side.is_(None))
            .label("max_unknown_weight_kg"),
        )
        .select_from(WorkoutSession)
        .join(SessionExercise, SessionExercise.session_id == WorkoutSession.id)
        .join(SessionSet, SessionSet.session_exercise_id == SessionExercise.id)
        .where(
            WorkoutSession.user_id == user.id,
            SessionExercise.exercise_id == exercise_id,
        )
        .group_by(WorkoutSession.id)
    )
    if filters.date_from:
        query = query.where(WorkoutSession.training_date >= filters.date_from)
    if filters.date_to:
        query = query.where(WorkoutSession.training_date <= filters.date_to)
    total = db.scalar(select(func.count()).select_from(query.subquery())) or 0
    rows = db.execute(
        query.order_by(WorkoutSession.training_date.desc())
        .limit(filters.limit)
        .offset(filters.offset)
    ).all()
    return Page[ExerciseHistoryItem](
        items=[ExerciseHistoryItem.model_validate(row) for row in rows],
        total=total,
        limit=filters.limit,
        offset=filters.offset,
    )
