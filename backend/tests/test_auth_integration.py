from datetime import UTC, datetime, timedelta
from secrets import token_hex

import pytest
from sqlalchemy import select, update

from app.auth.models import AuthSession, RefreshToken
from app.auth.security import access_token, decode_access_token, token_digest
from app.users.models import User
from tests.helpers import PASSWORD, bearer, login, register

pytestmark = pytest.mark.integration


def test_registration_and_user_isolation(auth_client) -> None:
    client, db = auth_client
    first = register(client)
    second = register(client)
    assert client.post("/api/v1/auth/register", json=first).status_code == 409
    user = db.scalar(select(User).where(User.email == first["email"]))
    assert user.password_hash.startswith("$argon2")
    assert user.password_hash != PASSWORD
    assert client.get("/api/v1/users/me").status_code == 401
    first_tokens = login(client, first)
    second_tokens = login(client, second)
    assert (
        client.get("/api/v1/users/me", headers=bearer(first_tokens)).json()["email"]
        == first["email"]
    )
    assert (
        client.get("/api/v1/users/me", headers=bearer(second_tokens)).json()["email"]
        == second["email"]
    )


def test_rotation_replay_and_session_isolation(auth_client) -> None:
    client, db = auth_client
    credentials = register(client)
    initial = login(client, credentials)
    separate = login(client, register(client))
    assert initial["expires_in"] == 900
    expiry = datetime.fromisoformat(initial["session_expires_at"])
    assert timedelta(days=89) < expiry - datetime.now(UTC) < timedelta(days=91)
    old_token = initial["refresh_token"]
    stored = db.scalar(
        select(RefreshToken).where(RefreshToken.token_hash == token_digest(old_token))
    )
    assert stored is not None
    db.commit()
    response = client.post("/api/v1/auth/refresh", json={"refresh_token": old_token})
    assert response.status_code == 200
    updated = response.json()
    assert updated["refresh_token"] != old_token
    assert updated["access_token"] != initial["access_token"]
    assert updated["session_expires_at"] == initial["session_expires_at"]
    assert (
        client.post(
            "/api/v1/auth/refresh", json={"refresh_token": old_token}
        ).status_code
        == 401
    )
    assert client.get("/api/v1/users/me", headers=bearer(updated)).status_code == 401
    assert client.get("/api/v1/users/me", headers=bearer(separate)).status_code == 200
    assert (
        client.post("/api/v1/auth/logout", headers=bearer(separate)).status_code == 204
    )
    assert client.get("/api/v1/users/me", headers=bearer(separate)).status_code == 401


def test_refresh_response_loss_recovers_same_rotation(auth_client) -> None:
    client, db = auth_client
    initial = login(client, register(client))
    payload = {"refresh_token": initial["refresh_token"], "recovery_key": token_hex(32)}
    first = client.post("/api/v1/auth/refresh", json=payload)
    assert first.status_code == 200
    recovered = client.post("/api/v1/auth/refresh", json=payload)
    assert recovered.status_code == 200
    assert recovered.json()["refresh_token"] == first.json()["refresh_token"]
    assert recovered.json()["session_expires_at"] == initial["session_expires_at"]
    _, session_id = decode_access_token(initial["access_token"])
    assert (
        len(
            list(
                db.scalars(
                    select(RefreshToken).where(RefreshToken.session_id == session_id)
                )
            )
        )
        == 2
    )
    next_payload = {
        "refresh_token": recovered.json()["refresh_token"],
        "recovery_key": token_hex(32),
    }
    latest = client.post("/api/v1/auth/refresh", json=next_payload)
    assert latest.status_code == 200
    assert client.post("/api/v1/auth/refresh", json=payload).status_code == 401
    assert (
        client.get("/api/v1/users/me", headers=bearer(latest.json())).status_code == 200
    )
    assert (
        client.post(
            "/api/v1/auth/refresh", json={**next_payload, "recovery_key": token_hex(32)}
        ).status_code
        == 401
    )
    assert (
        client.get("/api/v1/users/me", headers=bearer(latest.json())).status_code == 401
    )


def test_expired_session_cannot_refresh(auth_client) -> None:
    client, db = auth_client
    tokens = login(client, register(client))
    _, session_id = decode_access_token(tokens["access_token"])
    db.execute(
        update(AuthSession)
        .where(AuthSession.id == session_id)
        .values(expires_at=datetime.now(UTC) - timedelta(seconds=1))
    )
    db.commit()
    assert client.get("/api/v1/users/me", headers=bearer(tokens)).status_code == 401
    assert (
        client.post(
            "/api/v1/auth/refresh", json={"refresh_token": tokens["refresh_token"]}
        ).status_code
        == 401
    )


def test_access_expiry_and_logout(auth_client) -> None:
    client, db = auth_client
    credentials = register(client)
    first = login(client, credentials)
    _, session_id = decode_access_token(first["access_token"])
    session = db.get(AuthSession, session_id)
    expired, _ = access_token(session, datetime.now(UTC) - timedelta(minutes=16))
    db.commit()
    assert (
        client.get(
            "/api/v1/users/me", headers={"Authorization": f"Bearer {expired}"}
        ).status_code
        == 401
    )
    response = client.post(
        "/api/v1/auth/refresh", json={"refresh_token": first["refresh_token"]}
    )
    assert response.status_code == 200
    renewed = response.json()
    assert (
        client.post("/api/v1/auth/logout", headers=bearer(renewed)).status_code == 204
    )
    assert client.get("/api/v1/users/me", headers=bearer(renewed)).status_code == 401
    assert (
        client.post(
            "/api/v1/auth/refresh", json={"refresh_token": renewed["refresh_token"]}
        ).status_code
        == 401
    )


def test_new_login_revokes_previous_session(auth_client) -> None:
    client, db = auth_client
    credentials = register(client)
    first = login(client, credentials)
    invalid = {**credentials, "password": "incorrect-password!"}
    assert client.post("/api/v1/auth/login", json=invalid).status_code == 401
    assert client.get("/api/v1/users/me", headers=bearer(first)).status_code == 200
    second = login(client, credentials)
    assert client.get("/api/v1/users/me", headers=bearer(first)).status_code == 401
    assert (
        client.post(
            "/api/v1/auth/refresh", json={"refresh_token": first["refresh_token"]}
        ).status_code
        == 401
    )
    assert client.get("/api/v1/users/me", headers=bearer(second)).status_code == 200
    user_id, _ = decode_access_token(second["access_token"])
    active = list(
        db.scalars(
            select(AuthSession).where(
                AuthSession.user_id == user_id, AuthSession.revoked_at.is_(None)
            )
        )
    )
    assert len(active) == 1


def test_invalid_password_and_rate_limiting(auth_client) -> None:
    client, _ = auth_client
    invalid = {"name": "Test", "email": "invalid@example.com", "password": "weak"}
    response = client.post("/api/v1/auth/register", json=invalid)
    assert response.status_code == 422
    assert "weak" not in response.text
    credentials = register(client)
    credentials["password"] = "incorrect-password!"
    for _ in range(5):
        assert client.post("/api/v1/auth/login", json=credentials).status_code == 401
    response = client.post("/api/v1/auth/login", json=credentials)
    assert response.status_code == 429
    assert int(response.headers["Retry-After"]) >= 1
