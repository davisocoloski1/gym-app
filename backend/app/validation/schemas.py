from datetime import UTC, datetime
from typing import Annotated, Literal
from uuid import UUID

from pydantic import (
    AwareDatetime,
    BaseModel,
    ConfigDict,
    Field,
    SecretStr,
    field_validator,
)

from app.sessions.schemas import ProofCapture


class PhotoMetadata(ProofCapture):
    session_id: UUID
    workout_id: UUID
    signed_plan: Annotated[SecretStr, Field(min_length=1, max_length=2_000_000)]
    started_at: AwareDatetime
    timezone: Annotated[str, Field(min_length=1, max_length=100)]

    @field_validator("started_at")
    @classmethod
    def start_utc(cls, value: datetime) -> datetime:
        return value.astimezone(UTC)


class PhotoAssessment(BaseModel):
    status: Literal["approved", "inconclusive", "rejected"]
    reason: str


class PhotoAnalysisResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)
    id: UUID
    session_id: UUID
    status: Literal["pending", "approved", "inconclusive", "rejected"]
    reason: str | None
    model: str | None
    processed_at: datetime | None
