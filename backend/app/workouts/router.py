from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Query, Response

from app.auth.dependencies import CurrentUser, Database
from app.exercises.schemas import Page
from app.sessions.planning import plan_response, sign_plan
from app.workouts import service
from app.workouts.schemas import (
    CopyRequest,
    PlanFilters,
    WorkoutPlanCreate,
    WorkoutPlanResponse,
    WorkoutPlanWrite,
    WorkoutResponse,
)

router = APIRouter(prefix="/api/v1/workout-plans", tags=["workout plans"])


class ActiveWorkoutPlanResponse(WorkoutPlanResponse):
    signed_plan: str


@router.get("", response_model=Page[WorkoutPlanResponse])
def list_plans(
    db: Database, user: CurrentUser, filters: Annotated[PlanFilters, Query()]
) -> Page[WorkoutPlanResponse]:
    items, total = service.list_plans(db, user, filters)
    return Page[WorkoutPlanResponse](
        items=[plan_response(db, item) for item in items],
        total=total,
        limit=filters.limit,
        offset=filters.offset,
    )


@router.get("/active", response_model=ActiveWorkoutPlanResponse | None)
def get_active_plan(
    db: Database, user: CurrentUser
) -> ActiveWorkoutPlanResponse | None:
    plan = service.active_plan(db, user)
    if plan is None:
        return None
    result = plan_response(db, plan)
    return ActiveWorkoutPlanResponse(
        **result.model_dump(), signed_plan=sign_plan(result, user.id)
    )


@router.get("/{plan_id}", response_model=WorkoutPlanResponse)
def get_plan(plan_id: UUID, db: Database, user: CurrentUser) -> WorkoutPlanResponse:
    return plan_response(db, service.get_plan(db, plan_id, user))


@router.post("", status_code=201, response_model=WorkoutPlanResponse)
def create_plan(
    data: WorkoutPlanCreate, db: Database, user: CurrentUser
) -> WorkoutPlanResponse:
    return plan_response(db, service.create_plan(db, user, data))


@router.put("/{plan_id}", response_model=WorkoutPlanResponse)
def update_plan(
    plan_id: UUID,
    data: WorkoutPlanWrite,
    db: Database,
    user: CurrentUser,
) -> WorkoutPlanResponse:
    plan = service.get_plan(db, plan_id, user, for_write=True)
    return plan_response(db, service.save_plan(db, plan, data))


@router.post("/{plan_id}/copy", status_code=201, response_model=WorkoutPlanResponse)
def copy_plan(
    plan_id: UUID,
    data: CopyRequest,
    db: Database,
    user: CurrentUser,
) -> WorkoutPlanResponse:
    return plan_response(db, service.copy_template(db, user, plan_id, data.name))


@router.post("/{plan_id}/activate", response_model=WorkoutPlanResponse)
def activate_plan(
    plan_id: UUID, db: Database, user: CurrentUser
) -> WorkoutPlanResponse:
    return plan_response(db, service.activate_plan(db, plan_id, user))


@router.delete("/{plan_id}", status_code=204)
def delete_plan(plan_id: UUID, db: Database, user: CurrentUser) -> Response:
    service.archive_plan(db, plan_id, user)
    return Response(status_code=204)


@router.get(
    "/{plan_id}/workouts/{workout_id}/execution", response_model=WorkoutResponse
)
def workout_for_execution(
    plan_id: UUID, workout_id: UUID, db: Database, user: CurrentUser
) -> WorkoutResponse:
    return WorkoutResponse.model_validate(
        service.workout_for_execution(db, plan_id, workout_id, user)
    )
