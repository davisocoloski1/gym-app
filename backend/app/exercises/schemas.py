from typing import Annotated
from uuid import UUID

from pydantic import BaseModel, ConfigDict, Field, HttpUrl, model_validator

from app.exercises.models import EquipmentType, ExerciseCategory


class MuscleGroupWrite(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True, extra="forbid")
    name: Annotated[str, Field(min_length=1, max_length=120)]
    is_active: bool = True


class MuscleGroupResponse(MuscleGroupWrite):
    model_config = ConfigDict(from_attributes=True)
    id: UUID


class ExerciseWrite(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True, extra="forbid")
    name: Annotated[str, Field(min_length=1, max_length=160)]
    primary_muscle_group_id: UUID
    secondary_muscle_group_ids: list[UUID] = Field(default_factory=list)
    equipment_type: EquipmentType
    category: ExerciseCategory = ExerciseCategory.STRENGTH
    equipment: Annotated[str | None, Field(min_length=1, max_length=160)] = None
    description: Annotated[str | None, Field(max_length=4000)] = None
    image_url: HttpUrl | None = None
    is_active: bool = True

    @model_validator(mode="after")
    def unique_muscle_groups(self) -> "ExerciseWrite":
        secondary = set(self.secondary_muscle_group_ids)
        if len(secondary) != len(self.secondary_muscle_group_ids):
            raise ValueError("Secondary muscle groups must be unique.")
        if self.primary_muscle_group_id in secondary:
            raise ValueError("The primary muscle group cannot also be secondary.")
        return self


class ExerciseResponse(BaseModel):
    model_config = ConfigDict(from_attributes=True)
    id: UUID
    name: str
    primary_muscle_group: MuscleGroupResponse
    secondary_muscle_groups: list[MuscleGroupResponse]
    equipment_type: EquipmentType
    category: ExerciseCategory
    equipment: str | None
    description: str | None
    image_url: HttpUrl | None
    is_active: bool


class CatalogFilters(BaseModel):
    model_config = ConfigDict(str_strip_whitespace=True)
    search: Annotated[str | None, Field(max_length=160)] = None
    include_inactive: bool = False
    limit: Annotated[int, Field(ge=1, le=100)] = 50
    offset: Annotated[int, Field(ge=0)] = 0


class ExerciseFilters(CatalogFilters):
    muscle_group_id: UUID | None = None
    equipment_type: EquipmentType | None = None
    category: ExerciseCategory | None = None
    equipment: Annotated[str | None, Field(max_length=160)] = None


class Page[T](BaseModel):
    items: list[T]
    total: int
    limit: int
    offset: int
