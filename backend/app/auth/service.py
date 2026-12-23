from datetime import datetime
from hmac import new as hmac_new
from secrets import token_urlsafe
from uuid import UUID, uuid4

from fastapi import HTTPException
from sqlalchemy import select, update
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.auth.models import AuthSession, RefreshToken
from app.auth.schemas import Credentials, RegisterRequest, TokenResponse
from app.auth.security import (
    SESSION_LIFETIME,
    access_token,
    dummy_password_hash,
    password_hasher,
    token_digest,
    unauthorized,
    utc_now,
)
from app.core.config import get_auth_settings
from app.users.models import User, UserRole


def register_user(
    db: Session, request: RegisterRequest, *, role: UserRole = UserRole.USER
) -> User:
    user = User(
        name=request.name,
        email=request.email,
        password_hash=password_hasher.hash(request.password.get_secret_value()),
        created_at=utc_now(),
        role=role.value,
    )
    db.add(user)
    try:
        db.commit()
    except IntegrityError:
        db.rollback()
        raise HTTPException(
            status_code=409, detail="Email already registered."
        ) from None
    db.refresh(user)
    return user


def issue_tokens(
    db: Session,
    session: AuthSession,
    now: datetime,
    refresh: str | None = None,
    *,
    existing: bool = False,
) -> TokenResponse:
    refresh = refresh or token_urlsafe(48)
    if not existing:
        db.add(
            RefreshToken(
                session_id=session.id,
                token_hash=token_digest(refresh),
                created_at=now,
            )
        )
    access, expires_in = access_token(session, now)
    session_expires_at = session.expires_at
    db.commit()
    return TokenResponse(
        access_token=access,
        refresh_token=refresh,
        expires_in=expires_in,
        session_expires_at=session_expires_at,
    )


def login(db: Session, request: Credentials) -> TokenResponse:
    user = db.scalar(select(User).where(User.email == request.email).with_for_update())
    stored_hash = user.password_hash if user else dummy_password_hash
    valid = password_hasher.verify(request.password.get_secret_value(), stored_hash)
    if not user or not valid:
        raise unauthorized()

    now = utc_now()
    db.execute(
        update(AuthSession)
        .where(AuthSession.user_id == user.id, AuthSession.revoked_at.is_(None))
        .values(revoked_at=now)
    )
    session = AuthSession(
        id=uuid4(), user_id=user.id, created_at=now, expires_at=now + SESSION_LIFETIME
    )
    db.add(session)
    db.flush()
    return issue_tokens(db, session, now)


def lock_session(db: Session, session_id: UUID) -> AuthSession | None:
    return db.scalar(
        select(AuthSession)
        .where(AuthSession.id == session_id)
        .with_for_update()
        .execution_options(populate_existing=True)
    )


def refresh(db: Session, token: str, recovery_key: str | None = None) -> TokenResponse:
    digest = token_digest(token)
    session_id = db.scalar(
        select(RefreshToken.session_id).where(RefreshToken.token_hash == digest)
    )
    if session_id is None:
        raise unauthorized()

    session = lock_session(db, session_id)
    now = utc_now()
    if session is None or session.revoked_at or session.expires_at <= now:
        raise unauthorized()

    previous = db.scalar(select(RefreshToken).where(RefreshToken.token_hash == digest))
    if previous is None:
        raise unauthorized()
    successor = None
    if recovery_key is not None:
        # The client persists an independent secret before sending the request.
        # Reconstruct only this rotation, while storing token hashes as before.
        secret = get_auth_settings().auth_jwt_secret.get_secret_value().encode()
        message = f"gym-app-refresh-v1:{session.id}:{digest}:{recovery_key}".encode()
        successor = hmac_new(secret, message, "sha256").hexdigest()
    if previous.used_at is not None:
        if successor is not None:
            recovered = db.scalar(
                select(RefreshToken).where(
                    RefreshToken.session_id == session.id,
                    RefreshToken.token_hash == token_digest(successor),
                )
            )
            if recovered is not None and recovered.used_at is None:
                return issue_tokens(db, session, now, successor, existing=True)
            if recovered is not None:
                raise unauthorized()
        session.revoked_at = now
        db.commit()
        raise unauthorized()

    previous.used_at = now
    return issue_tokens(db, session, now, successor)


def logout(db: Session, session_id: UUID) -> None:
    session = lock_session(db, session_id)
    if session is not None and session.revoked_at is None:
        session.revoked_at = utc_now()
        db.commit()
