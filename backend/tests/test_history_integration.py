from datetime import UTC, datetime, timedelta
from decimal import Decimal
from uuid import uuid4

import pytest

from tests.helpers import bearer, login, register
from tests.test_session_integration import SESSIONS, session_payload, setup_plan
from tests.test_workout_integration import PLANS

pytestmark = pytest.mark.integration
MEASUREMENTS = "/api/v1/users/me/body-measurements"


def test_session_and_exercise_history(auth_client, monkeypatch) -> None:
    client, db = auth_client
    user, plan = setup_plan(client, db, monkeypatch)
    strength = plan["workouts"][0]["exercises"][0]["exercise"]["id"]
    first = session_payload(plan, 0, days_ago=3)
    first["exercises"][0]["sets"][0]["weight_kg"] = "32.5"
    first["exercises"][0]["sets"][0]["weight_per_side"] = True
    first["exercises"][0]["sets"][1] = {
        "repetitions": 10,
        "weight_kg": "30",
        "weight_per_side": False,
    }
    latest = session_payload(plan, 1, days_ago=1)
    assert client.post(f"{SESSIONS}/sync", json=latest, headers=user).status_code == 201
    assert client.post(f"{SESSIONS}/sync", json=first, headers=user).status_code == 201
    assert (
        client.put(
            f"{PLANS}/{plan['id']}",
            json={"name": "Changed", "workouts": []},
            headers=user,
        ).status_code
        == 200
    )

    history = client.get(SESSIONS, headers=user).json()
    assert history["total"] == 2
    assert [item["id"] for item in history["items"]] == [latest["id"], first["id"]]
    assert history["items"][1]["plan_name"] == "Training"
    assert history["items"][1]["workout_name"] == "A"
    assert history["items"][1]["cardio_distance_meters"] == 2000
    assert history["items"][1]["validation_status"] == "pending"
    assert not history["items"][1]["sync_complete"]
    assert "plan_snapshot" not in history["items"][1]
    assert (
        client.get(f"{SESSIONS}/{first['id']}", headers=user).json()["plan_snapshot"][
            "name"
        ]
        == "Training"
    )
    page = client.get(SESSIONS, params={"limit": 1, "offset": 1}, headers=user).json()
    assert page["total"] == 2 and page["items"][0]["id"] == first["id"]

    url = f"{SESSIONS}/exercise-history/{strength}"
    progress = client.get(url, headers=user).json()
    assert progress["total"] == 2
    assert progress["items"][0]["session_id"] == latest["id"]
    old = progress["items"][1]
    assert old["session_id"] == first["id"]
    assert old["set_count"] == 4 and old["total_repetitions"] == 40
    assert Decimal(old["max_weight_kg"]) == Decimal("32.5")
    assert Decimal(old["max_per_side_weight_kg"]) == Decimal("32.5")
    assert Decimal(old["max_total_weight_kg"]) == Decimal("30")
    assert Decimal(old["max_unknown_weight_kg"]) == Decimal("25.125")
    date = old["training_date"]
    filtered = client.get(
        url, params={"date_from": date, "date_to": date}, headers=user
    ).json()
    assert filtered["total"] == 1 and filtered["items"][0]["session_id"] == first["id"]
    assert (
        client.get(
            SESSIONS,
            params={"date_from": "2026-12-21", "date_to": "2026-12-20"},
            headers=user,
        ).status_code
        == 422
    )
    other = bearer(login(client, register(client)))
    assert client.get(SESSIONS, headers=other).json()["total"] == 0
    assert client.get(url, headers=other).json()["total"] == 0
    assert client.get(SESSIONS).status_code == 401


def test_body_measurements_and_idempotency(auth_client) -> None:
    client, _ = auth_client
    user = bearer(login(client, register(client)))
    now = datetime.now(UTC)
    earlier = {
        "id": str(uuid4()),
        "measured_at": (now - timedelta(days=2)).isoformat(),
        "height_cm": "180.5",
    }
    latest = {"id": str(uuid4()), "measured_at": now.isoformat(), "weight_kg": "78.25"}
    assert client.get(f"{MEASUREMENTS}/latest", headers=user).json() == {
        "weight": None,
        "height": None,
    }
    assert client.post(MEASUREMENTS, json=latest, headers=user).status_code == 201
    assert client.post(MEASUREMENTS, json=earlier, headers=user).status_code == 201
    assert client.post(MEASUREMENTS, json=latest, headers=user).status_code == 200
    assert (
        client.post(
            MEASUREMENTS, json={**latest, "weight_kg": "79"}, headers=user
        ).status_code
        == 409
    )
    data = client.get(MEASUREMENTS, headers=user).json()
    assert data["total"] == 2
    assert [item["id"] for item in data["items"]] == [latest["id"], earlier["id"]]
    assert (
        client.get(MEASUREMENTS, params={"limit": 1, "offset": 1}, headers=user).json()[
            "items"
        ][0]["id"]
        == earlier["id"]
    )
    current = client.get(f"{MEASUREMENTS}/latest", headers=user).json()
    assert Decimal(current["weight"]["weight_kg"]) == Decimal("78.25")
    assert Decimal(current["height"]["height_cm"]) == Decimal("180.5")
    for invalid in (
        {"weight_kg": "0"},
        {"weight_kg": "-5"},
        {"weight_kg": "1.123"},
        {"weight_kg": None},
        {"height_cm": "0"},
        {"measured_at": (now + timedelta(days=1)).isoformat()},
    ):
        assert (
            client.post(
                MEASUREMENTS,
                json={**latest, **invalid, "id": str(uuid4())},
                headers=user,
            ).status_code
            == 422
        )
    other = bearer(login(client, register(client)))
    assert client.get(MEASUREMENTS, headers=other).json()["total"] == 0
    assert client.get(f"{MEASUREMENTS}/latest", headers=other).json() == {
        "weight": None,
        "height": None,
    }
    assert client.post(MEASUREMENTS, json=latest, headers=other).status_code == 409
