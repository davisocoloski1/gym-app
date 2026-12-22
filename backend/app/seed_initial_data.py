from dataclasses import dataclass
from uuid import NAMESPACE_URL, UUID, uuid5

from sqlalchemy import select, text
from sqlalchemy.orm import Session

from app.db.session import get_engine
from app.exercises.initial_catalog import INITIAL_CATALOG, INITIAL_IMAGE_BASE_URL
from app.exercises.models import Exercise, ExerciseCategory, MuscleGroup
from app.exercises.schemas import ExerciseWrite
from app.workouts.initial_plans import (
    INITIAL_CARDIO_DISTANCE_METERS,
    INITIAL_CARDIO_DURATION_SECONDS,
    INITIAL_CARDIO_EXERCISE,
    INITIAL_PLANS,
)
from app.workouts.models import WorkoutPlan
from app.workouts.schemas import CardioWrite, PlannedExerciseWrite, WorkoutWrite
from app.workouts.service import update_workouts


@dataclass
class SeedResult:
    muscle_groups: int = 0
    exercises: int = 0
    plans: int = 0
    workouts: int = 0
    planned_exercises: int = 0


def seed_id(kind: str, name: str) -> UUID:
    return uuid5(NAMESPACE_URL, f"com.davi.gymapp/initial/{kind}/{name}")


def existing_record[T: (MuscleGroup, Exercise, WorkoutPlan)](
    records: list[T], record_id: UUID, name: str
) -> T | None:
    matches = [
        record
        for record in records
        if record.id == record_id or record.name.casefold() == name.casefold()
    ]
    if len(matches) > 1:
        raise ValueError(f"Ambiguous existing records for {name!r}.")
    return matches[0] if matches else None


def seed_initial_data(db: Session) -> SeedResult:
    # Serialize concurrent executions of this seed within the database transaction.
    db.execute(text("SELECT pg_advisory_xact_lock(720354001)"))
    result = SeedResult()
    existing_groups = list(db.scalars(select(MuscleGroup)))
    groups: dict[str, MuscleGroup] = {}
    for name in INITIAL_CATALOG:
        record_id = seed_id("muscle_group", name)
        group = existing_record(existing_groups, record_id, name)
        if group is None:
            group = MuscleGroup(id=record_id, name=name)
            db.add(group)
            result.muscle_groups += 1
        groups[name] = group
    db.flush()

    existing_exercises = list(db.scalars(select(Exercise)))
    exercises: dict[str, Exercise] = {}
    for group_name, entries in INITIAL_CATALOG.items():
        for name, equipment_type, equipment, secondary_names in entries:
            record_id = seed_id("exercise", name)
            exercise = existing_record(existing_exercises, record_id, name)
            if exercise is None:
                primary = groups[group_name]
                secondary = [groups[item] for item in secondary_names]
                if not all(group.is_active for group in (primary, *secondary)):
                    raise ValueError(f"Inactive muscle group for {name!r}.")
                data = ExerciseWrite(
                    name=name,
                    primary_muscle_group_id=primary.id,
                    secondary_muscle_group_ids=[group.id for group in secondary],
                    equipment_type=equipment_type,
                    equipment=equipment,
                    image_url=f"{INITIAL_IMAGE_BASE_URL}{record_id}.webp",
                    category=(
                        ExerciseCategory.CARDIO
                        if group_name == "Cardio"
                        else ExerciseCategory.STRENGTH
                    ),
                )
                exercise = Exercise(
                    id=record_id,
                    name=data.name,
                    category=data.category,
                    equipment_type=data.equipment_type,
                    equipment=data.equipment,
                    image_url=str(data.image_url),
                    primary_muscle_group=primary,
                    secondary_muscle_groups=secondary,
                )
                db.add(exercise)
                result.exercises += 1
            exercises[name] = exercise
    db.flush()

    existing_plans = list(
        db.scalars(select(WorkoutPlan).where(WorkoutPlan.owner_id.is_(None)))
    )
    for name, definitions in INITIAL_PLANS.items():
        record_id = seed_id("workout_plan", name)
        if existing_record(existing_plans, record_id, name) is not None:
            continue
        plan = WorkoutPlan(id=record_id, name=name, owner_id=None, is_active=False)
        workouts = [
            WorkoutWrite(
                name=workout_name,
                exercises=[
                    PlannedExerciseWrite(
                        exercise_id=exercises[exercise_name].id,
                        sets=4 if workout_position == 0 and position == 0 else 3,
                    )
                    for position, exercise_name in enumerate(exercise_names)
                ],
                cardio=(
                    CardioWrite(
                        exercise_id=exercises[INITIAL_CARDIO_EXERCISE].id,
                        duration_seconds=INITIAL_CARDIO_DURATION_SECONDS,
                        distance_meters=INITIAL_CARDIO_DISTANCE_METERS,
                    )
                    if workout_position == len(definitions) - 1
                    else None
                ),
            )
            for workout_position, (workout_name, exercise_names) in enumerate(
                definitions
            )
        ]
        update_workouts(db, plan, workouts)
        db.add(plan)
        result.plans += 1
        result.workouts += len(workouts)
        result.planned_exercises += sum(len(workout.exercises) for workout in workouts)
    db.flush()
    return result


def main() -> None:
    with Session(get_engine()) as db, db.begin():
        result = seed_initial_data(db)
    print(
        f"Created {result.muscle_groups} muscle groups, "
        f"{result.exercises} exercises, {result.plans} standard plans, "
        f"{result.workouts} workouts and {result.planned_exercises} planned exercises."
    )


if __name__ == "__main__":
    main()
