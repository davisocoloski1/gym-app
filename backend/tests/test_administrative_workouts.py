from copy import deepcopy
from uuid import UUID

import pytest

from app.users.models import User
from app.validation import provider
from app.validation.schemas import PhotoAssessment
from tests.helpers import bearer, login, register
from tests.test_photo_validation_integration import metadata, upload
from tests.test_session_integration import SESSIONS, session_payload, setup_plan

pytestmark = pytest.mark.integration


def promote(client, db, headers):
    user_id = UUID(client.get("/api/v1/users/me", headers=headers).json()["id"])
    db.get(User, user_id).role = "admin"
    db.commit()
    return user_id


def decision(session, kind, action, exercise_id=None):
    return {
        "kind": kind,
        "planned_exercise_id": exercise_id,
        "decision": action,
        "decided_at": session["finished_at"],
        "reason": "Teste",
    }


def test_admin_incomplete_and_all_waived(auth_client, monkeypatch):
    client, db = auth_client
    user, plan = setup_plan(client, db, monkeypatch)
    data = session_payload(plan, 0)
    data["exercises"] = data["exercises"][:1]
    data["cardio"] = {"duration_seconds": 100, "distance_meters": 0}
    data["proofs"] = []
    data["administrative_actions"] = [
        decision(data, "strength_goal", "incomplete"),
        decision(data, "cardio_goal", "incomplete"),
        decision(
            data, "exercise", "waived", data["exercises"][0]["planned_exercise_id"]
        ),
        decision(data, "cardio", "waived"),
        decision(data, "gym", "waived"),
    ]
    assert client.post(f"{SESSIONS}/sync", json=data, headers=user).status_code == 403
    owner = promote(client, db, user)
    wrong = deepcopy(data)
    wrong["administrative_actions"].pop(0)
    assert client.post(f"{SESSIONS}/sync", json=wrong, headers=user).status_code == 422
    response = client.post(f"{SESSIONS}/sync", json=data, headers=user)
    assert response.status_code == 201, response.text
    result = response.json()
    assert result["validation_status"] == "administrative" and result["sync_complete"]
    assert (
        result["strength_completion_percent"] == 25
        and result["cardio_completion_percent"] == 0
    )
    assert all(
        action["actor_id"] == str(owner) for action in result["administrative_actions"]
    )
    assert client.post(f"{SESSIONS}/sync", json=data, headers=user).status_code == 200
    assert (
        client.get(SESSIONS, headers=user).json()["items"][0]["administrative_actions"]
        == result["administrative_actions"]
    )
    other = bearer(login(client, register(client)))
    assert client.get(f"{SESSIONS}/{data['id']}", headers=other).status_code == 404


@pytest.mark.parametrize(
    "action,expected",
    [("manual_approval", "administrative"), ("accept_result", "rejected")],
)
def test_review_preserves_original_and_skips_pending(
    auth_client, monkeypatch, action, expected
):
    client, db = auth_client
    user, plan = setup_plan(client, db, monkeypatch)
    promote(client, db, user)
    data = session_payload(plan, 1)
    gym, exercise = data["proofs"]
    data["administrative_actions"] = [
        decision(data, "exercise", action, exercise["planned_exercise_id"]),
        decision(data, "gym", "waived"),
    ]
    assert client.post(f"{SESSIONS}/sync", json=data, headers=user).status_code == 422
    monkeypatch.setattr(provider, "is_configured", lambda: True)
    monkeypatch.setattr(
        provider,
        "analyze_photo",
        lambda *args: PhotoAssessment(status="rejected", reason="Original IA"),
    )
    assert upload(client, user, metadata(data, exercise)).status_code == 200
    response = client.post(f"{SESSIONS}/sync", json=data, headers=user)
    assert response.status_code == 201, response.text
    result = response.json()
    assert result["sync_complete"] and result["validation_status"] == expected
    proof = next(item for item in result["proofs"] if item["id"] == exercise["id"])
    assert proof["status"] == "rejected" and proof["reason"] == "Original IA"
    assert upload(client, user, metadata(data, gym)).status_code == 409
