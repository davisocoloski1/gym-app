from uuid import UUID

from fastapi import HTTPException
from sqlalchemy import Select, func, or_, select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session
from sqlalchemy.sql.elements import ColumnElement

from app.exercises.models import Exercise, MuscleGroup
from app.exercises.schemas import (
    CatalogFilters,
    ExerciseFilters,
    ExerciseWrite,
    MuscleGroupWrite,
)
from app.users.models import User, UserRole


def allow_inactive(user: User, requested: bool) -> bool:
    if requested and user.role != UserRole.ADMIN:
        raise HTTPException(status_code=403, detail="Administrator access required.")
    return requested


def paginate[T](
    db: Session, statement: Select[tuple[T]], filters: CatalogFilters
) -> tuple[list[T], int]:
    total = (
        db.scalar(select(func.count()).select_from(statement.order_by(None).subquery()))
        or 0
    )
    items = list(db.scalars(statement.limit(filters.limit).offset(filters.offset)))
    return items, total


def muscle_condition(group_id: UUID) -> ColumnElement[bool]:
    return or_(
        Exercise.primary_muscle_group_id == group_id,
        Exercise.secondary_muscle_groups.any(MuscleGroup.id == group_id),
    )


def list_groups(
    db: Session, filters: CatalogFilters, user: User
) -> tuple[list[MuscleGroup], int]:
    statement = select(MuscleGroup)
    if not allow_inactive(user, filters.include_inactive):
        statement = statement.where(MuscleGroup.is_active.is_(True))
    if filters.search:
        statement = statement.where(
            MuscleGroup.name.icontains(filters.search, autoescape=True)
        )
    return paginate(db, statement.order_by(MuscleGroup.name, MuscleGroup.id), filters)


def list_exercises(
    db: Session, filters: ExerciseFilters, user: User
) -> tuple[list[Exercise], int]:
    statement = select(Exercise)
    if not allow_inactive(user, filters.include_inactive):
        statement = statement.where(Exercise.is_active.is_(True))
    if filters.search:
        statement = statement.where(
            Exercise.name.icontains(filters.search, autoescape=True)
        )
    if filters.muscle_group_id:
        statement = statement.where(muscle_condition(filters.muscle_group_id))
    if filters.equipment_type:
        statement = statement.where(Exercise.equipment_type == filters.equipment_type)
    if filters.category:
        statement = statement.where(Exercise.category == filters.category)
    if filters.equipment:
        statement = statement.where(
            Exercise.equipment.icontains(filters.equipment, autoescape=True)
        )
    return paginate(db, statement.order_by(Exercise.name, Exercise.id), filters)


def get_group(
    db: Session, group_id: UUID, *, include_inactive: bool = False, lock: bool = False
) -> MuscleGroup:
    statement = select(MuscleGroup).where(MuscleGroup.id == group_id)
    if not include_inactive:
        statement = statement.where(MuscleGroup.is_active.is_(True))
    if lock:
        statement = statement.with_for_update()
    group = db.scalar(statement)
    if group is None:
        raise HTTPException(status_code=404, detail="Muscle group not found.")
    return group


def get_exercise(
    db: Session,
    exercise_id: UUID,
    *,
    include_inactive: bool = False,
    lock: bool = False,
) -> Exercise:
    statement = select(Exercise).where(Exercise.id == exercise_id)
    if not include_inactive:
        statement = statement.where(Exercise.is_active.is_(True))
    if lock:
        statement = statement.with_for_update()
    exercise = db.scalar(statement)
    if exercise is None:
        raise HTTPException(status_code=404, detail="Exercise not found.")
    return exercise


def save_group(
    db: Session, data: MuscleGroupWrite, group: MuscleGroup | None = None
) -> MuscleGroup:
    if group is None:
        group = MuscleGroup()
        db.add(group)
    elif group.is_active and not data.is_active:
        active_exercise = db.scalar(
            select(Exercise.id)
            .where(Exercise.is_active.is_(True), muscle_condition(group.id))
            .limit(1)
        )
        if active_exercise is not None:
            raise HTTPException(
                status_code=409, detail="Muscle group is used by an active exercise."
            )
    group.name = data.name
    group.is_active = data.is_active
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(
            status_code=409, detail="Muscle group name already exists."
        ) from None
    db.refresh(group)
    return group


def save_exercise(
    db: Session, data: ExerciseWrite, exercise: Exercise | None = None
) -> Exercise:
    group_ids = {data.primary_muscle_group_id, *data.secondary_muscle_group_ids}
    groups = {
        group.id: group
        for group in db.scalars(
            select(MuscleGroup)
            .where(MuscleGroup.id.in_(group_ids))
            .order_by(MuscleGroup.id)
            .with_for_update()
        )
    }
    if groups.keys() != group_ids:
        raise HTTPException(status_code=422, detail="Unknown muscle group.")
    if data.is_active and not all(group.is_active for group in groups.values()):
        raise HTTPException(
            status_code=422, detail="Active exercise requires active muscle groups."
        )

    if exercise is None:
        exercise = Exercise()
        db.add(exercise)
    elif exercise.category != data.category:
        from app.workouts.models import PlannedExercise, Workout

        planned = db.scalar(
            select(PlannedExercise.id)
            .where(PlannedExercise.exercise_id == exercise.id)
            .limit(1)
        )
        aerobic = db.scalar(
            select(Workout.id)
            .where(
                or_(
                    Workout.cardio_exercise_id == exercise.id,
                    Workout.warmup_exercise_id == exercise.id,
                )
            )
            .limit(1)
        )
        if planned is not None or aerobic is not None:
            raise HTTPException(
                status_code=409, detail="Cannot change category of a planned exercise."
            )
    exercise.name = data.name
    exercise.primary_muscle_group = groups[data.primary_muscle_group_id]
    exercise.secondary_muscle_groups = [
        groups[group_id] for group_id in data.secondary_muscle_group_ids
    ]
    exercise.equipment_type = data.equipment_type.value
    exercise.category = data.category.value
    exercise.equipment = data.equipment
    exercise.description = data.description
    exercise.image_url = str(data.image_url) if data.image_url else None
    exercise.is_active = data.is_active
    db.commit()
    db.refresh(exercise)
    return exercise


def deactivate_exercise(db: Session, exercise_id: UUID) -> None:
    exercise = get_exercise(db, exercise_id, include_inactive=True, lock=True)
    exercise.is_active = False
    db.commit()
