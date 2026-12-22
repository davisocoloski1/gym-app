from datetime import timedelta
from hashlib import sha256
from hmac import new
from ipaddress import ip_address
from math import ceil
from os import getenv

from fastapi import HTTPException, Request
from sqlalchemy import case
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.orm import Session

from app.auth.models import AuthRateLimit
from app.auth.security import utc_now
from app.core.config import get_auth_settings

WINDOW = timedelta(minutes=1)


def client_address(request: Request) -> str:
    if getenv("RENDER") != "true":
        return request.client.host if request.client else "unknown"

    # Public ingress on Render goes through Cloudflare. Render appends to XFF,
    # so its leftmost value can be supplied by the caller. The service is the
    # only one in its workspace and has no private-network API consumers.
    addresses = request.headers.getlist("cf-connecting-ip")
    if len(addresses) == 1 and "%" not in addresses[0]:
        try:
            return str(ip_address(addresses[0]))
        except ValueError:
            pass
    # Fail closed into a shared bucket if the edge address is unavailable.
    return "render-unknown"


def enforce_limit(
    db: Session,
    request: Request,
    operation: str,
    limit: int,
    email: str | None = None,
) -> None:
    now = utc_now()
    secret = get_auth_settings().auth_jwt_secret.get_secret_value().encode()
    client = client_address(request)
    limits = [(f"{operation}:ip:{client}", limit)]
    if email is not None:
        limits.append((f"{operation}:email:{email}", 5))

    retry_after = 0
    for identifier, maximum in limits:
        key = new(secret, identifier.encode(), sha256).hexdigest()
        expired = AuthRateLimit.window_started_at <= now - WINDOW
        statement = insert(AuthRateLimit).values(
            key=key, window_started_at=now, attempts=1
        )
        statement = statement.on_conflict_do_update(
            index_elements=[AuthRateLimit.key],
            set_={
                "window_started_at": case(
                    (expired, now), else_=AuthRateLimit.window_started_at
                ),
                "attempts": case((expired, 1), else_=AuthRateLimit.attempts + 1),
            },
        ).returning(AuthRateLimit.attempts, AuthRateLimit.window_started_at)
        attempts, started = db.execute(statement).one()
        if attempts > maximum:
            retry_after = max(
                retry_after, 1, ceil((started + WINDOW - now).total_seconds())
            )
            break

    db.commit()
    if retry_after:
        raise HTTPException(
            status_code=429,
            detail="Too many authentication requests.",
            headers={"Retry-After": str(retry_after)},
        )
