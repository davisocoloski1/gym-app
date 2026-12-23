from fastapi import APIRouter, Request, Response

from app.auth import service
from app.auth.dependencies import CurrentSession, Database
from app.auth.rate_limit import enforce_limit
from app.auth.schemas import Credentials, RefreshRequest, RegisterRequest, TokenResponse
from app.users.schemas import UserResponse

router = APIRouter(prefix="/api/v1/auth", tags=["authentication"])


@router.post("/register", status_code=201, response_model=UserResponse)
def register(request: Request, data: RegisterRequest, db: Database) -> UserResponse:
    enforce_limit(db, request, "register", 5)
    return UserResponse.model_validate(service.register_user(db, data))


@router.post("/login", response_model=TokenResponse)
def login(request: Request, data: Credentials, db: Database) -> TokenResponse:
    enforce_limit(db, request, "login", 10, data.email)
    return service.login(db, data)


@router.post("/refresh", response_model=TokenResponse)
def refresh(request: Request, data: RefreshRequest, db: Database) -> TokenResponse:
    enforce_limit(db, request, "refresh", 30)
    return service.refresh(
        db,
        data.refresh_token.get_secret_value(),
        data.recovery_key.get_secret_value() if data.recovery_key else None,
    )


@router.post("/logout", status_code=204)
def logout(db: Database, session: CurrentSession) -> Response:
    service.logout(db, session.id)
    return Response(status_code=204)
