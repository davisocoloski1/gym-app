from uuid import UUID, uuid4

import pytest
from fastapi.testclient import TestClient
from sqlalchemy.orm import Session

from app.auth.schemas import RegisterRequest
from app.users.seed_admin import seed_admin
from app.workouts.models import PlannedExercise, WorkoutPlan
from tests.helpers import bearer, credentials, login, register

pytestmark = pytest.mark.integration
PLANS = "/api/v1/workout-plans"
EXERCISES = "/api/v1/exercises"


def catalog(client: TestClient, db: Session) -> tuple[dict[str, str], str, str, str]:
    admin = credentials()
    assert seed_admin(db, RegisterRequest.model_validate(admin))
    headers = bearer(login(client, admin))
    group = client.post(
        "/api/v1/muscle-groups", json={"name": "Chest"}, headers=headers
    )
    assert group.status_code == 201
    data = {
        "primary_muscle_group_id": group.json()["id"],
        "equipment_type": "free_weight",
        "equipment": "Barbell",
    }
    first = client.post(
        EXERCISES, json={**data, "name": "Bench press"}, headers=headers
    )
    second = client.post(
        EXERCISES, json={**data, "name": "Incline press"}, headers=headers
    )
    cardio = client.post(
        EXERCISES,
        json={
            **data,
            "name": "Treadmill",
            "category": "cardio",
            "equipment_type": "machine",
            "equipment": "Treadmill",
        },
        headers=headers,
    )
    assert first.status_code == second.status_code == cardio.status_code == 201
    return headers, first.json()["id"], second.json()["id"], cardio.json()["id"]


def cardio_plan(cardio_id: str) -> dict:
    return {"exercise_id": cardio_id, "duration_seconds": 1200, "distance_meters": 2000}


def test_activation_incomplete_and_archive(auth_client) -> None:
    client, db = auth_client
    _, exercise, _, _ = catalog(client, db)
    user = bearer(login(client, register(client)))
    assert client.get(f"{PLANS}/active", headers=user).json() is None
    draft = client.post(PLANS, json={"name": "Draft"}, headers=user)
    assert draft.status_code == 201
    first = draft.json()
    assert first["is_active"] is True
    assert first["is_complete"] is False
    assert first["next_workout_id"] is None
    second = client.post(
        PLANS,
        json={
            "name": "Second",
            "workouts": [{"name": "A", "exercises": [{"exercise_id": exercise}]}],
        },
        headers=user,
    ).json()
    assert second["is_active"] is False
    assert second["is_complete"] is False
    assert client.post(f"{PLANS}/{second['id']}/activate", headers=user).json()[
        "is_active"
    ]
    assert (
        client.get(f"{PLANS}/{first['id']}", headers=user).json()["is_active"] is False
    )
    workout_id = second["workouts"][0]["id"]
    execution = f"{PLANS}/{second['id']}/workouts/{workout_id}/execution"
    assert client.get(execution, headers=user).status_code == 409
    assert client.delete(f"{PLANS}/{second['id']}", headers=user).status_code == 204
    assert client.get(f"{PLANS}/active", headers=user).json() is None
    assert client.get(f"{PLANS}/{second['id']}", headers=user).status_code == 404
    archived = db.get(WorkoutPlan, UUID(second["id"]))
    assert archived.is_archived and not archived.is_active
    db.commit()
    assert client.post(f"{PLANS}/{first['id']}/activate", headers=user).json()[
        "is_active"
    ]


def test_template_copy_and_ownership(auth_client) -> None:
    client, db = auth_client
    admin, exercise, _, cardio = catalog(client, db)
    first = bearer(login(client, register(client)))
    second = bearer(login(client, register(client)))
    data = {
        "name": "Template",
        "is_template": True,
        "workouts": [
            {
                "name": "A",
                "exercises": [{"exercise_id": exercise, "sets": 3}],
                "cardio": cardio_plan(cardio),
            }
        ],
    }
    assert client.post(PLANS, json=data, headers=first).status_code == 403
    created = client.post(PLANS, json=data, headers=admin)
    assert created.status_code == 201
    template = created.json()
    url = f"{PLANS}/{template['id']}"
    assert client.get(url, headers=first).status_code == 200
    assert client.delete(url, headers=first).status_code == 403
    copy = client.post(f"{url}/copy", json={"name": "My copy"}, headers=first)
    assert copy.status_code == 201
    personal = copy.json()
    assert personal["is_template"] is False and personal["is_active"]
    assert personal["workouts"][0]["id"] != template["workouts"][0]["id"]
    assert (
        personal["workouts"][0]["exercises"][0]["id"]
        != template["workouts"][0]["exercises"][0]["id"]
    )
    personal_url = f"{PLANS}/{personal['id']}"
    assert client.get(personal_url, headers=second).status_code == 404
    assert client.get(personal_url, headers=admin).status_code == 404
    assert client.delete(personal_url, headers=second).status_code == 404
    assert (
        client.get(PLANS, params={"kind": "personal"}, headers=second).json()["total"]
        == 0
    )
    assert (
        client.get(PLANS, params={"kind": "template"}, headers=second).json()["total"]
        == 1
    )
    assert (
        client.put(
            url, json={"name": "Altered template", "workouts": []}, headers=admin
        ).status_code
        == 200
    )
    assert client.get(personal_url, headers=first).json()["is_complete"]


def test_order_and_edit_preserve_existing_exercises(auth_client) -> None:
    client, db = auth_client
    admin, first_exercise, second_exercise, cardio = catalog(client, db)
    user = bearer(login(client, register(client)))
    data = {
        "name": "My training",
        "workouts": [
            {
                "name": "A",
                "exercises": [{"exercise_id": first_exercise, "sets": 3}],
                "cardio": cardio_plan(cardio),
            },
            {"name": "B", "exercises": [{"exercise_id": second_exercise, "sets": 4}]},
            {"name": "C", "exercises": [{"exercise_id": second_exercise, "sets": 2}]},
        ],
    }
    created = client.post(PLANS, json=data, headers=user)
    assert created.status_code == 201
    plan = created.json()
    a, b, c = plan["workouts"]
    assert plan["next_workout_id"] == a["id"]
    assert a["rest_between_sets_seconds"] == 60
    assert a["rest_between_exercises_seconds"] == 120
    assert a["exercises"][0]["min_reps"] == 8 and a["exercises"][0]["max_reps"] == 12
    assert (
        client.get(
            f"{PLANS}/{plan['id']}/workouts/{b['id']}/execution", headers=user
        ).status_code
        == 200
    )
    stored = db.get(WorkoutPlan, UUID(plan["id"]))
    assert stored.next_workout_after(UUID(a["id"])) == UUID(b["id"])
    assert stored.next_workout_after(UUID(c["id"])) == UUID(a["id"])
    db.commit()
    assert (
        client.delete(f"{EXERCISES}/{first_exercise}", headers=admin).status_code == 204
    )
    edited = {
        "name": "My training",
        "workouts": [
            {
                "id": b["id"],
                "name": "B",
                "exercises": [
                    {
                        "id": b["exercises"][0]["id"],
                        "exercise_id": second_exercise,
                        "sets": 4,
                    }
                ],
            },
            {
                "id": a["id"],
                "name": "A",
                "rest_between_sets_seconds": 90,
                "cardio": cardio_plan(cardio),
                "exercises": [
                    {
                        "id": a["exercises"][0]["id"],
                        "exercise_id": first_exercise,
                        "sets": 3,
                        "min_reps": 6,
                        "max_reps": 10,
                    }
                ],
            },
        ],
    }
    url = f"{PLANS}/{plan['id']}"
    result = client.put(url, json=edited, headers=user)
    assert result.status_code == 200
    assert [w["id"] for w in result.json()["workouts"]] == [b["id"], a["id"]]
    assert (
        result.json()["workouts"][1]["exercises"][0]["exercise"]["is_active"] is False
    )
    assert (
        client.get(f"{url}/workouts/{a['id']}/execution", headers=user).status_code
        == 200
    )
    assert (
        client.get(f"{url}/workouts/{c['id']}/execution", headers=user).status_code
        == 404
    )
    assert (
        client.post(
            PLANS,
            json={
                "name": "New",
                "workouts": [
                    {
                        "name": "A",
                        "exercises": [{"exercise_id": first_exercise, "sets": 3}],
                    }
                ],
            },
            headers=user,
        ).status_code
        == 422
    )
    assert db.get(PlannedExercise, UUID(c["exercises"][0]["id"])) is not None


def test_planning_validation(auth_client) -> None:
    client, db = auth_client
    _, exercise, _, _ = catalog(client, db)
    user = bearer(login(client, register(client)))
    workout = {"name": "A", "exercises": [{"exercise_id": exercise, "sets": 3}]}
    for changes in (
        {"rest_between_sets_seconds": 181},
        {"rest_between_exercises_seconds": 301},
        {"exercises": [{"exercise_id": exercise, "sets": 0}]},
        {"exercises": [{"exercise_id": exercise, "min_reps": 12, "max_reps": 8}]},
        {"exercises": [{"exercise_id": str(uuid4()), "sets": 3}]},
        {"id": str(uuid4())},
    ):
        result = client.post(
            PLANS,
            json={"name": "Invalid", "workouts": [{**workout, **changes}]},
            headers=user,
        )
        assert result.status_code == 422
    assert (
        client.get(PLANS, params={"kind": "personal"}, headers=user).json()["total"]
        == 0
    )


def test_invalid_nested_update_rolls_back(auth_client) -> None:
    client, db = auth_client
    _, exercise, _, _ = catalog(client, db)
    user = bearer(login(client, register(client)))
    data = {
        "name": "Original",
        "workouts": [
            {"name": "A", "exercises": [{"exercise_id": exercise, "sets": 3}]}
        ],
    }
    first = client.post(PLANS, json=data, headers=user).json()
    other = client.post(PLANS, json=data, headers=user).json()
    foreign_id = other["workouts"][0]["id"]
    response = client.put(
        f"{PLANS}/{first['id']}",
        json={
            "name": "Changed",
            "workouts": [
                {
                    "id": first["workouts"][0]["id"],
                    "name": "Changed A",
                    "exercises": [],
                },
                {"id": foreign_id, "name": "Foreign"},
            ],
        },
        headers=user,
    )
    assert response.status_code == 422
    saved = client.get(f"{PLANS}/{first['id']}", headers=user).json()
    assert saved["name"] == "Original"
    assert saved["workouts"][0]["name"] == "A"
    assert saved["workouts"][0]["exercises"][0]["sets"] == 3
