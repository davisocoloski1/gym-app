from datetime import UTC, datetime
from decimal import Decimal
from typing import Annotated
from uuid import UUID

from pydantic import (
    AwareDatetime,
    BaseModel,
    ConfigDict,
    Field,
    field_validator,
    model_validator,
)

from app.users.models import UserRole


class UserResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)

    id: UUID
    name: str
    email: str
    created_at: datetime
    role: UserRole


MeasurementValue = Annotated[Decimal, Field(gt=0, max_digits=6, decimal_places=2)]


class BodyMeasurementWrite(BaseModel):
    model_config = ConfigDict(extra="forbid")

    id: UUID
    measured_at: AwareDatetime
    weight_kg: MeasurementValue | None = None
    height_cm: MeasurementValue | None = None

    @field_validator("measured_at")
    @classmethod
    def to_utc(cls, value: datetime) -> datetime:
        return value.astimezone(UTC)

    @model_validator(mode="after")
    def require_measurement(self) -> "BodyMeasurementWrite":
        if self.weight_kg is None and self.height_cm is None:
            raise ValueError("At least one measurement is required.")
        return self


class BodyMeasurementResponse(BodyMeasurementWrite):
    model_config = ConfigDict(from_attributes=True)


class BodyMeasurementFilters(BaseModel):
    limit: Annotated[int, Field(ge=1, le=100)] = 50
    offset: Annotated[int, Field(ge=0)] = 0


class LatestBodyMeasurements(BaseModel):
    weight: BodyMeasurementResponse | None
    height: BodyMeasurementResponse | None


class MotivationalMessageWrite(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)
    id: UUID
    text: Annotated[str, Field(min_length=1, max_length=200)]


class MotivationalMessages(BaseModel):
    model_config = ConfigDict(extra="forbid")
    messages: Annotated[list[MotivationalMessageWrite], Field(max_length=15)]

    @model_validator(mode="after")
    def unique_ids(self) -> "MotivationalMessages":
        if len({message.id for message in self.messages}) != len(self.messages):
            raise ValueError("Message IDs must be unique.")
        return self
