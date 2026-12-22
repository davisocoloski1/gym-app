from typing import Annotated
from uuid import UUID

from fastapi import APIRouter, Query, Response

from app.auth.dependencies import CurrentUser, Database
from app.exercises.schemas import Page
from app.sessions import history, service
from app.sessions.schemas import (
    DailyStatus,
    ExerciseHistoryItem,
    HistoryFilters,
    SessionHistoryItem,
    SessionResponse,
    SessionSync,
)

router = APIRouter(prefix="/api/v1/sessions", tags=["workout sessions"])


@router.get("", response_model=Page[SessionHistoryItem])
def list_sessions(
    db: Database, user: CurrentUser, filters: Annotated[HistoryFilters, Query()]
) -> Page[SessionHistoryItem]:
    return history.session_history(db, user, filters)


@router.get("/exercise-history/{exercise_id}", response_model=Page[ExerciseHistoryItem])
def list_exercise_history(
    exercise_id: UUID,
    db: Database,
    user: CurrentUser,
    filters: Annotated[HistoryFilters, Query()],
) -> Page[ExerciseHistoryItem]:
    return history.exercise_history(db, user, exercise_id, filters)


@router.get("/today", response_model=DailyStatus)
def today(db: Database, user: CurrentUser, timezone: str) -> DailyStatus:
    return service.daily_status(db, user, timezone)


@router.post(
    "/sync",
    response_model=SessionResponse,
    status_code=201,
    responses={
        200: {"model": SessionResponse, "description": "Already synchronized"},
        409: {"description": "Conflicting session or training day"},
    },
)
def sync(
    data: SessionSync, db: Database, user: CurrentUser, response: Response
) -> SessionResponse:
    session, created = service.sync_session(db, user, data)
    if not created:
        response.status_code = 200
    return service.session_response(db, session)


@router.get("/{session_id}", response_model=SessionResponse)
def get_session(session_id: UUID, db: Database, user: CurrentUser) -> SessionResponse:
    return service.session_response(db, service.get_session(db, session_id, user))
