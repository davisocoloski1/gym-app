from uuid import UUID

from fastapi import HTTPException
from sqlalchemy import func, or_, select, update
from sqlalchemy.orm import Session

from app.exercises.models import EquipmentType, Exercise, ExerciseCategory
from app.users.models import User, UserRole
from app.workouts.models import PlannedExercise, Workout, WorkoutPlan
from app.workouts.schemas import (
    CardioWrite,
    PlanFilters,
    PlannedExerciseWrite,
    WarmupWrite,
    WorkoutPlanCreate,
    WorkoutPlanWrite,
    WorkoutWrite,
)


def lock_user(db: Session, user: User) -> None:
    db.scalar(select(User.id).where(User.id == user.id).with_for_update())


def plan_not_found() -> HTTPException:
    return HTTPException(status_code=404, detail="Workout plan not found.")


def get_plan(
    db: Session,
    plan_id: UUID,
    user: User,
    *,
    for_write: bool = False,
    lock: bool = False,
) -> WorkoutPlan:
    statement = select(WorkoutPlan).where(
        WorkoutPlan.id == plan_id,
        WorkoutPlan.is_archived.is_(False),
        or_(WorkoutPlan.owner_id == user.id, WorkoutPlan.owner_id.is_(None)),
    )
    if for_write or lock:
        statement = statement.with_for_update(of=WorkoutPlan).execution_options(
            populate_existing=True
        )
    plan = db.scalar(statement)
    if plan is None:
        raise plan_not_found()
    if for_write and plan.is_template and user.role != UserRole.ADMIN:
        raise HTTPException(status_code=403, detail="Administrator access required.")
    return plan


def list_plans(
    db: Session, user: User, filters: PlanFilters
) -> tuple[list[WorkoutPlan], int]:
    statement = select(WorkoutPlan).where(WorkoutPlan.is_archived.is_(False))
    if filters.kind == "personal":
        statement = statement.where(WorkoutPlan.owner_id == user.id)
    elif filters.kind == "template":
        statement = statement.where(WorkoutPlan.owner_id.is_(None))
    else:
        statement = statement.where(
            or_(WorkoutPlan.owner_id == user.id, WorkoutPlan.owner_id.is_(None))
        )
    if filters.search:
        statement = statement.where(
            WorkoutPlan.name.icontains(filters.search, autoescape=True)
        )
    total = db.scalar(select(func.count()).select_from(statement.subquery())) or 0
    plans = list(
        db.scalars(
            statement.order_by(WorkoutPlan.name, WorkoutPlan.id)
            .limit(filters.limit)
            .offset(filters.offset)
        )
    )
    return plans, total


def active_plan(db: Session, user: User) -> WorkoutPlan | None:
    return db.scalar(
        select(WorkoutPlan).where(
            WorkoutPlan.owner_id == user.id,
            WorkoutPlan.is_active.is_(True),
            WorkoutPlan.is_archived.is_(False),
        )
    )


def update_exercises(
    workout: Workout, data: list[PlannedExerciseWrite], catalog: dict[UUID, Exercise]
) -> None:
    existing = {exercise.id: exercise for exercise in workout.active_exercises}
    retained = set()
    for position, item in enumerate(data):
        if item.id is not None:
            planned = existing.get(item.id)
            if planned is None or item.id in retained:
                raise HTTPException(
                    status_code=422, detail="Invalid planned exercise ID."
                )
            retained.add(item.id)
        else:
            planned = PlannedExercise()
            workout.planned_exercises.append(planned)
        exercise = catalog[item.exercise_id]
        if exercise.category != ExerciseCategory.STRENGTH:
            raise HTTPException(
                status_code=422, detail="Use the separate cardio field."
            )
        if not exercise.is_active and planned.exercise_id != exercise.id:
            raise HTTPException(
                status_code=422, detail="Inactive exercise cannot be selected."
            )
        planned.exercise = exercise
        planned.position = position
        planned.sets = item.sets
        planned.min_reps = item.min_reps
        planned.max_reps = item.max_reps
    for item_id, planned in existing.items():
        if item_id not in retained:
            planned.is_archived = True


def update_workouts(db: Session, plan: WorkoutPlan, data: list[WorkoutWrite]) -> None:
    exercise_ids = {item.exercise_id for workout in data for item in workout.exercises}
    exercise_ids.update(
        activity.exercise_id
        for workout in data
        for activity in (workout.cardio, workout.warmup)
        if activity is not None
    )
    catalog = {
        exercise.id: exercise
        for exercise in db.scalars(
            select(Exercise)
            .where(Exercise.id.in_(exercise_ids))
            .order_by(Exercise.id)
            .with_for_update(of=Exercise)
            .execution_options(populate_existing=True)
        )
    }
    if catalog.keys() != exercise_ids:
        raise HTTPException(status_code=422, detail="Unknown exercise.")

    existing = {workout.id: workout for workout in plan.active_workouts}
    retained = set()
    for position, item in enumerate(data):
        if item.id is not None:
            workout = existing.get(item.id)
            if workout is None or item.id in retained:
                raise HTTPException(status_code=422, detail="Invalid workout ID.")
            retained.add(item.id)
        else:
            workout = Workout()
            plan.workouts.append(workout)
        workout.name = item.name
        workout.position = position
        workout.rest_between_sets_seconds = item.rest_between_sets_seconds
        workout.rest_between_exercises_seconds = item.rest_between_exercises_seconds
        update_exercises(workout, item.exercises, catalog)
        cardio = catalog[item.cardio.exercise_id] if item.cardio else None
        warmup = catalog[item.warmup.exercise_id] if item.warmup else None
        for activity, previous_id in (
            (cardio, workout.cardio_exercise_id),
            (warmup, workout.warmup_exercise_id),
        ):
            if activity and (
                activity.category != ExerciseCategory.CARDIO
                or (not activity.is_active and activity.id != previous_id)
            ):
                raise HTTPException(
                    status_code=422, detail="Select an available cardio exercise."
                )
        if warmup and warmup.equipment_type != EquipmentType.MACHINE:
            raise HTTPException(
                status_code=422, detail="Warmup requires a cardio machine."
            )
        workout.cardio_exercise = cardio
        workout.cardio_duration_seconds = (
            item.cardio.duration_seconds if item.cardio else None
        )
        workout.cardio_distance_meters = (
            item.cardio.distance_meters if item.cardio else None
        )
        workout.warmup_exercise = warmup
        workout.warmup_duration_seconds = (
            item.warmup.duration_seconds if item.warmup else None
        )
    for item_id, workout in existing.items():
        if item_id not in retained:
            workout.is_archived = True


def save_plan(db: Session, plan: WorkoutPlan, data: WorkoutPlanWrite) -> WorkoutPlan:
    plan.name = data.name
    plan.description = data.description
    update_workouts(db, plan, data.workouts)
    db.commit()
    db.refresh(plan)
    return plan


def create_plan(db: Session, user: User, data: WorkoutPlanCreate) -> WorkoutPlan:
    if data.is_template and user.role != UserRole.ADMIN:
        raise HTTPException(status_code=403, detail="Administrator access required.")
    is_first = False
    if not data.is_template:
        lock_user(db, user)
        existing = db.scalar(
            select(WorkoutPlan.id).where(WorkoutPlan.owner_id == user.id).limit(1)
        )
        is_first = existing is None
    plan = WorkoutPlan(
        owner_id=None if data.is_template else user.id, is_active=is_first
    )
    # The plan and its children are flushed together after all fields are assigned.
    plan.name = data.name
    plan.description = data.description
    update_workouts(db, plan, data.workouts)
    db.add(plan)
    db.commit()
    db.refresh(plan)
    return plan


def copy_template(
    db: Session, user: User, template_id: UUID, name: str | None
) -> WorkoutPlan:
    lock_user(db, user)
    template = get_plan(db, template_id, user, lock=True)
    if not template.is_template:
        raise HTTPException(
            status_code=422, detail="Only standard plans can be copied."
        )
    data = WorkoutPlanCreate(
        name=name or template.name,
        description=template.description,
        workouts=[
            WorkoutWrite(
                name=workout.name,
                rest_between_sets_seconds=workout.rest_between_sets_seconds,
                rest_between_exercises_seconds=workout.rest_between_exercises_seconds,
                cardio=CardioWrite(
                    exercise_id=workout.cardio_exercise_id,
                    duration_seconds=workout.cardio_duration_seconds,
                    distance_meters=workout.cardio_distance_meters,
                )
                if workout.cardio_exercise_id
                else None,
                warmup=WarmupWrite(
                    exercise_id=workout.warmup_exercise_id,
                    duration_seconds=workout.warmup_duration_seconds,
                )
                if workout.warmup_exercise_id
                else None,
                exercises=[
                    PlannedExerciseWrite(
                        exercise_id=planned.exercise_id,
                        sets=planned.sets,
                        min_reps=planned.min_reps,
                        max_reps=planned.max_reps,
                    )
                    for planned in workout.active_exercises
                ],
            )
            for workout in template.active_workouts
        ],
    )
    return create_plan(db, user, data)


def activate_plan(db: Session, plan_id: UUID, user: User) -> WorkoutPlan:
    lock_user(db, user)
    plan = get_plan(db, plan_id, user, for_write=True)
    if plan.owner_id != user.id:
        raise HTTPException(
            status_code=422, detail="Only personal plans can be activated."
        )
    db.execute(
        update(WorkoutPlan)
        .where(
            WorkoutPlan.owner_id == user.id,
            WorkoutPlan.is_active.is_(True),
            WorkoutPlan.id != plan.id,
        )
        .values(is_active=False)
    )
    plan.is_active = True
    db.commit()
    db.refresh(plan)
    return plan


def archive_plan(db: Session, plan_id: UUID, user: User) -> None:
    lock_user(db, user)
    plan = get_plan(db, plan_id, user, for_write=True)
    plan.is_active = False
    plan.is_archived = True
    db.commit()


def workout_for_execution(
    db: Session, plan_id: UUID, workout_id: UUID, user: User
) -> Workout:
    plan = get_plan(db, plan_id, user)
    if plan.owner_id != user.id or not plan.is_active:
        raise HTTPException(status_code=409, detail="Workout plan is not active.")
    if not plan.has_cardio:
        raise HTTPException(status_code=409, detail="The workout plan requires cardio.")
    for workout in plan.active_workouts:
        if workout.id == workout_id:
            if not workout.is_complete:
                raise HTTPException(
                    status_code=409, detail="Workout planning is incomplete."
                )
            return workout
    raise HTTPException(status_code=404, detail="Workout not found.")
