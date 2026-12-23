from typing import Annotated

from fastapi import APIRouter, Query, Response

from app.auth.dependencies import CurrentUser, Database
from app.exercises.schemas import Page
from app.users import service
from app.users.schemas import (
    BodyMeasurementFilters,
    BodyMeasurementResponse,
    BodyMeasurementWrite,
    LatestBodyMeasurements,
    MotivationalMessages,
    UserResponse,
)

router = APIRouter(prefix="/api/v1/users", tags=["users"])


@router.get("/me", response_model=UserResponse)
def me(user: CurrentUser) -> UserResponse:
    return UserResponse.model_validate(user)


@router.get("/me/motivational-messages", response_model=MotivationalMessages)
def get_messages(db: Database, user: CurrentUser) -> MotivationalMessages:
    return service.list_messages(db, user)


@router.put("/me/motivational-messages", response_model=MotivationalMessages)
def replace_messages(
    data: MotivationalMessages, db: Database, user: CurrentUser
) -> MotivationalMessages:
    return service.replace_messages(db, user, data)


@router.post(
    "/me/body-measurements",
    status_code=201,
    response_model=BodyMeasurementResponse,
    responses={
        200: {"model": BodyMeasurementResponse, "description": "Already recorded"},
        409: {"description": "Conflicting measurement ID"},
    },
)
def create_measurement(
    data: BodyMeasurementWrite, db: Database, user: CurrentUser, response: Response
) -> BodyMeasurementResponse:
    measurement, created = service.save_measurement(db, user, data)
    if not created:
        response.status_code = 200
    return BodyMeasurementResponse.model_validate(measurement)


@router.get("/me/body-measurements", response_model=Page[BodyMeasurementResponse])
def list_measurements(
    db: Database, user: CurrentUser, filters: Annotated[BodyMeasurementFilters, Query()]
) -> Page[BodyMeasurementResponse]:
    items, total = service.list_measurements(db, user, filters)
    return Page[BodyMeasurementResponse](
        items=[BodyMeasurementResponse.model_validate(item) for item in items],
        total=total,
        limit=filters.limit,
        offset=filters.offset,
    )


@router.get("/me/body-measurements/latest", response_model=LatestBodyMeasurements)
def latest_measurements(db: Database, user: CurrentUser) -> LatestBodyMeasurements:
    return service.latest_measurements(db, user)
