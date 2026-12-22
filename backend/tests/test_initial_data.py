import pytest
from sqlalchemy import select

from app.auth.schemas import RegisterRequest
from app.auth.service import register_user
from app.exercises.initial_catalog import INITIAL_CATALOG, INITIAL_IMAGE_BASE_URL
from app.exercises.models import EquipmentType, Exercise, ExerciseCategory, MuscleGroup
from app.seed_initial_data import SeedResult, seed_initial_data
from app.workouts.initial_plans import INITIAL_PLANS
from app.workouts.models import WorkoutPlan
from tests.helpers import bearer, credentials, login

pytestmark = pytest.mark.integration


def test_initial_data_preserves_existing_records_and_can_be_repeated(auth_client):
    client, db = auth_client
    account = credentials()
    user = register_user(db, RegisterRequest.model_validate(account))
    group = MuscleGroup(name="bíceps")
    exercise = Exercise(
        name="Rosca concentrada",
        primary_muscle_group=group,
        equipment_type=EquipmentType.FREE_WEIGHT,
        description="Existing description",
    )
    personal_plan = WorkoutPlan(
        name=next(iter(INITIAL_PLANS)),
        owner_id=user.id,
        description="Personal plan",
        is_active=True,
    )
    db.add_all([group, exercise, personal_plan])
    db.commit()
    original_ids = (group.id, exercise.id, personal_plan.id)

    expected_items = sum(
        len(exercises)
        for workouts in INITIAL_PLANS.values()
        for _, exercises in workouts
    )
    result = seed_initial_data(db)
    assert result == SeedResult(13, 86, 5, 13, expected_items)
    db.commit()

    assert len(list(db.scalars(select(MuscleGroup)))) == 14
    catalog = list(db.scalars(select(Exercise)))
    assert len(catalog) == 87
    assert all(
        item.id == exercise.id
        or item.image_url == f"{INITIAL_IMAGE_BASE_URL}{item.id}.webp"
        for item in catalog
    )
    assert sum(item.category == ExerciseCategory.CARDIO for item in catalog) == 6
    assert {item.name for item in catalog} == {
        name for entries in INITIAL_CATALOG.values() for name, *_ in entries
    }
    assert all(
        item.primary_muscle_group not in item.secondary_muscle_groups
        for item in catalog
    )

    templates = list(
        db.scalars(select(WorkoutPlan).where(WorkoutPlan.owner_id.is_(None)))
    )
    assert {template.name for template in templates} == set(INITIAL_PLANS)
    for template in templates:
        definitions = INITIAL_PLANS[template.name]
        assert not template.is_active
        assert template.is_complete
        assert len(template.workouts) == len(definitions)
        for workout, (name, exercise_names) in zip(
            template.workouts, definitions, strict=True
        ):
            assert workout.name == name
            assert workout.rest_between_sets_seconds == 60
            assert workout.rest_between_exercises_seconds == 120
            assert [item.exercise.name for item in workout.active_exercises] == list(
                exercise_names
            )
            for item in workout.active_exercises:
                assert item.sets == (
                    4 if workout.position == 0 and item.position == 0 else 3
                )
                assert (item.min_reps, item.max_reps) == (8, 12)
            if workout.position == len(definitions) - 1:
                assert workout.cardio_exercise.name == "Esteira"
                assert workout.cardio_duration_seconds == 1200
                assert workout.cardio_distance_meters == 2000
            else:
                assert workout.cardio_exercise is None

    # Verify that a normal account can see and copy the seeded templates.
    headers = bearer(login(client, account))
    response = client.get(
        "/api/v1/workout-plans", params={"kind": "template"}, headers=headers
    )
    assert response.status_code == 200
    assert response.json()["total"] == 5
    template = templates[0]
    response = client.post(
        f"/api/v1/workout-plans/{template.id}/copy", json={}, headers=headers
    )
    assert response.status_code == 201
    assert response.json()["is_template"] is False
    assert response.json()["is_complete"] is True

    # Simulate later edits to shared records and repeat the seed.
    renamed = next(item for item in catalog if item.name == "Supino reto com barra")
    renamed.name = "Supino reto com barra (editado)"
    renamed.image_url = "https://example.com/exercise.png"
    template.name = "Ficha padrão editada"
    template.is_archived = True
    db.commit()

    assert seed_initial_data(db) == SeedResult()
    db.commit()
    assert (group.id, exercise.id, personal_plan.id) == original_ids
    assert group.name == "bíceps"
    assert exercise.description == "Existing description"
    assert personal_plan.description == "Personal plan"
    assert personal_plan.is_active
    assert personal_plan.owner_id == user.id
    assert renamed.name == "Supino reto com barra (editado)"
    assert renamed.image_url == "https://example.com/exercise.png"
    assert template.name == "Ficha padrão editada"
    assert template.is_archived
    assert len(list(db.scalars(select(Exercise)))) == 87
    assert len(list(db.scalars(select(WorkoutPlan)))) == 7
