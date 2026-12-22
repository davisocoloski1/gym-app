from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Query, Response

from app.auth.dependencies import AdminUser, CurrentUser, Database
from app.exercises import service
from app.exercises.schemas import (
    CatalogFilters,
    ExerciseFilters,
    ExerciseResponse,
    ExerciseWrite,
    MuscleGroupResponse,
    MuscleGroupWrite,
    Page,
)
from app.users.models import UserRole

router = APIRouter(prefix="/api/v1", tags=["exercise catalog"])


@router.get("/muscle-groups", response_model=Page[MuscleGroupResponse])
def list_groups(
    db: Database, user: CurrentUser, filters: Annotated[CatalogFilters, Query()]
) -> Page[MuscleGroupResponse]:
    items, total = service.list_groups(db, filters, user)
    return Page[MuscleGroupResponse](
        items=[MuscleGroupResponse.model_validate(item) for item in items],
        total=total,
        limit=filters.limit,
        offset=filters.offset,
    )


@router.get("/muscle-groups/{group_id}", response_model=MuscleGroupResponse)
def get_group(group_id: UUID, db: Database, user: CurrentUser) -> MuscleGroupResponse:
    group = service.get_group(
        db, group_id, include_inactive=user.role == UserRole.ADMIN
    )
    return MuscleGroupResponse.model_validate(group)


@router.post("/muscle-groups", status_code=201, response_model=MuscleGroupResponse)
def create_group(
    data: MuscleGroupWrite, db: Database, admin: AdminUser
) -> MuscleGroupResponse:
    return MuscleGroupResponse.model_validate(service.save_group(db, data))


@router.put("/muscle-groups/{group_id}", response_model=MuscleGroupResponse)
def update_group(
    group_id: UUID, data: MuscleGroupWrite, db: Database, admin: AdminUser
) -> MuscleGroupResponse:
    group = service.get_group(db, group_id, include_inactive=True, lock=True)
    return MuscleGroupResponse.model_validate(service.save_group(db, data, group))


@router.delete("/muscle-groups/{group_id}", status_code=204)
def deactivate_group(group_id: UUID, db: Database, admin: AdminUser) -> Response:
    group = service.get_group(db, group_id, include_inactive=True, lock=True)
    service.save_group(db, MuscleGroupWrite(name=group.name, is_active=False), group)
    return Response(status_code=204)


@router.get("/exercises", response_model=Page[ExerciseResponse])
def list_exercises(
    db: Database, user: CurrentUser, filters: Annotated[ExerciseFilters, Query()]
) -> Page[ExerciseResponse]:
    items, total = service.list_exercises(db, filters, user)
    return Page[ExerciseResponse](
        items=[ExerciseResponse.model_validate(item) for item in items],
        total=total,
        limit=filters.limit,
        offset=filters.offset,
    )


@router.get("/exercises/{exercise_id}", response_model=ExerciseResponse)
def get_exercise(
    exercise_id: UUID, db: Database, user: CurrentUser
) -> ExerciseResponse:
    exercise = service.get_exercise(
        db, exercise_id, include_inactive=user.role == UserRole.ADMIN
    )
    return ExerciseResponse.model_validate(exercise)


@router.post("/exercises", status_code=201, response_model=ExerciseResponse)
def create_exercise(
    data: ExerciseWrite, db: Database, admin: AdminUser
) -> ExerciseResponse:
    return ExerciseResponse.model_validate(service.save_exercise(db, data))


@router.put("/exercises/{exercise_id}", response_model=ExerciseResponse)
def update_exercise(
    exercise_id: UUID, data: ExerciseWrite, db: Database, admin: AdminUser
) -> ExerciseResponse:
    exercise = service.get_exercise(db, exercise_id, include_inactive=True, lock=True)
    return ExerciseResponse.model_validate(service.save_exercise(db, data, exercise))


@router.delete("/exercises/{exercise_id}", status_code=204)
def deactivate_exercise(exercise_id: UUID, db: Database, admin: AdminUser) -> Response:
    service.deactivate_exercise(db, exercise_id)
    return Response(status_code=204)
