"""Opt-in comparison of equipment criteria, with at most 30 metered calls."""

from datetime import UTC, datetime, timedelta
from io import BytesIO
from os import getenv
from pathlib import Path
from time import perf_counter
from types import SimpleNamespace
from uuid import uuid4

import pytest
from PIL import Image
from sqlalchemy import func, select

from app.core.config import get_openai_settings
from app.sessions import planning
from app.validation import provider, service
from app.validation.models import PhotoAnalysisCall
from tests.helpers import bearer, login, register
from tests.test_photo_validation_integration import metadata, upload
from tests.test_session_integration import session_payload
from tests.test_workout_integration import EXERCISES, PLANS, cardio_plan, catalog

PHOTO_DIR = getenv("GYM_EQUIPMENT_COMPARISON_DIR")
pytestmark = [
    pytest.mark.integration,
    pytest.mark.live_openai,
    pytest.mark.skipif(not PHOTO_DIR, reason="Equipment comparison is opt-in."),
]


def jpeg_bytes(image: Image.Image) -> bytes:
    buffer = BytesIO()
    image.save(buffer, format="JPEG", quality=85)
    return buffer.getvalue()


def test_equipment_comparison(auth_client, monkeypatch) -> None:
    client, db = auth_client
    assert provider.is_configured()
    monkeypatch.setattr(get_openai_settings(), "openai_global_daily_limit", 30)
    folder = Path(PHOTO_DIR)
    photos = {
        name: (folder / f"{name}.jpg").read_bytes()
        for name in ("pec-deck", "atx", "chest-press")
    }
    with Image.open(BytesIO(photos["pec-deck"])) as image:
        photos["blurry"] = jpeg_bytes(image.resize((4, 4)).resize(image.size))
        photos["partial"] = jpeg_bytes(
            image.crop((0, 0, image.width // 5, image.height // 5))
        )

    admin, strength, _, cardio = catalog(client, db)
    group = client.get(f"{EXERCISES}/{strength}", headers=admin).json()[
        "primary_muscle_group"
    ]["id"]
    exercise_ids = []
    for name, equipment in (
        ("Crucifixo na máquina (Peck Deck)", "Peck Deck"),
        ("Crucifixo inverso", "Peck Deck inverso"),
    ):
        response = client.post(
            EXERCISES,
            headers=admin,
            json={
                "name": name,
                "equipment": equipment,
                "equipment_type": "machine",
                "primary_muscle_group_id": group,
            },
        )
        assert response.status_code == 201
        exercise_ids.append(response.json()["id"])
    user = bearer(login(client, register(client)))
    response = client.post(
        PLANS,
        headers=user,
        json={
            "name": "Equipment comparison",
            "workouts": [
                {
                    "name": "A",
                    "exercises": [
                        {"exercise_id": exercise, "sets": 1}
                        for exercise in exercise_ids
                    ],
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

    cases = [
        ("pec-deck", 0, "approved"),
        ("atx", 0, "approved"),
        ("pec-deck", 1, "approved"),
        ("atx", 1, "approved"),
        ("chest-press", 0, "rejected"),
        ("chest-press", 1, "rejected"),
        ("blurry", 0, "inconclusive"),
        ("partial", 0, "inconclusive"),
    ]
    variants = ("baseline-low", "proposed-low", "proposed-high")
    if getenv("GYM_EQUIPMENT_COMPARISON_REFINEMENT") == "1":
        variants = ("refinement-low",)
        cases = [cases[index] for index in (0, 1, 3, 4, 5, 7)]
        monkeypatch.setattr(get_openai_settings(), "openai_global_daily_limit", 6)
    assert len(cases) * len(variants) <= 30
    real_client = provider.get_client()
    original_criterion = service.target_criterion
    original_parse = real_client.responses.parse
    for variant in variants:

        def criterion(meta, workout):
            if variant == "refinement-low":
                return original_criterion(meta, workout)
            exercise = next(
                item.exercise
                for item in workout.exercises
                if item.id == meta.planned_exercise_id
            )
            if variant == "baseline-low":
                return (
                    "Imagem de aparelho ou material compatível com o exercício "
                    f"{exercise.name}. Equipamento esperado: "
                    f"{exercise.equipment or exercise.equipment_type}."
                )
            function = (
                "abertura horizontal dos braços (crucifixo inverso)"
                if "inverso" in exercise.name.casefold()
                else "adução horizontal dos braços (crucifixo/voador)"
            )
            return (
                f"Aparelho de {function}: assento e braços articulados com pegadores "
                "ou apoios de antebraço/cotovelo. Aceite versões dedicadas e duplas "
                "(Pec Fly/Rear Delt), de qualquer marca, com torre, anilhas "
                "ou resistência digital. Uma máquina de dupla função é compatível "
                "mesmo regulada para a outra função. Não confunda com supino/chest "
                "press ou polia de crossover; se a foto não mostrar elementos "
                "suficientes para identificar a função, inconclusivo."
            )

        monkeypatch.setattr(service, "target_criterion", criterion)
        for name, exercise, expected in cases:
            usage = []

            def parse(**kwargs):
                kwargs["input"][0]["content"][1]["detail"] = (
                    "high" if variant == "proposed-high" else "low"
                )
                result = original_parse(**kwargs)
                if result.usage:
                    usage.append(
                        (result.usage.input_tokens, result.usage.output_tokens)
                    )
                return result

            monkeypatch.setattr(
                provider,
                "get_client",
                lambda: SimpleNamespace(responses=SimpleNamespace(parse=parse)),
            )
            session = session_payload(plan, 0)
            proof = session["proofs"][exercise + 1]
            start = perf_counter()
            result = upload(
                client,
                user,
                metadata(session, {**proof, "id": str(uuid4())}),
                photos[name],
            )
            elapsed = perf_counter() - start
            observed = result.json().get("status")
            print(
                f"COMPARISON {variant} {name}/{exercise} expected={expected} "
                f"observed={observed} seconds={elapsed:.2f} tokens={usage}",
                flush=True,
            )
            assert result.status_code == 200 and len(usage) == 1
    calls = db.scalar(select(func.count()).select_from(PhotoAnalysisCall))
    assert calls == len(cases) * len(variants)
