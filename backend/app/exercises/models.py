from enum import StrEnum
from uuid import UUID, uuid4

from sqlalchemy import (
    Boolean,
    CheckConstraint,
    Column,
    ForeignKey,
    Index,
    String,
    Table,
    Text,
    Uuid,
    func,
    true,
)
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db.base import Base


class EquipmentType(StrEnum):
    MACHINE = "machine"
    FREE_WEIGHT = "free_weight"
    BODYWEIGHT = "bodyweight"
    OTHER = "other"


class ExerciseCategory(StrEnum):
    STRENGTH = "strength"
    CARDIO = "cardio"


class MuscleGroup(Base):
    __tablename__ = "muscle_groups"

    id: Mapped[UUID] = mapped_column(Uuid, primary_key=True, default=uuid4)
    name: Mapped[str] = mapped_column(String(120))
    is_active: Mapped[bool] = mapped_column(
        Boolean, default=True, server_default=true()
    )


Index("uq_muscle_groups_name_ci", func.lower(MuscleGroup.name), unique=True)

exercise_secondary_muscle_groups = Table(
    "exercise_secondary_muscle_groups",
    Base.metadata,
    Column("exercise_id", ForeignKey("exercises.id"), primary_key=True),
    Column("muscle_group_id", ForeignKey("muscle_groups.id"), primary_key=True),
    Index("ix_exercise_secondary_muscle_groups_muscle_group_id", "muscle_group_id"),
)


class Exercise(Base):
    __tablename__ = "exercises"
    __table_args__ = (
        CheckConstraint(
            "equipment_type IN ('machine', 'free_weight', 'bodyweight', 'other')",
            name="ck_exercises_equipment_type",
        ),
        CheckConstraint(
            "category IN ('strength', 'cardio')", name="ck_exercises_category"
        ),
    )

    id: Mapped[UUID] = mapped_column(Uuid, primary_key=True, default=uuid4)
    name: Mapped[str] = mapped_column(String(160))
    primary_muscle_group_id: Mapped[UUID] = mapped_column(
        ForeignKey("muscle_groups.id"), index=True
    )
    equipment_type: Mapped[str] = mapped_column(String(20), index=True)
    category: Mapped[str] = mapped_column(
        String(16), default="strength", server_default="strength", index=True
    )
    equipment: Mapped[str | None] = mapped_column(String(160))
    description: Mapped[str | None] = mapped_column(Text)
    image_url: Mapped[str | None] = mapped_column(String(2083))
    is_active: Mapped[bool] = mapped_column(
        Boolean, default=True, server_default=true()
    )

    primary_muscle_group: Mapped[MuscleGroup] = relationship(lazy="selectin")
    secondary_muscle_groups: Mapped[list[MuscleGroup]] = relationship(
        secondary=exercise_secondary_muscle_groups,
        lazy="selectin",
        order_by=MuscleGroup.name,
    )
