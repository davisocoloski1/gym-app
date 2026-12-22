from typing import Any
from uuid import uuid4

from fastapi.testclient import TestClient

PASSWORD = "Test-password123!"


def credentials() -> dict[str, str]:
    return {
        "name": "Test user",
        "email": f"gym-{uuid4().hex}@example.com",
        "password": PASSWORD,
    }


def register(client: TestClient) -> dict[str, str]:
    data = credentials()
    response = client.post("/api/v1/auth/register", json=data)
    assert response.status_code == 201
    assert "password_hash" not in response.json()
    return data


def login(client: TestClient, credentials: dict[str, str]) -> dict[str, Any]:
    response = client.post(
        "/api/v1/auth/login",
        json={"email": credentials["email"], "password": credentials["password"]},
    )
    assert response.status_code == 200
    return response.json()


def bearer(tokens: dict[str, Any]) -> dict[str, str]:
    return {"Authorization": f"Bearer {tokens['access_token']}"}
