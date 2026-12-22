from typing import Annotated

from fastapi import Depends, HTTPException
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy.orm import Session

from app.auth.models import AuthSession
from app.auth.security import decode_access_token, unauthorized, utc_now
from app.db.session import get_session
from app.users.models import User, UserRole

Database = Annotated[Session, Depends(get_session)]
bearer = HTTPBearer(auto_error=False)


def get_current_session(
    db: Database,
    credentials: Annotated[HTTPAuthorizationCredentials | None, Depends(bearer)],
) -> AuthSession:
    if credentials is None:
        raise unauthorized()
    user_id, session_id = decode_access_token(credentials.credentials)
    session = db.get(AuthSession, session_id)
    if (
        session is None
        or session.user_id != user_id
        or session.revoked_at
        or session.expires_at <= utc_now()
    ):
        raise unauthorized()
    return session


CurrentSession = Annotated[AuthSession, Depends(get_current_session)]


def get_current_user(db: Database, session: CurrentSession) -> User:
    user = db.get(User, session.user_id)
    if user is None:
        raise unauthorized()
    return user


CurrentUser = Annotated[User, Depends(get_current_user)]


def get_admin_user(user: CurrentUser) -> User:
    if user.role != UserRole.ADMIN:
        raise HTTPException(status_code=403, detail="Administrator access required.")
    return user


AdminUser = Annotated[User, Depends(get_admin_user)]
