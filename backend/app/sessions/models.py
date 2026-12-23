from datetime import date, datetime
from decimal import Decimal
from uuid import UUID, uuid4

from sqlalchemy import (
    Boolean,
    CheckConstraint,
    Date,
    DateTime,
    ForeignKey,
    Index,
    Numeric,
    String,
    UniqueConstraint,
    Uuid,
)
from sqlalchemy.dialects.postgresql import JSONB
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db.base import Base


class WorkoutSession(Base):
    __tablename__ = "workout_sessions"
    __table_args__ = (
        UniqueConstraint(
            "user_id", "training_date", name="uq_sessions_user_training_day"
        ),
        CheckConstraint("finished_at >= started_at", name="ck_sessions_time_order"),
        CheckConstraint(
            "validation_status IN ('pending', 'approved', 'inconclusive', "
            "'rejected', 'administrative')",
            name="ck_sessions_validation_status",
        ),
        CheckConstraint(
            "(cardio_duration_seconds IS NULL AND cardio_distance_meters IS NULL) "
            "OR (cardio_duration_seconds > 0 AND cardio_distance_meters >= 0 "
            "AND cardio_duration_seconds IS NOT NULL "
            "AND cardio_distance_meters IS NOT NULL)",
            name="ck_sessions_cardio",
        ),
        CheckConstraint(
            "warmup_duration_seconds IS NULL OR "
            "warmup_duration_seconds BETWEEN 1 AND 600",
            name="ck_sessions_warmup_duration",
        ),
        CheckConstraint(
            "completed_exercise_count >= 0 AND planned_exercise_count > 0 "
            "AND completed_exercise_count <= planned_exercise_count",
            name="ck_sessions_completion_counts",
        ),
        Index(
            "ix_workout_sessions_user_plan_started", "user_id", "plan_id", "started_at"
        ),
    )

    id: Mapped[UUID] = mapped_column(Uuid, primary_key=True)
    user_id: Mapped[UUID] = mapped_column(ForeignKey("users.id"))
    plan_id: Mapped[UUID] = mapped_column(ForeignKey("workout_plans.id"))
    workout_id: Mapped[UUID] = mapped_column(ForeignKey("workouts.id"))
    started_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    finished_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    training_date: Mapped[date] = mapped_column(Date)
    timezone: Mapped[str] = mapped_column(String(100))
    plan_snapshot: Mapped[dict] = mapped_column(JSONB)
    request_fingerprint: Mapped[str] = mapped_column(String(64))
    administrative_actions: Mapped[list[dict]] = mapped_column(
        JSONB, default=list, server_default="[]"
    )
    planned_exercise_count: Mapped[int]
    completed_exercise_count: Mapped[int]
    cardio_duration_seconds: Mapped[int | None]
    cardio_distance_meters: Mapped[int | None]
    warmup_duration_seconds: Mapped[int | None]
    warmup_distance_meters: Mapped[int | None]
    validation_status: Mapped[str] = mapped_column(
        String(16), default="pending", server_default="pending"
    )
    exercises: Mapped[list["SessionExercise"]] = relationship(
        lazy="selectin", order_by="SessionExercise.position"
    )
    proofs: Mapped[list["SessionPhotoProof"]] = relationship(lazy="selectin")

    @property
    def strength_completion_percent(self) -> float:
        return round(
            100 * self.completed_exercise_count / self.planned_exercise_count, 2
        )

    @property
    def cardio_completion_percent(self) -> float | None:
        if any(
            action["kind"] == "cardio_goal"
            for action in (self.administrative_actions or [])
        ):
            workout = next(
                item
                for item in self.plan_snapshot["workouts"]
                if item["id"] == str(self.workout_id)
            )
            target = workout["cardio"]
            return round(
                100
                * min(
                    (self.cardio_duration_seconds or 0) / target["duration_seconds"],
                    (self.cardio_distance_meters or 0) / target["distance_meters"],
                    1,
                ),
                2,
            )
        return 100.0 if self.cardio_duration_seconds is not None else None

    def proof_intervention(self, proof: "SessionPhotoProof") -> str | None:
        for action in self.administrative_actions or []:
            if action["kind"] == proof.kind and action["planned_exercise_id"] == (
                str(proof.planned_exercise_id) if proof.planned_exercise_id else None
            ):
                return action["decision"]
        return None

    @property
    def sync_complete(self) -> bool:
        return bool(self.proofs or self.administrative_actions) and all(
            proof.status != "pending" or self.proof_intervention(proof) == "waived"
            for proof in self.proofs
        )


class SessionExercise(Base):
    __tablename__ = "session_exercises"
    __table_args__ = (
        UniqueConstraint(
            "session_id", "planned_exercise_id", name="uq_session_exercise_plan"
        ),
    )

    id: Mapped[UUID] = mapped_column(Uuid, primary_key=True, default=uuid4)
    session_id: Mapped[UUID] = mapped_column(
        ForeignKey("workout_sessions.id"), index=True
    )
    planned_exercise_id: Mapped[UUID] = mapped_column(
        ForeignKey("planned_exercises.id")
    )
    exercise_id: Mapped[UUID] = mapped_column(ForeignKey("exercises.id"), index=True)
    position: Mapped[int]
    planned_sets: Mapped[int]
    is_complete: Mapped[bool] = mapped_column(Boolean)
    sets: Mapped[list["SessionSet"]] = relationship(
        lazy="selectin", order_by="SessionSet.position"
    )


class SessionSet(Base):
    __tablename__ = "session_sets"
    __table_args__ = (
        UniqueConstraint(
            "session_exercise_id", "position", name="uq_session_sets_position"
        ),
        CheckConstraint(
            "repetitions > 0 AND weight_kg >= 0", name="ck_session_sets_values"
        ),
    )

    id: Mapped[UUID] = mapped_column(Uuid, primary_key=True, default=uuid4)
    session_exercise_id: Mapped[UUID] = mapped_column(
        ForeignKey("session_exercises.id"), index=True
    )
    position: Mapped[int]
    repetitions: Mapped[int]
    weight_kg: Mapped[Decimal] = mapped_column(Numeric(10, 3))
    weight_per_side: Mapped[bool | None]


class SessionPhotoProof(Base):
    __tablename__ = "session_photo_proofs"
    __table_args__ = (
        CheckConstraint(
            "kind IN ('exercise', 'cardio', 'gym')", name="ck_session_proofs_kind"
        ),
        CheckConstraint(
            "status IN ('pending', 'approved', 'inconclusive', 'rejected')",
            name="ck_session_proofs_status",
        ),
        CheckConstraint(
            "(kind = 'exercise' AND planned_exercise_id IS NOT NULL) OR "
            "(kind <> 'exercise' AND planned_exercise_id IS NULL)",
            name="ck_session_proofs_reference",
        ),
    )

    id: Mapped[UUID] = mapped_column(Uuid, primary_key=True)
    session_id: Mapped[UUID] = mapped_column(
        ForeignKey("workout_sessions.id"), index=True
    )
    kind: Mapped[str] = mapped_column(String(16))
    planned_exercise_id: Mapped[UUID | None] = mapped_column(
        ForeignKey("planned_exercises.id")
    )
    captured_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    status: Mapped[str] = mapped_column(
        String(16), default="pending", server_default="pending"
    )
    reason: Mapped[str | None] = mapped_column(String(300))
    processed_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))


Index(
    "uq_session_proofs_general_kind",
    SessionPhotoProof.session_id,
    SessionPhotoProof.kind,
    unique=True,
    postgresql_where=SessionPhotoProof.planned_exercise_id.is_(None),
)
Index(
    "uq_session_proofs_exercise",
    SessionPhotoProof.session_id,
    SessionPhotoProof.planned_exercise_id,
    unique=True,
    postgresql_where=SessionPhotoProof.planned_exercise_id.is_not(None),
)
