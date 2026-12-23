from copy import deepcopy
from datetime import UTC, date, datetime, timedelta
from uuid import uuid4

import pytest
from fastapi.testclient import TestClient
from sqlalchemy.orm import Session

from app.sessions import planning
from app.sessions import service as session_service
from app.sessions.service import training_day
from tests.helpers import bearer, login, register
from tests.test_workout_integration import EXERCISES, PLANS, cardio_plan, catalog

pytestmark = pytest.mark.integration
SESSIONS = "/api/v1/sessions"


def setup_plan(
    client: TestClient, db: Session, monkeypatch: pytest.MonkeyPatch
) -> tuple[dict, dict]:
    _, strength, second, cardio = catalog(client, db)
    user = bearer(login(client, register(client)))
    response = client.post(
        PLANS,
        json={
            "name": "Training",
            "workouts": [
                {
                    "name": "A",
                    "exercises": [
                        {"exercise_id": strength, "sets": 2},
                        {"exercise_id": second, "sets": 2},
                        {"exercise_id": second, "sets": 2},
                        {"exercise_id": strength, "sets": 2},
                    ],
                    "cardio": cardio_plan(cardio),
                    "warmup": {"exercise_id": cardio, "duration_seconds": 300},
                },
                {"name": "B", "exercises": [{"exercise_id": strength, "sets": 1}]},
                {"name": "C", "exercises": [{"exercise_id": second, "sets": 1}]},
            ],
        },
        headers=user,
    )
    assert response.status_code == 201
    assert response.json()["is_complete"]
    # Simulate a plan cached on the device before its offline sessions.
    with monkeypatch.context() as cached_plan:
        cached_plan.setattr(
            planning, "utc_now", lambda: datetime.now(UTC) - timedelta(days=7)
        )
        plan = client.get(f"{PLANS}/active", headers=user).json()
    assert plan["signed_plan"]
    return user, plan


def session_payload(plan: dict, index: int, days_ago: int = 1) -> dict:
    workout = plan["workouts"][index]
    started = datetime.now(UTC) - timedelta(days=days_ago, hours=1)
    finished = started + timedelta(minutes=45)
    captured = finished.isoformat()
    sets = []
    proofs = [{"id": str(uuid4()), "kind": "gym", "captured_at": captured}]
    for planned in workout["exercises"]:
        sets.append(
            {
                "planned_exercise_id": planned["id"],
                "sets": [{"repetitions": 10, "weight_kg": "25.125"}] * planned["sets"],
            }
        )
        proofs.append(
            {
                "id": str(uuid4()),
                "kind": "exercise",
                "planned_exercise_id": planned["id"],
                "captured_at": captured,
            }
        )
    cardio = None
    if workout["cardio"]:
        cardio = {"duration_seconds": 1200, "distance_meters": 2000}
        proofs.append({"id": str(uuid4()), "kind": "cardio", "captured_at": captured})
    return {
        "id": str(uuid4()),
        "workout_id": workout["id"],
        "signed_plan": plan["signed_plan"],
        "timezone": "America/Sao_Paulo",
        "started_at": started.isoformat(),
        "finished_at": captured,
        "exercises": sets,
        "cardio": cardio,
        "warmup": {"duration_seconds": 300, "distance_meters": 400}
        if workout["warmup"]
        else None,
        "proofs": proofs,
    }


def test_daily_cutoff() -> None:
    before = datetime(2026, 12, 21, 5, 59, tzinfo=UTC)
    after = datetime(2026, 12, 21, 6, 0, tzinfo=UTC)
    assert training_day(before, "America/Sao_Paulo") == date(2026, 12, 20)
    assert training_day(after, "America/Sao_Paulo") == date(2026, 12, 21)


def test_cardio_required_and_warmup_limit(auth_client) -> None:
    client, db = auth_client
    admin, strength, _, cardio = catalog(client, db)
    user = bearer(login(client, register(client)))
    assert (
        client.get(EXERCISES, params={"category": "cardio"}, headers=user).json()[
            "total"
        ]
        == 1
    )
    machine = client.get(f"{EXERCISES}/{cardio}", headers=admin).json()
    nonmachine = client.post(
        EXERCISES,
        json={
            "name": "Non-machine cardio",
            "category": "cardio",
            "primary_muscle_group_id": machine["primary_muscle_group"]["id"],
            "equipment_type": "bodyweight",
        },
        headers=admin,
    )
    assert nonmachine.status_code == 201
    workouts = [{"name": "A", "exercises": [{"exercise_id": strength, "sets": 3}]}]
    plan = client.post(
        PLANS, json={"name": "No cardio", "workouts": workouts}, headers=user
    ).json()
    assert plan["is_active"] and not plan["is_complete"] and not plan["has_cardio"]
    url = f"{PLANS}/{plan['id']}/workouts/{plan['workouts'][0]['id']}/execution"
    assert client.get(url, headers=user).status_code == 409
    invalid = (
        {"cardio": cardio_plan(strength)},
        {"warmup": {"exercise_id": cardio, "duration_seconds": 601}},
        {"warmup": {"exercise_id": nonmachine.json()["id"], "duration_seconds": 300}},
        {"exercises": [{"exercise_id": cardio, "sets": 3}]},
    )
    for changes in invalid:
        response = client.post(
            PLANS,
            json={"name": "Invalid", "workouts": [{**workouts[0], **changes}]},
            headers=user,
        )
        assert response.status_code == 422


def test_sync_partial_strength_and_cardio_idempotent(auth_client, monkeypatch) -> None:
    client, db = auth_client
    user, plan = setup_plan(client, db, monkeypatch)
    data = session_payload(plan, 0)
    skipped = data["exercises"].pop()
    data["proofs"] = [
        p
        for p in data["proofs"]
        if p.get("planned_exercise_id") != skipped["planned_exercise_id"]
    ]
    data["exercises"][0]["sets"].append({"repetitions": 11, "weight_kg": "27.5"})
    data["exercises"][0]["sets"][0] = {
        "repetitions": 10,
        "weight_kg": "25.125",
        "weight_per_side": True,
    }
    data["cardio"] = {"duration_seconds": 780, "distance_meters": 2000}
    response = client.post(f"{SESSIONS}/sync", json=data, headers=user)
    assert response.status_code == 201, response.text
    session = response.json()
    assert session["strength_completion_percent"] == 75
    assert session["cardio_completion_percent"] == 100
    assert session["validation_status"] == "pending" and not session["sync_complete"]
    assert len(session["exercises"][0]["sets"]) == 3
    assert session["exercises"][0]["sets"][0]["weight_per_side"] is True
    assert session["exercises"][0]["sets"][1]["weight_per_side"] is None
    assert session["next_workout_id"] == plan["workouts"][1]["id"]
    retry = client.post(f"{SESSIONS}/sync", json=data, headers=user)
    assert retry.status_code == 200 and retry.json()["id"] == data["id"]
    changed_mode = deepcopy(data)
    changed_mode["exercises"][0]["sets"][0]["weight_per_side"] = False
    assert (
        client.post(f"{SESSIONS}/sync", json=changed_mode, headers=user).status_code
        == 409
    )
    changed = deepcopy(data)
    changed["exercises"][0]["sets"][0]["weight_kg"] = "100"
    assert (
        client.post(f"{SESSIONS}/sync", json=changed, headers=user).status_code == 409
    )
    duplicate = {**data, "id": str(uuid4())}
    assert (
        client.post(f"{SESSIONS}/sync", json=duplicate, headers=user).status_code == 409
    )
    other = bearer(login(client, register(client)))
    assert client.get(f"{SESSIONS}/{data['id']}", headers=other).status_code == 404


def test_reject_incomplete_cardio_and_proofs(auth_client, monkeypatch) -> None:
    client, db = auth_client
    user, plan = setup_plan(client, db, monkeypatch)
    data = session_payload(plan, 0)
    invalid = [
        {**data, "cardio": None},
        {**data, "cardio": {"duration_seconds": 1200, "distance_meters": 1299}},
        {**data, "cardio": {"duration_seconds": 779, "distance_meters": 2000}},
        {**data, "cardio": {"duration_seconds": 1199, "distance_meters": 1999}},
        {**data, "warmup": {"duration_seconds": 601}},
        {**data, "exercises": data["exercises"][:2]},
        {**data, "proofs": data["proofs"][:-1]},
        {**data, "timezone": "Invalid/Timezone"},
    ]
    for payload in invalid:
        assert (
            client.post(f"{SESSIONS}/sync", json=payload, headers=user).status_code
            == 422
        )
    parts = data["signed_plan"].split(".")
    parts[1] = ("A" if parts[1][0] != "A" else "B") + parts[1][1:]
    tampered = {**data, "signed_plan": ".".join(parts)}
    assert (
        client.post(f"{SESSIONS}/sync", json=tampered, headers=user).status_code == 422
    )
    other = bearer(login(client, register(client)))
    assert client.post(f"{SESSIONS}/sync", json=data, headers=other).status_code == 422
    fresh_plan = client.get(f"{PLANS}/active", headers=user).json()
    assert (
        client.post(
            f"{SESSIONS}/sync",
            json={**data, "signed_plan": fresh_plan["signed_plan"]},
            headers=user,
        ).status_code
        == 422
    )


def test_offline_snapshot_and_late_upload_sequence(auth_client, monkeypatch) -> None:
    client, db = auth_client
    user, plan = setup_plan(client, db, monkeypatch)
    earlier = session_payload(plan, 0, days_ago=3)
    later = session_payload(plan, 1, days_ago=2)
    response = client.post(f"{SESSIONS}/sync", json=later, headers=user)
    assert response.status_code == 201
    assert response.json()["next_workout_id"] == plan["workouts"][2]["id"]
    response = client.post(f"{SESSIONS}/sync", json=earlier, headers=user)
    assert response.status_code == 201
    assert response.json()["next_workout_id"] == plan["workouts"][2]["id"]
    assert (
        client.get(f"{PLANS}/active", headers=user).json()["next_workout_id"]
        == plan["workouts"][2]["id"]
    )
    pending = session_payload(plan, 2, days_ago=1)
    assert (
        client.put(
            f"{PLANS}/{plan['id']}",
            json={"name": "Changed", "workouts": []},
            headers=user,
        ).status_code
        == 200
    )
    response = client.post(f"{SESSIONS}/sync", json=pending, headers=user)
    assert response.status_code == 201
    saved = response.json()
    assert saved["plan_snapshot"]["name"] == "Training"
    assert len(saved["plan_snapshot"]["workouts"]) == 3
    assert saved["next_workout_id"] is None


def test_today_status_distinguishes_completed_day(auth_client, monkeypatch) -> None:
    client, db = auth_client
    user, plan = setup_plan(client, db, monkeypatch)
    now = datetime.now(UTC).replace(hour=12, minute=0, second=0, microsecond=0)
    monkeypatch.setattr(session_service, "utc_now", lambda: now)
    today_url = f"{SESSIONS}/today"
    assert client.get(today_url, params={"timezone": "UTC"}, headers=user).json()[
        "can_start"
    ]
    data = session_payload(plan, 1)
    data["timezone"] = "UTC"
    data["started_at"] = (now - timedelta(hours=1)).isoformat()
    data["finished_at"] = (now - timedelta(minutes=15)).isoformat()
    for proof in data["proofs"]:
        proof["captured_at"] = data["finished_at"]
    response = client.post(f"{SESSIONS}/sync", json=data, headers=user)
    assert response.status_code == 201
    status = client.get(today_url, params={"timezone": "UTC"}, headers=user).json()
    assert status["can_start"] is False
    assert status["session_id"] == data["id"]


def test_offline_session_after_reauthentication(auth_client, monkeypatch) -> None:
    client, db = auth_client
    _, strength, _, cardio = catalog(client, db)
    credentials = register(client)
    user = bearer(login(client, credentials))
    response = client.post(
        PLANS,
        headers=user,
        json={
            "name": "Cached plan",
            "workouts": [
                {
                    "name": "A",
                    "exercises": [{"exercise_id": strength, "sets": 1}],
                    "cardio": cardio_plan(cardio),
                }
            ],
        },
    )
    assert response.status_code == 201
    with monkeypatch.context() as cached_plan:
        cached_plan.setattr(
            planning, "utc_now", lambda: datetime.now(UTC) - timedelta(days=7)
        )
        plan = client.get(f"{PLANS}/active", headers=user).json()
    data = session_payload(plan, 0)
    assert client.post("/api/v1/auth/logout", headers=user).status_code == 204
    assert client.post(f"{SESSIONS}/sync", json=data, headers=user).status_code == 401
    renewed = bearer(login(client, credentials))
    response = client.post(f"{SESSIONS}/sync", json=data, headers=renewed)
    assert response.status_code == 201
    assert response.json()["id"] == data["id"]
    assert (
        client.post(f"{SESSIONS}/sync", json=data, headers=renewed).status_code == 200
    )
