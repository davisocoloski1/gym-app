from io import BytesIO
from json import dumps
from uuid import uuid4

import pytest
from PIL import Image
from sqlalchemy import func, select

from app.core.config import OpenAISettings, get_openai_settings
from app.sessions import planning
from app.validation import provider, service
from app.validation.models import PhotoAnalysis, PhotoAnalysisCall
from app.validation.schemas import PhotoAssessment
from tests.helpers import bearer, login, register
from tests.test_session_integration import SESSIONS, session_payload, setup_plan
from tests.test_workout_integration import PLANS, cardio_plan

pytestmark = pytest.mark.integration
PHOTOS = "/api/v1/validation/photos"


def jpeg(color: str = "gray", side: int = 32) -> bytes:
    stream = BytesIO()
    Image.new("RGB", (side, side), color).save(stream, format="JPEG")
    return stream.getvalue()


def metadata(session: dict, proof: dict) -> dict:
    return {
        **proof,
        "session_id": session["id"],
        "signed_plan": session["signed_plan"],
        "workout_id": session["workout_id"],
        "started_at": session["started_at"],
        "timezone": session["timezone"],
    }


def upload(client, user: dict, data: dict, image: bytes | None = None):
    return client.post(
        PHOTOS,
        headers=user,
        data={"metadata": dumps(data)},
        files={
            "photo": ("photo.jpg", jpeg() if image is None else image, "image/jpeg")
        },
    )


def test_online_analysis_before_session_sync(auth_client, monkeypatch) -> None:
    client, db = auth_client
    user, plan = setup_plan(client, db, monkeypatch)
    data = session_payload(plan, 0)
    calls = []

    def analyze(image, criterion, model):
        calls.append((criterion, model))
        assert model == "gpt-6-luna"
        return PhotoAssessment(status="approved", reason="Imagem compatível.")

    monkeypatch.setattr(provider, "is_configured", lambda: True)
    monkeypatch.setattr(provider, "analyze_photo", analyze)
    for proof in data["proofs"]:
        response = upload(client, user, metadata(data, proof))
        assert response.status_code == 200
        assert response.json()["status"] == "approved"
    first = metadata(data, data["proofs"][0])
    assert upload(client, user, first).status_code == 200
    assert len(calls) == len(data["proofs"])
    assert upload(client, user, first, jpeg("blue")).status_code == 409
    response = client.post(f"{SESSIONS}/sync", json=data, headers=user)
    assert response.status_code == 201
    assert response.json()["validation_status"] == "approved"
    assert response.json()["sync_complete"]
    assert all(
        proof["reason"] == "Imagem compatível." for proof in response.json()["proofs"]
    )


def test_offline_session_aggregation_and_ownership(auth_client, monkeypatch) -> None:
    client, db = auth_client
    user, plan = setup_plan(client, db, monkeypatch)
    data = session_payload(plan, 1)
    response = client.post(f"{SESSIONS}/sync", json=data, headers=user)
    assert response.status_code == 201
    assert response.json()["validation_status"] == "pending"
    outcomes = iter(["inconclusive", "rejected"])
    monkeypatch.setattr(provider, "is_configured", lambda: True)
    monkeypatch.setattr(
        provider,
        "analyze_photo",
        lambda *args: PhotoAssessment(
            status=next(outcomes), reason="Evidência avaliada."
        ),
    )
    first = metadata(data, data["proofs"][0])
    assert upload(client, user, first).json()["status"] == "inconclusive"
    status = client.get(f"{SESSIONS}/{data['id']}", headers=user).json()
    assert status["validation_status"] == "pending" and not status["sync_complete"]
    second = metadata(data, data["proofs"][1])
    assert upload(client, user, second).json()["status"] == "rejected"
    status = client.get(f"{SESSIONS}/{data['id']}", headers=user).json()
    assert status["validation_status"] == "rejected" and status["sync_complete"]
    retake = {**second, "id": str(uuid4())}
    assert upload(client, user, retake).status_code == 409
    other = bearer(login(client, register(client)))
    assert client.get(f"{PHOTOS}/{first['id']}", headers=other).status_code == 404


def test_retries_and_photo_call_limits(auth_client, monkeypatch) -> None:
    client, db = auth_client
    user, plan = setup_plan(client, db, monkeypatch)
    data = session_payload(plan, 0)
    first = metadata(data, data["proofs"][0])
    calls = 0

    def analyze(image, criterion, model):
        nonlocal calls
        calls += 1
        if calls == 1:
            raise provider.ProviderUnavailable()
        return PhotoAssessment(status="rejected", reason="Ambiente incompatível.")

    assert service.MAX_CAPTURES == 5 and service.MAX_DAILY_CALLS == 50
    monkeypatch.setattr(service, "MAX_DAILY_CALLS", 6)
    monkeypatch.setattr(provider, "is_configured", lambda: True)
    monkeypatch.setattr(provider, "analyze_photo", analyze)
    assert upload(client, user, first).status_code == 202
    assert upload(client, user, first).json()["status"] == "rejected"
    for _ in range(4):
        assert upload(client, user, {**first, "id": str(uuid4())}).status_code == 200
    assert upload(client, user, {**first, "id": str(uuid4())}).status_code == 429
    limited = upload(client, user, metadata(data, data["proofs"][1]))
    assert limited.status_code == 429 and "Retry-After" in limited.headers
    assert upload(client, user, first).status_code == 200
    assert calls == 6
    assert db.scalar(select(func.count()).select_from(PhotoAnalysisCall)) == 6


def test_missing_key_pending_and_image_requirements(auth_client, monkeypatch) -> None:
    client, db = auth_client
    user, plan = setup_plan(client, db, monkeypatch)
    data = session_payload(plan, 0)
    first = metadata(data, data["proofs"][0])
    monkeypatch.setattr(provider, "is_configured", lambda: False)
    assert upload(client, user, first, b"invalid").status_code == 422
    assert upload(client, user, first, jpeg(side=1281)).status_code == 422
    assert upload(client, user, first, b"x" * (2 * 1024 * 1024 + 1)).status_code == 413
    result = upload(client, user, first)
    assert result.status_code == 202
    assert result.json()["status"] == "pending"
    assert db.scalar(select(func.count()).select_from(PhotoAnalysisCall)) == 0
    assert db.scalar(select(func.count()).select_from(PhotoAnalysis)) == 1
    db.commit()
    monkeypatch.setattr(provider, "is_configured", lambda: True)
    monkeypatch.setattr(
        provider,
        "analyze_photo",
        lambda *args: PhotoAssessment(status="approved", reason="Compatível."),
    )
    assert upload(client, user, first).json()["status"] == "approved"


def test_global_quota_between_accounts(auth_client, monkeypatch) -> None:
    from datetime import UTC, datetime, timedelta

    client, db = auth_client
    first_user, plan = setup_plan(client, db, monkeypatch)
    second_user = bearer(login(client, register(client)))
    exercise = plan["workouts"][0]["exercises"][0]["exercise"]["id"]
    cardio = plan["workouts"][0]["cardio"]["exercise"]["id"]
    assert (
        client.post(
            PLANS,
            headers=second_user,
            json={
                "name": "Second account",
                "workouts": [
                    {
                        "name": "A",
                        "exercises": [{"exercise_id": exercise, "sets": 1}],
                        "cardio": cardio_plan(cardio),
                    }
                ],
            },
        ).status_code
        == 201
    )
    with monkeypatch.context() as cached_plan:
        cached_plan.setattr(
            planning, "utc_now", lambda: datetime.now(UTC) - timedelta(days=7)
        )
        second_plan = client.get(f"{PLANS}/active", headers=second_user).json()
    assert OpenAISettings.model_fields["openai_global_daily_limit"].default == 200
    monkeypatch.setattr(get_openai_settings(), "openai_global_daily_limit", 1)
    monkeypatch.setattr(provider, "is_configured", lambda: True)
    calls = []

    def analyze(*args):
        calls.append(args)
        return PhotoAssessment(status="approved", reason="Compatível.")

    monkeypatch.setattr(provider, "analyze_photo", analyze)
    first = session_payload(plan, 0)
    second = session_payload(second_plan, 0)
    first_photo = metadata(first, first["proofs"][0])
    second_photo = metadata(second, second["proofs"][0])
    assert upload(client, first_user, first_photo).status_code == 200
    limited = upload(client, second_user, second_photo)
    assert limited.status_code == 429 and "Retry-After" in limited.headers
    assert (
        client.get(f"{PHOTOS}/{second_photo['id']}", headers=second_user).json()[
            "status"
        ]
        == "pending"
    )
    assert upload(client, first_user, first_photo).status_code == 200
    assert len(calls) == 1
    # Move past the rolling window without altering stored ledger rows.
    monkeypatch.setattr(
        service, "utc_now", lambda: datetime.now(UTC) + timedelta(hours=24, seconds=1)
    )
    assert upload(client, second_user, second_photo).status_code == 200
    assert len(calls) == 2
