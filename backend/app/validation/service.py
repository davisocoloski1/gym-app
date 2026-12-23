from datetime import timedelta
from math import ceil
from uuid import UUID, uuid4

from fastapi import HTTPException
from sqlalchemy import func, select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.auth.security import utc_now
from app.core.config import get_openai_settings
from app.exercises.models import EquipmentType
from app.sessions.models import SessionPhotoProof, WorkoutSession
from app.sessions.planning import verify_plan
from app.sessions.schemas import ProofKind
from app.sessions.service import training_day
from app.users.models import User
from app.validation import provider
from app.validation.linking import plan_digest, propagate_result
from app.validation.models import PhotoAnalysis, PhotoAnalysisCall
from app.validation.schemas import PhotoMetadata
from app.workouts.schemas import ExerciseResponse, WorkoutResponse
from app.workouts.service import lock_user

MAX_CAPTURES = 5
MAX_DAILY_CALLS = 50
DAILY_WINDOW = timedelta(hours=24)
LEASE_TIME = timedelta(seconds=90)
# Shared PostgreSQL transaction lock for reserving the global vision allowance.
GLOBAL_QUOTA_LOCK = 0x47594D01


def target_criterion(metadata: PhotoMetadata, workout: WorkoutResponse) -> str:
    exercise: ExerciseResponse
    if metadata.kind == ProofKind.EXERCISE:
        planned = next(
            (
                item
                for item in workout.exercises
                if item.id == metadata.planned_exercise_id
            ),
            None,
        )
        if planned is None:
            raise HTTPException(
                status_code=422, detail="Proof exercise is outside the signed workout."
            )
        exercise = planned.exercise
        if exercise.equipment_type == EquipmentType.FREE_WEIGHT:
            return (
                "A imagem mostra dois halteres ou equipamento "
                "claramente compatível com o exercício."
            )
    else:
        if metadata.planned_exercise_id is not None:
            raise HTTPException(
                status_code=422, detail="Unexpected planned exercise reference."
            )
        if metadata.kind == ProofKind.GYM:
            return "A imagem mostra o interior de um ambiente de academia."
        if workout.cardio is None:
            raise HTTPException(status_code=422, detail="Cardio was not planned.")
        exercise = workout.cardio.exercise
    equipment = (exercise.equipment or "").casefold()
    name = exercise.name.casefold()
    if (
        any(
            term in f"{name} {equipment}"
            for term in (
                "peck deck",
                "pec deck",
                "pec fly",
                "rear delt",
                "crucifixo na máquina",
                "crucifixo inverso",
            )
        )
        and exercise.equipment_type == EquipmentType.MACHINE
    ):
        reverse = "inverso" in f"{name} {equipment}" or "rear delt" in name
        function = (
            "abertura horizontal dos braços (crucifixo inverso)"
            if reverse
            else "adução horizontal dos braços (crucifixo/voador)"
        )
        return (
            f"Identifique máquina de {function} (Pec Fly/Rear Delt). "
            "Aprove quando os braços/pegadores ficam abertos ao lado do assento "
            "e permitem fechar ou abrir em arco horizontal, mesmo que parte fique "
            "oculta. Aceite máquina dupla, pegadores ou apoios de cotovelo, torre, "
            "anilhas ou resistência digital, de qualquer marca. "
            "Reprove supino/chest press: alavancas de empurrar para frente ou para "
            "cima, pegadores à frente do peito, sem arco lateral de crucifixo. "
            "Se não der para distinguir os mecanismos pela imagem, inconclusivo."
        )
    return (
        f"Imagem de aparelho ou material compatível com o exercício {exercise.name}. "
        f"Equipamento esperado: {exercise.equipment or exercise.equipment_type}. "
        "Considere a função e os componentes mecânicos; aceite modelos equivalentes "
        "independentemente da marca, cor, geração ou logotipo."
    )


def validate_context(
    db: Session, user: User, metadata: PhotoMetadata
) -> tuple[WorkoutResponse, str, str]:
    now = utc_now()
    if not metadata.started_at <= metadata.captured_at <= now + timedelta(minutes=5):
        raise HTTPException(status_code=422, detail="Invalid photo capture time.")
    day = training_day(metadata.started_at, metadata.timezone)
    plan = verify_plan(
        metadata.signed_plan.get_secret_value(), user.id, metadata.started_at
    )
    workout = next(
        (item for item in plan.workouts if item.id == metadata.workout_id), None
    )
    if not plan.has_cardio or workout is None or not workout.is_complete:
        raise HTTPException(
            status_code=422, detail="Workout missing or incomplete in signed plan."
        )
    criterion = target_criterion(metadata, workout)
    digest = plan_digest(plan.model_dump(mode="json"))
    existing = db.get(WorkoutSession, metadata.session_id)
    registered_proof = db.get(SessionPhotoProof, metadata.id)
    if (
        registered_proof is not None
        and registered_proof.session_id != metadata.session_id
    ):
        raise HTTPException(status_code=409, detail="Photo ID already registered.")
    if existing is not None:
        if (
            existing.user_id != user.id
            or existing.workout_id != metadata.workout_id
            or existing.started_at != metadata.started_at
            or existing.timezone != metadata.timezone
            or plan_digest(existing.plan_snapshot) != digest
        ):
            raise HTTPException(status_code=409, detail="Session reference conflicts.")
        proof = next(
            (proof for proof in existing.proofs if proof.id == metadata.id), None
        )
        if (
            proof is None
            or proof.kind != metadata.kind
            or proof.planned_exercise_id != metadata.planned_exercise_id
            or proof.captured_at != metadata.captured_at
        ):
            raise HTTPException(
                status_code=409, detail="Photo is outside the finalized session."
            )
        if existing.proof_intervention(proof) == "waived":
            raise HTTPException(
                status_code=409, detail="Photo was administratively waived."
            )
    elif (
        db.scalar(
            select(WorkoutSession.id).where(
                WorkoutSession.user_id == user.id, WorkoutSession.training_date == day
            )
        )
        is not None
    ):
        raise HTTPException(
            status_code=409,
            detail="A different workout has been completed for this day.",
        )
    return workout, digest, criterion


def receipt_matches(
    receipt: PhotoAnalysis,
    user: User,
    metadata: PhotoMetadata,
    digest: str,
    image_digest: str,
) -> bool:
    return (
        receipt.user_id == user.id
        and receipt.session_id == metadata.session_id
        and receipt.workout_id == metadata.workout_id
        and receipt.plan_digest == digest
        and receipt.image_digest == image_digest
        and receipt.started_at == metadata.started_at
        and receipt.timezone == metadata.timezone
        and receipt.kind == metadata.kind
        and receipt.planned_exercise_id == metadata.planned_exercise_id
        and receipt.captured_at == metadata.captured_at
    )


def get_or_create_receipt(
    db: Session, user: User, metadata: PhotoMetadata, digest: str, image_digest: str
) -> PhotoAnalysis:
    receipt = db.get(PhotoAnalysis, metadata.id)
    if receipt is not None:
        if not receipt_matches(receipt, user, metadata, digest, image_digest):
            raise HTTPException(
                status_code=409,
                detail="Photo ID already registered with different data.",
            )
        return receipt
    captures = (
        db.scalar(
            select(func.count())
            .select_from(PhotoAnalysis)
            .where(
                PhotoAnalysis.user_id == user.id,
                PhotoAnalysis.session_id == metadata.session_id,
                PhotoAnalysis.kind == metadata.kind,
                PhotoAnalysis.planned_exercise_id == metadata.planned_exercise_id,
            )
        )
        or 0
    )
    if captures >= MAX_CAPTURES:
        raise HTTPException(
            status_code=429, detail="Photo capture attempt limit reached."
        )
    receipt = PhotoAnalysis(
        id=metadata.id,
        user_id=user.id,
        session_id=metadata.session_id,
        workout_id=metadata.workout_id,
        training_date=training_day(metadata.started_at, metadata.timezone),
        started_at=metadata.started_at,
        timezone=metadata.timezone,
        plan_digest=digest,
        image_digest=image_digest,
        kind=metadata.kind.value,
        planned_exercise_id=metadata.planned_exercise_id,
        captured_at=metadata.captured_at,
    )
    db.add(receipt)
    try:
        db.flush()
    except IntegrityError:
        db.rollback()
        raise HTTPException(
            status_code=409, detail="Photo reference conflicts."
        ) from None
    return receipt


def reserve_call(db: Session, receipt: PhotoAnalysis, user: User) -> UUID | None:
    now = utc_now()
    if not provider.is_configured() or (
        receipt.lease_until and receipt.lease_until > now
    ):
        db.commit()
        return None
    count, oldest = db.execute(
        select(func.count(), func.min(PhotoAnalysisCall.requested_at)).where(
            PhotoAnalysisCall.user_id == user.id,
            PhotoAnalysisCall.requested_at > now - DAILY_WINDOW,
        )
    ).one()
    if count >= MAX_DAILY_CALLS:
        retry_after = max(1, ceil((oldest + DAILY_WINDOW - now).total_seconds()))
        db.commit()
        raise HTTPException(
            status_code=429,
            detail="Daily photo analysis limit reached.",
            headers={"Retry-After": str(retry_after)},
        )
    # Serialize the reservation across users and backend processes.
    db.execute(select(func.pg_advisory_xact_lock(GLOBAL_QUOTA_LOCK)))
    now = utc_now()
    global_count, global_oldest = db.execute(
        select(func.count(), func.min(PhotoAnalysisCall.requested_at)).where(
            PhotoAnalysisCall.requested_at > now - DAILY_WINDOW,
        )
    ).one()
    if global_count >= get_openai_settings().openai_global_daily_limit:
        retry_after = max(1, ceil((global_oldest + DAILY_WINDOW - now).total_seconds()))
        db.commit()
        raise HTTPException(
            status_code=429,
            detail="Global photo analysis limit reached.",
            headers={"Retry-After": str(retry_after)},
        )
    lease = uuid4()
    receipt.lease_id = lease
    receipt.lease_until = now + LEASE_TIME
    db.add(PhotoAnalysisCall(user_id=user.id, photo_id=receipt.id, requested_at=now))
    db.commit()
    return lease


def validate_photo(
    db: Session, user: User, metadata: PhotoMetadata, image_digest: str, image: bytes
) -> PhotoAnalysis:
    lock_user(db, user)
    _, digest, criterion = validate_context(db, user, metadata)
    receipt = get_or_create_receipt(db, user, metadata, digest, image_digest)
    if receipt.status != "pending":
        db.commit()
        return receipt
    lease = reserve_call(db, receipt, user)
    if lease is None:
        return receipt
    model = get_openai_settings().openai_vision_model
    # No database transaction or row lock is held while calling the model.
    try:
        assessment = provider.analyze_photo(image, criterion, model)
    except provider.ProviderUnavailable:
        assessment = None
    lock_user(db, user)
    receipt = db.get(PhotoAnalysis, metadata.id, populate_existing=True)
    if receipt.lease_id == lease:
        receipt.lease_id = None
        receipt.lease_until = None
        if assessment is not None:
            receipt.status = assessment.status
            receipt.reason = assessment.reason.strip()[:300]
            receipt.model = model
            receipt.processed_at = utc_now()
            propagate_result(db, receipt)
    db.commit()
    return receipt


def get_analysis(db: Session, user: User, photo_id: UUID) -> PhotoAnalysis:
    receipt = db.scalar(
        select(PhotoAnalysis).where(
            PhotoAnalysis.id == photo_id, PhotoAnalysis.user_id == user.id
        )
    )
    if receipt is None:
        raise HTTPException(status_code=404, detail="Photo analysis not found.")
    return receipt
