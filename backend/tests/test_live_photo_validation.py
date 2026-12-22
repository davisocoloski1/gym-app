"""Opt-in, metered test against the actual OpenAI API and the test database."""

from datetime import UTC, datetime, timedelta
from io import BytesIO
from os import getenv
from pathlib import Path
from time import perf_counter
from uuid import uuid4

import pytest
from PIL import Image
from sqlalchemy import func, select

from app.core.config import get_openai_settings
from app.sessions import planning
from app.validation import provider
from app.validation.models import PhotoAnalysisCall
from tests.helpers import bearer, login, register
from tests.test_photo_validation_integration import metadata, upload
from tests.test_session_integration import SESSIONS, session_payload
from tests.test_workout_integration import EXERCISES, PLANS, cardio_plan, catalog

PHOTO_DIR = getenv("GYM_LIVE_PHOTO_DIR")
pytestmark = [
    pytest.mark.integration,
    pytest.mark.live_openai,
    pytest.mark.skipif(not PHOTO_DIR, reason="Live OpenAI test is opt-in."),
]


def test_live_photo_validation(auth_client, monkeypatch) -> None:
    client, db = auth_client
    assert provider.is_configured(), (
        "Configure OpenAI in the private backend environment."
    )
    monkeypatch.setattr(get_openai_settings(), "openai_global_daily_limit", 15)
    folder = Path(PHOTO_DIR)
    photos = {
        name: (folder / f"{name}.jpg").read_bytes()
        for name in ("gym", "machine", "dumbbells", "cardio", "invalid")
    }
    with Image.open(BytesIO(photos["gym"])) as gym:
        blurry = gym.resize((4, 3)).resize(gym.size)
        stream = BytesIO()
        blurry.save(stream, format="JPEG", quality=35)
        photos["blurry"] = stream.getvalue()

    admin, free_weight, _, cardio = catalog(client, db)
    group = client.get(f"{EXERCISES}/{free_weight}", headers=admin).json()[
        "primary_muscle_group"
    ]["id"]
    machine = client.post(
        EXERCISES,
        headers=admin,
        json={
            "name": "Leg press",
            "equipment": "Leg press machine",
            "equipment_type": "machine",
            "primary_muscle_group_id": group,
        },
    )
    assert machine.status_code == 201
    user = bearer(login(client, register(client)))
    result = client.post(
        PLANS,
        headers=user,
        json={
            "name": "Live photographic validation",
            "workouts": [
                {
                    "name": "A",
                    "exercises": [
                        {"exercise_id": machine.json()["id"], "sets": 1},
                        {"exercise_id": free_weight, "sets": 1},
                    ],
                    "cardio": cardio_plan(cardio),
                }
            ],
        },
    )
    assert result.status_code == 201
    with monkeypatch.context() as cached_plan:
        cached_plan.setattr(
            planning, "utc_now", lambda: datetime.now(UTC) - timedelta(days=7)
        )
        plan = client.get(f"{PLANS}/active", headers=user).json()
    session = session_payload(plan, 0)
    gym_proof, machine_proof, weights_proof, cardio_proof = session["proofs"]
    cases = [
        ("invalid", {**gym_proof, "id": str(uuid4())}, "rejected"),
        ("blurry", {**gym_proof, "id": str(uuid4())}, "inconclusive"),
        ("gym", gym_proof, "approved"),
        ("machine", machine_proof, "approved"),
        ("dumbbells", weights_proof, "approved"),
        ("cardio", cardio_proof, "approved"),
    ]
    outcomes = []
    # Process the first three proofs online, then submit the selected captures
    # while the remaining proofs are still pending, as in offline recovery.
    for name, proof, expected in cases:
        if name == "machine":
            synced = client.post(f"{SESSIONS}/sync", headers=user, json=session)
            assert synced.status_code == 201
            assert synced.json()["validation_status"] == "pending"
        start = perf_counter()
        response = upload(client, user, metadata(session, proof), photos[name])
        seconds = perf_counter() - start
        observed = response.json().get("status", "error")
        print(
            f"LIVE {name}: {observed}, expected={expected}, "
            f"seconds={seconds:.2f}, HTTP={response.status_code}"
        )
        assert response.status_code == 200, "Live API unavailable or rejected request."
        outcomes.append((name, observed, expected))
    final = client.get(f"{SESSIONS}/{session['id']}", headers=user).json()
    assert final["sync_complete"]
    assert db.scalar(select(func.count()).select_from(PhotoAnalysisCall)) == len(cases)
    repeated = upload(client, user, metadata(session, cardio_proof), photos["cardio"])
    assert repeated.status_code == 200
    assert db.scalar(select(func.count()).select_from(PhotoAnalysisCall)) == len(cases)
    print(f"LIVE final session: {final['validation_status']}; real calls: {len(cases)}")
    # The blurry sample is intentionally ambiguous and may be rejected.
    assert all(
        observed == expected or (name == "blurry" and observed == "rejected")
        for name, observed, expected in outcomes
    ), f"Visual classifications differing from expected: {outcomes}"
