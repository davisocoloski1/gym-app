from datetime import date, datetime
from uuid import UUID, uuid4

from sqlalchemy import CheckConstraint, Date, DateTime, ForeignKey, Index, String, Uuid
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base


class PhotoAnalysis(Base):
    __tablename__ = "photo_analyses"
    __table_args__ = (
        CheckConstraint(
            "kind IN ('exercise', 'cardio', 'gym')", name="ck_photo_analyses_kind"
        ),
        CheckConstraint(
            "status IN ('pending', 'approved', 'inconclusive', 'rejected')",
            name="ck_photo_analyses_status",
        ),
        CheckConstraint(
            "(kind = 'exercise' AND planned_exercise_id IS NOT NULL) OR "
            "(kind <> 'exercise' AND planned_exercise_id IS NULL)",
            name="ck_photo_analyses_reference",
        ),
        Index(
            "ix_photo_analyses_scope",
            "user_id",
            "session_id",
            "kind",
            "planned_exercise_id",
        ),
    )

    id: Mapped[UUID] = mapped_column(Uuid, primary_key=True)
    user_id: Mapped[UUID] = mapped_column(ForeignKey("users.id"))
    session_id: Mapped[UUID] = mapped_column(Uuid)
    workout_id: Mapped[UUID] = mapped_column(ForeignKey("workouts.id"))
    training_date: Mapped[date] = mapped_column(Date)
    started_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    timezone: Mapped[str] = mapped_column(String(100))
    plan_digest: Mapped[str] = mapped_column(String(64))
    image_digest: Mapped[str] = mapped_column(String(64))
    kind: Mapped[str] = mapped_column(String(16))
    planned_exercise_id: Mapped[UUID | None] = mapped_column(
        ForeignKey("planned_exercises.id")
    )
    captured_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
    status: Mapped[str] = mapped_column(
        String(16), default="pending", server_default="pending"
    )
    reason: Mapped[str | None] = mapped_column(String(300))
    model: Mapped[str | None] = mapped_column(String(120))
    processed_at: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))
    lease_id: Mapped[UUID | None] = mapped_column(Uuid)
    lease_until: Mapped[datetime | None] = mapped_column(DateTime(timezone=True))


class PhotoAnalysisCall(Base):
    __tablename__ = "photo_analysis_calls"
    __table_args__ = (
        Index("ix_photo_analysis_calls_user_time", "user_id", "requested_at"),
        Index("ix_photo_analysis_calls_requested_at", "requested_at"),
    )

    id: Mapped[UUID] = mapped_column(Uuid, primary_key=True, default=uuid4)
    user_id: Mapped[UUID] = mapped_column(ForeignKey("users.id"))
    photo_id: Mapped[UUID] = mapped_column(ForeignKey("photo_analyses.id"), index=True)
    requested_at: Mapped[datetime] = mapped_column(DateTime(timezone=True))
