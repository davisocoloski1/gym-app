from uuid import UUID, uuid4

from sqlalchemy import (
    Boolean,
    CheckConstraint,
    ForeignKey,
    Index,
    String,
    Text,
    Uuid,
    false,
)
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db.base import Base
from app.exercises.models import EquipmentType, Exercise


class WorkoutPlan(Base):
    __tablename__ = "workout_plans"
    __table_args__ = (
        CheckConstraint(
            "NOT is_active OR (owner_id IS NOT NULL AND NOT is_archived)",
            name="ck_workout_plans_active_owner",
        ),
    )

    id: Mapped[UUID] = mapped_column(Uuid, primary_key=True, default=uuid4)
    owner_id: Mapped[UUID | None] = mapped_column(ForeignKey("users.id"), index=True)
    name: Mapped[str] = mapped_column(String(120))
    description: Mapped[str | None] = mapped_column(Text)
    is_active: Mapped[bool] = mapped_column(
        Boolean, default=False, server_default=false()
    )
    is_archived: Mapped[bool] = mapped_column(
        Boolean, default=False, server_default=false()
    )
    workouts: Mapped[list["Workout"]] = relationship(
        back_populates="plan", lazy="selectin", order_by="Workout.position"
    )

    @property
    def is_template(self) -> bool:
        return self.owner_id is None

    @property
    def active_workouts(self) -> list["Workout"]:
        return sorted(
            (workout for workout in self.workouts if not workout.is_archived),
            key=lambda workout: workout.position,
        )

    @property
    def is_complete(self) -> bool:
        workouts = self.active_workouts
        return self.has_cardio and all(workout.is_complete for workout in workouts)

    @property
    def has_cardio(self) -> bool:
        return any(
            workout.cardio_exercise_id is not None
            and workout.cardio_duration_seconds is not None
            and workout.cardio_distance_meters is not None
            for workout in self.active_workouts
        )

    def next_workout_after(
        self, completed_workout_id: UUID | None = None
    ) -> UUID | None:
        workouts = self.active_workouts
        if not workouts:
            return None
        for index, workout in enumerate(workouts):
            if workout.id == completed_workout_id:
                return workouts[(index + 1) % len(workouts)].id
        return workouts[0].id

    @property
    def next_workout_id(self) -> UUID | None:
        return self.next_workout_after()


Index(
    "uq_workout_plans_active_owner",
    WorkoutPlan.owner_id,
    unique=True,
    postgresql_where=WorkoutPlan.is_active.is_(True),
)


class Workout(Base):
    __tablename__ = "workouts"
    __table_args__ = (
        CheckConstraint("position >= 0", name="ck_workouts_position"),
        CheckConstraint(
            "rest_between_sets_seconds BETWEEN 0 AND 180",
            name="ck_workouts_rest_sets",
        ),
        CheckConstraint(
            "rest_between_exercises_seconds BETWEEN 0 AND 300",
            name="ck_workouts_rest_exercises",
        ),
        CheckConstraint(
            "cardio_duration_seconds IS NULL OR cardio_duration_seconds > 0",
            name="ck_workouts_cardio_duration",
        ),
        CheckConstraint(
            "cardio_distance_meters IS NULL OR cardio_distance_meters > 0",
            name="ck_workouts_cardio_distance",
        ),
        CheckConstraint(
            "warmup_duration_seconds IS NULL OR "
            "warmup_duration_seconds BETWEEN 1 AND 600",
            name="ck_workouts_warmup_duration",
        ),
        CheckConstraint(
            "cardio_exercise_id IS NOT NULL OR "
            "(cardio_duration_seconds IS NULL AND cardio_distance_meters IS NULL)",
            name="ck_workouts_cardio_reference",
        ),
        CheckConstraint(
            "warmup_exercise_id IS NOT NULL OR warmup_duration_seconds IS NULL",
            name="ck_workouts_warmup_reference",
        ),
    )

    id: Mapped[UUID] = mapped_column(Uuid, primary_key=True, default=uuid4)
    plan_id: Mapped[UUID] = mapped_column(ForeignKey("workout_plans.id"), index=True)
    name: Mapped[str] = mapped_column(String(120))
    position: Mapped[int]
    rest_between_sets_seconds: Mapped[int] = mapped_column(
        default=60, server_default="60"
    )
    rest_between_exercises_seconds: Mapped[int] = mapped_column(
        default=120, server_default="120"
    )
    is_archived: Mapped[bool] = mapped_column(
        Boolean, default=False, server_default=false()
    )
    cardio_exercise_id: Mapped[UUID | None] = mapped_column(
        ForeignKey("exercises.id", name="fk_workouts_cardio_exercise")
    )
    cardio_duration_seconds: Mapped[int | None]
    cardio_distance_meters: Mapped[int | None]
    warmup_exercise_id: Mapped[UUID | None] = mapped_column(
        ForeignKey("exercises.id", name="fk_workouts_warmup_exercise")
    )
    warmup_duration_seconds: Mapped[int | None]
    cardio_exercise: Mapped[Exercise | None] = relationship(
        foreign_keys=[cardio_exercise_id], lazy="selectin"
    )
    warmup_exercise: Mapped[Exercise | None] = relationship(
        foreign_keys=[warmup_exercise_id], lazy="selectin"
    )
    plan: Mapped[WorkoutPlan] = relationship(back_populates="workouts")
    planned_exercises: Mapped[list["PlannedExercise"]] = relationship(
        back_populates="workout", lazy="selectin", order_by="PlannedExercise.position"
    )

    @property
    def active_exercises(self) -> list["PlannedExercise"]:
        return sorted(
            (
                exercise
                for exercise in self.planned_exercises
                if not exercise.is_archived
            ),
            key=lambda exercise: exercise.position,
        )

    @property
    def is_complete(self) -> bool:
        exercises = self.active_exercises
        return (
            bool(exercises)
            and all(exercise.sets is not None for exercise in exercises)
            and (
                self.cardio_exercise_id is None
                or (
                    self.cardio_duration_seconds is not None
                    and self.cardio_distance_meters is not None
                )
            )
            and (
                self.warmup_exercise_id is None
                or (
                    self.warmup_duration_seconds is not None
                    and self.warmup_exercise is not None
                    and self.warmup_exercise.equipment_type == EquipmentType.MACHINE
                )
            )
        )

    @property
    def cardio(self) -> dict | None:
        if self.cardio_exercise is None:
            return None
        return {
            "exercise": self.cardio_exercise,
            "duration_seconds": self.cardio_duration_seconds,
            "distance_meters": self.cardio_distance_meters,
        }

    @property
    def warmup(self) -> dict | None:
        if self.warmup_exercise is None:
            return None
        return {
            "exercise": self.warmup_exercise,
            "duration_seconds": self.warmup_duration_seconds,
        }


class PlannedExercise(Base):
    __tablename__ = "planned_exercises"
    __table_args__ = (
        CheckConstraint("position >= 0", name="ck_planned_exercises_position"),
        CheckConstraint("sets IS NULL OR sets > 0", name="ck_planned_exercises_sets"),
        CheckConstraint(
            "min_reps > 0 AND max_reps >= min_reps", name="ck_planned_exercises_reps"
        ),
    )

    id: Mapped[UUID] = mapped_column(Uuid, primary_key=True, default=uuid4)
    workout_id: Mapped[UUID] = mapped_column(ForeignKey("workouts.id"), index=True)
    exercise_id: Mapped[UUID] = mapped_column(ForeignKey("exercises.id"), index=True)
    position: Mapped[int]
    sets: Mapped[int | None]
    min_reps: Mapped[int] = mapped_column(default=8, server_default="8")
    max_reps: Mapped[int] = mapped_column(default=12, server_default="12")
    is_archived: Mapped[bool] = mapped_column(
        Boolean, default=False, server_default=false()
    )
    workout: Mapped[Workout] = relationship(back_populates="planned_exercises")
    exercise: Mapped[Exercise] = relationship(lazy="selectin")
