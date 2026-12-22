from uuid import UUID, uuid4

import pytest
from fastapi.testclient import TestClient
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.auth.schemas import RegisterRequest
from app.exercises.service import get_exercise
from app.users.models import User
from app.users.seed_admin import seed_admin
from tests.helpers import bearer, credentials, login, register

pytestmark = pytest.mark.integration
GROUPS = "/api/v1/muscle-groups"
EXERCISES = "/api/v1/exercises"


def admin_headers(client: TestClient, db: Session) -> dict[str, str]:
    data = credentials()
    assert seed_admin(db, RegisterRequest.model_validate(data))
    return bearer(login(client, data))


def create_group(client: TestClient, headers: dict[str, str], name: str) -> dict:
    response = client.post(GROUPS, json={"name": name}, headers=headers)
    assert response.status_code == 201, response.status_code
    return response.json()


def exercise_data(primary: str, secondary: str) -> dict:
    return {
        "name": "Bench press example",
        "primary_muscle_group_id": primary,
        "secondary_muscle_group_ids": [secondary],
        "equipment_type": "free_weight",
        "equipment": "Barbell and bench",
        "description": "Exercise demonstration",
        "image_url": "https://example.com/illustration.png",
    }


def test_admin_seed_and_public_registration(auth_client) -> None:
    client, db = auth_client
    normal = credentials()
    response = client.post("/api/v1/auth/register", json={**normal, "role": "admin"})
    assert response.status_code == 201
    assert response.json()["role"] == "user"
    user_headers = bearer(login(client, normal))
    assert client.get("/api/v1/users/me", headers=user_headers).json()["role"] == "user"
    with pytest.raises(ValueError):
        seed_admin(db, RegisterRequest.model_validate(normal))
    db.commit()

    admin = credentials()
    request = RegisterRequest.model_validate(admin)
    assert seed_admin(db, request)
    stored = db.scalar(select(User).where(User.email == admin["email"]))
    original_hash = stored.password_hash
    assert not seed_admin(db, request)
    assert stored.password_hash == original_hash
    assert stored.role == "admin"
    db.commit()
    headers = bearer(login(client, admin))
    assert client.get("/api/v1/users/me", headers=headers).json()["role"] == "admin"
    assert client.get(EXERCISES).status_code == 401
    assert client.get(EXERCISES, headers=user_headers).status_code == 200
    assert (
        client.post(
            GROUPS, json={"name": "Unauthorized"}, headers=user_headers
        ).status_code
        == 403
    )
    assert (
        client.get(
            EXERCISES, params={"include_inactive": True}, headers=user_headers
        ).status_code
        == 403
    )


def test_catalog_management_and_filters(auth_client) -> None:
    client, db = auth_client
    admin = admin_headers(client, db)
    regular = bearer(login(client, register(client)))
    primary = create_group(client, admin, "Chest")
    secondary = create_group(client, admin, "Triceps")
    assert client.post(GROUPS, json={"name": "cHeST"}, headers=admin).status_code == 409
    data = exercise_data(primary["id"], secondary["id"])
    created = client.post(EXERCISES, json=data, headers=admin)
    assert created.status_code == 201
    exercise = created.json()
    assert exercise["primary_muscle_group"]["id"] == primary["id"]
    assert exercise["secondary_muscle_groups"][0]["id"] == secondary["id"]
    assert exercise["image_url"] == data["image_url"]
    url = f"{EXERCISES}/{exercise['id']}"

    for filters in (
        {"search": "bEnCh"},
        {"muscle_group_id": primary["id"]},
        {"muscle_group_id": secondary["id"]},
        {"equipment_type": "free_weight", "equipment": "BARBELL"},
    ):
        result = client.get(EXERCISES, params=filters, headers=regular).json()
        assert result["total"] == 1
        assert result["items"][0]["id"] == exercise["id"]
    assert (
        client.get(EXERCISES, params={"search": "%"}, headers=regular).json()["total"]
        == 0
    )
    assert (
        client.get(EXERCISES, params={"offset": 1, "limit": 1}, headers=regular).json()[
            "items"
        ]
        == []
    )
    assert client.get(url, headers=regular).status_code == 200
    assert client.post(EXERCISES, json=data, headers=regular).status_code == 403
    assert client.put(url, json=data, headers=regular).status_code == 403
    assert client.delete(url, headers=regular).status_code == 403
    group_url = f"{GROUPS}/{primary['id']}"
    assert (
        client.put(group_url, json={"name": "New chest"}, headers=regular).status_code
        == 403
    )
    assert client.delete(group_url, headers=regular).status_code == 403
    updated = client.put(url, json={**data, "name": "Updated bench"}, headers=admin)
    assert updated.status_code == 200
    assert updated.json()["name"] == "Updated bench"


def test_catalog_deactivation_preserves_references(auth_client) -> None:
    client, db = auth_client
    admin = admin_headers(client, db)
    regular = bearer(login(client, register(client)))
    primary = create_group(client, admin, "Chest")
    secondary = create_group(client, admin, "Triceps")
    data = exercise_data(primary["id"], secondary["id"])
    exercise = client.post(EXERCISES, json=data, headers=admin).json()
    group_url = f"{GROUPS}/{secondary['id']}"
    url = f"{EXERCISES}/{exercise['id']}"
    assert client.delete(group_url, headers=admin).status_code == 409
    assert client.delete(url, headers=admin).status_code == 204
    assert client.delete(url, headers=admin).status_code == 204
    assert client.get(url, headers=regular).status_code == 404
    assert client.get(EXERCISES, headers=regular).json()["total"] == 0
    assert client.get(url, headers=admin).json()["is_active"] is False
    result = client.get(
        EXERCISES, params={"include_inactive": True}, headers=admin
    ).json()
    assert result["total"] == 1
    preserved = get_exercise(db, UUID(exercise["id"]), include_inactive=True)
    assert preserved.name == data["name"]
    assert preserved.secondary_muscle_groups[0].id == UUID(secondary["id"])
    db.commit()
    assert client.delete(group_url, headers=admin).status_code == 204
    assert client.get(group_url, headers=regular).status_code == 404
    assert client.put(url, json=data, headers=admin).status_code == 422
    assert (
        client.put(
            group_url, json={"name": "Triceps", "is_active": True}, headers=admin
        ).status_code
        == 200
    )
    assert client.put(url, json=data, headers=admin).status_code == 200
    assert client.get(url, headers=regular).status_code == 200


def test_catalog_rejects_invalid_muscle_group_and_image(auth_client) -> None:
    client, db = auth_client
    admin = admin_headers(client, db)
    primary = create_group(client, admin, "Chest")
    secondary = create_group(client, admin, "Triceps")
    data = exercise_data(primary["id"], secondary["id"])
    invalid = (
        {"primary_muscle_group_id": str(uuid4())},
        {"secondary_muscle_group_ids": [primary["id"]]},
        {"secondary_muscle_group_ids": [secondary["id"], secondary["id"]]},
        {"image_url": "file:///private/image.png"},
        {"equipment_type": "unknown"},
    )
    for changes in invalid:
        response = client.post(EXERCISES, json={**data, **changes}, headers=admin)
        assert response.status_code == 422
    assert client.get(EXERCISES, headers=admin).json()["total"] == 0
