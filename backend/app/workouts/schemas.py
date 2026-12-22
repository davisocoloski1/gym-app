from typing import Annotated, Literal
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field, model_validator

from app.exercises.schemas import ExerciseResponse


class PlannedExerciseWrite(BaseModel):
    model_config = ConfigDict(extra="forbid")
    id: UUID | None = None
    exercise_id: UUID
    sets: Annotated[int | None, Field(gt=0, le=2_147_483_647)] = None
    min_reps: Annotated[int, Field(gt=0, le=2_147_483_647)] = 8
    max_reps: Annotated[int, Field(gt=0, le=2_147_483_647)] = 12

    @model_validator(mode="after")
    def validate_rep_range(self) -> "PlannedExerciseWrite":
        if self.min_reps > self.max_reps:
            raise ValueError("Minimum repetitions cannot exceed maximum repetitions.")
        return self


class CardioWrite(BaseModel):
    model_config = ConfigDict(extra="forbid")
    exercise_id: UUID
    duration_seconds: Annotated[int | None, Field(gt=0, le=2_147_483_647)] = None
    distance_meters: Annotated[int | None, Field(gt=0, le=2_147_483_647)] = None


class WarmupWrite(BaseModel):
    model_config = ConfigDict(extra="forbid")
    exercise_id: UUID
    duration_seconds: Annotated[int | None, Field(gt=0, le=600)] = None


class WorkoutWrite(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True, extra="forbid")
    id: UUID | None = None
    name: Annotated[str, Field(min_length=1, max_length=120)]
    rest_between_sets_seconds: Annotated[int, Field(ge=0, le=180)] = 60
    rest_between_exercises_seconds: Annotated[int, Field(ge=0, le=300)] = 120
    exercises: list[PlannedExerciseWrite] = Field(default_factory=list)
    cardio: CardioWrite | None = None
    warmup: WarmupWrite | None = None


class WorkoutPlanWrite(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True, extra="forbid")
    name: Annotated[str, Field(min_length=1, max_length=120)]
    description: Annotated[str | None, Field(max_length=4000)] = None
    workouts: list[WorkoutWrite] = Field(default_factory=list)


class WorkoutPlanCreate(WorkoutPlanWrite):
    is_template: bool = False


class CopyRequest(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True, extra="forbid")
    name: Annotated[str | None, Field(min_length=1, max_length=120)] = None


class PlanFilters(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True)
    kind: Literal["all", "personal", "template"] = "all"
    search: Annotated[str | None, Field(max_length=120)] = None
    limit: Annotated[int, Field(ge=1, le=100)] = 50
    offset: Annotated[int, Field(ge=0)] = 0


class PlannedExerciseResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)
    id: UUID
    position: int
    exercise: ExerciseResponse
    sets: int | None
    min_reps: int
    max_reps: int


class CardioResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)
    exercise: ExerciseResponse
    duration_seconds: int | None
    distance_meters: int | None


class WarmupResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)
    exercise: ExerciseResponse
    duration_seconds: int | None


class WorkoutResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True, populate_by_name=True)
    id: UUID
    name: str
    position: int
    rest_between_sets_seconds: int
    rest_between_exercises_seconds: int
    is_complete: bool
    exercises: list[PlannedExerciseResponse] = Field(
        validation_alias="active_exercises"
    )
    cardio: CardioResponse | None
    warmup: WarmupResponse | None


class WorkoutPlanResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True, populate_by_name=True)
    id: UUID
    name: str
    description: str | None
    is_template: bool
    is_active: bool
    is_complete: bool
    has_cardio: bool
    next_workout_id: UUID | None
    workouts: list[WorkoutResponse] = Field(validation_alias="active_workouts")
