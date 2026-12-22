from datetime import UTC, datetime, timedelta
from hashlib import sha256
from secrets import token_urlsafe
from uuid import UUID, uuid4

import jwt
from fastapi import HTTPException
from pwdlib import PasswordHash

from app.auth.models import AuthSession
from app.core.config import get_auth_settings

ACCESS_LIFETIME = timedelta(minutes=15)
SESSION_LIFETIME = timedelta(days=90)
ISSUER = "gym-app"
AUDIENCE = "gym-app-api"
password_hasher = PasswordHash.recommended()
dummy_password_hash = password_hasher.hash(token_urlsafe(32))


def utc_now() -> datetime:
    return datetime.now(UTC)


def unauthorized() -> HTTPException:
    return HTTPException(
        status_code=401,
        detail="Invalid credentials or session.",
        headers={"WWW-Authenticate": "Bearer"},
    )


def token_digest(token: str) -> str:
    return sha256(token.encode()).hexdigest()


def access_token(session: AuthSession, now: datetime) -> tuple[str, int]:
    expires_at = min(now + ACCESS_LIFETIME, session.expires_at)
    payload = {
        "sub": str(session.user_id),
        "sid": str(session.id),
        "jti": str(uuid4()),
        "iat": now,
        "exp": expires_at,
        "iss": ISSUER,
        "aud": AUDIENCE,
        "type": "access",
    }
    secret = get_auth_settings().auth_jwt_secret.get_secret_value()
    return jwt.encode(payload, secret, algorithm="HS256"), int(
        (expires_at - now).total_seconds()
    )


def decode_access_token(token: str) -> tuple[UUID, UUID]:
    secret = get_auth_settings().auth_jwt_secret.get_secret_value()
    try:
        claims = jwt.decode(
            token,
            secret,
            algorithms=["HS256"],
            issuer=ISSUER,
            audience=AUDIENCE,
            options={
                "require": ["sub", "sid", "jti", "exp", "iat", "iss", "aud", "type"]
            },
        )
        if claims["type"] != "access":
            raise ValueError("Invalid token type.")
        return UUID(claims["sub"]), UUID(claims["sid"])
    except (jwt.InvalidTokenError, ValueError, TypeError, AttributeError):
        raise unauthorized() from None
