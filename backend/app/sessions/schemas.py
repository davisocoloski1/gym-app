from datetime import UTC, date, datetime
from decimal import Decimal
from enum import StrEnum
from typing import Annotated, Literal
from uuid import UUID

from pydantic import (
    AwareDatetime,
    BaseModel,
    ConfigDict,
    Field,
    SecretStr,
    field_validator,
    model_validator,
)

from app.workouts.schemas import WorkoutPlanResponse

PositiveInt = Annotated[int, Field(gt=0, le=2_147_483_647)]


class SetResult(BaseModel):
    model_config = ConfigDict(extra="forbid")
    repetitions: PositiveInt
    weight_kg: Annotated[Decimal, Field(ge=0, max_digits=10, decimal_places=3)]
    weight_per_side: bool | None = None

    @field_validator("weight_kg")
    @classmethod
    def normalize_weight(cls, value: Decimal) -> Decimal:
        return value.quantize(Decimal("0.001"))


class ExerciseResult(BaseModel):
    model_config = ConfigDict(extra="forbid")
    planned_exercise_id: UUID
    sets: list[SetResult] = Field(default_factory=list)


class ActivityResult(BaseModel):
    model_config = ConfigDict(extra="forbid")
    duration_seconds: PositiveInt
    distance_meters: Annotated[int | None, Field(ge=0, le=2_147_483_647)] = None


class ProofKind(StrEnum):
    EXERCISE = "exercise"
    CARDIO = "cardio"
    GYM = "gym"


class AdministrativeAction(BaseModel):
    model_config = ConfigDict(extra="forbid")
    kind: Literal["exercise", "cardio", "gym", "strength_goal", "cardio_goal"]
    planned_exercise_id: UUID | None = None
    decision: Literal["waived", "accept_result", "manual_approval", "incomplete"]
    decided_at: AwareDatetime
    reason: Annotated[str | None, Field(max_length=300)] = None

    @field_validator("decided_at")
    @classmethod
    def to_utc(cls, value: datetime) -> datetime:
        return value.astimezone(UTC)

    @model_validator(mode="after")
    def validate_target(self) -> "AdministrativeAction":
        if (self.kind == "exercise") != (self.planned_exercise_id is not None):
            raise ValueError("Invalid administrative target.")
        if (self.kind in {"strength_goal", "cardio_goal"}) != (
            self.decision == "incomplete"
        ):
            raise ValueError("Invalid administrative decision.")
        return self


class AdministrativeActionResponse(AdministrativeAction):
    actor_id: UUID


class ProofCapture(BaseModel):
    model_config = ConfigDict(extra="forbid")
    id: UUID
    kind: ProofKind
    planned_exercise_id: UUID | None = None
    captured_at: AwareDatetime

    @field_validator("captured_at")
    @classmethod
    def to_utc(cls, value: datetime) -> datetime:
        return value.astimezone(UTC)


class SessionSync(BaseModel):
    model_config = ConfigDict(extra="forbid")
    id: UUID
    workout_id: UUID
    signed_plan: Annotated[SecretStr, Field(min_length=1, max_length=2_000_000)]
    started_at: AwareDatetime
    finished_at: AwareDatetime
    timezone: Annotated[str, Field(min_length=1, max_length=100)]
    exercises: list[ExerciseResult]
    cardio: ActivityResult | None = None
    warmup: ActivityResult | None = None
    proofs: list[ProofCapture]
    administrative_actions: list[AdministrativeAction] = Field(default_factory=list)

    @field_validator("started_at", "finished_at")
    @classmethod
    def to_utc(cls, value: datetime) -> datetime:
        return value.astimezone(UTC)


class SessionSetResponse(SetResult):
    model_config = ConfigDict(from_attributes=True)
    id: UUID
    position: int


class SessionExerciseResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)
    id: UUID
    planned_exercise_id: UUID
    exercise_id: UUID
    position: int
    planned_sets: int
    is_complete: bool
    sets: list[SessionSetResponse]


class ProofResponse(ProofCapture):
    model_config = ConfigDict(from_attributes=True)
    status: str
    reason: str | None
    processed_at: datetime | None


class SessionResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)
    id: UUID
    plan_id: UUID
    workout_id: UUID
    started_at: datetime
    finished_at: datetime
    training_date: date
    timezone: str
    plan_snapshot: WorkoutPlanResponse
    planned_exercise_count: int
    completed_exercise_count: int
    strength_completion_percent: float
    cardio_completion_percent: float | None
    cardio_duration_seconds: int | None
    cardio_distance_meters: int | None
    warmup_duration_seconds: int | None
    warmup_distance_meters: int | None
    validation_status: str
    sync_complete: bool
    exercises: list[SessionExerciseResponse]
    proofs: list[ProofResponse]
    administrative_actions: list[AdministrativeActionResponse] = Field(
        default_factory=list
    )
    next_workout_id: UUID | None = None


class DailyStatus(BaseModel):
    training_date: date
    session_id: UUID | None
    can_start: bool


class HistoryFilters(BaseModel):
    date_from: date | None = None
    date_to: date | None = None
    limit: Annotated[int, Field(ge=1, le=100)] = 50
    offset: Annotated[int, Field(ge=0)] = 0

    @model_validator(mode="after")
    def validate_date_range(self) -> "HistoryFilters":
        if self.date_from and self.date_to and self.date_from > self.date_to:
            raise ValueError("Invalid date range.")
        return self


class SessionHistoryItem(BaseModel):
    id: UUID
    plan_id: UUID
    workout_id: UUID
    plan_name: str
    workout_name: str
    started_at: datetime
    finished_at: datetime
    training_date: date
    timezone: str
    strength_completion_percent: float
    cardio_completion_percent: float | None
    cardio_duration_seconds: int | None
    cardio_distance_meters: int | None
    validation_status: str
    sync_complete: bool
    administrative_actions: list[AdministrativeActionResponse] = Field(
        default_factory=list
    )


class ExerciseHistoryItem(BaseModel):
    model_config = ConfigDict(from_attributes=True)
    session_id: UUID
    training_date: date
    started_at: datetime
    validation_status: str
    set_count: int
    total_repetitions: int
    max_weight_kg: Decimal
    max_total_weight_kg: Decimal | None = None
    max_per_side_weight_kg: Decimal | None = None
    max_unknown_weight_kg: Decimal | None = None
