from hashlib import sha256
from json import dumps

from fastapi import HTTPException
from sqlalchemy import select
from sqlalchemy.orm import Session

from app.sessions.models import SessionPhotoProof, WorkoutSession
from app.validation.models import PhotoAnalysis


def plan_digest(snapshot: dict) -> str:
    return sha256(
        dumps(snapshot, sort_keys=True, separators=(",", ":")).encode()
    ).hexdigest()


def matches_proof(
    analysis: PhotoAnalysis, session: WorkoutSession, proof: SessionPhotoProof
) -> bool:
    return (
        analysis.id == proof.id
        and analysis.user_id == session.user_id
        and analysis.session_id == session.id
        and analysis.workout_id == session.workout_id
        and analysis.plan_digest == plan_digest(session.plan_snapshot)
        and analysis.started_at == session.started_at
        and analysis.timezone == session.timezone
        and analysis.kind == proof.kind
        and analysis.planned_exercise_id == proof.planned_exercise_id
        and analysis.captured_at == proof.captured_at
    )


def update_validation_status(session: WorkoutSession) -> None:
    statuses = {
        proof.status
        for proof in session.proofs
        if session.proof_intervention(proof) not in {"waived", "manual_approval"}
    }
    if "pending" in statuses or (not statuses and not session.administrative_actions):
        session.validation_status = "pending"
    elif "rejected" in statuses:
        session.validation_status = "rejected"
    elif "inconclusive" in statuses:
        session.validation_status = "inconclusive"
    elif session.administrative_actions:
        session.validation_status = "administrative"
    else:
        session.validation_status = "approved"


def apply_analysis(proof: SessionPhotoProof, analysis: PhotoAnalysis) -> None:
    proof.status = analysis.status
    proof.reason = analysis.reason
    proof.processed_at = analysis.processed_at


def attach_existing_analyses(db: Session, session: WorkoutSession) -> None:
    receipts = {
        receipt.id: receipt
        for receipt in db.scalars(
            select(PhotoAnalysis).where(
                PhotoAnalysis.id.in_([proof.id for proof in session.proofs])
            )
        )
    }
    for proof in session.proofs:
        receipt = receipts.get(proof.id)
        if receipt is not None:
            if not matches_proof(receipt, session, proof):
                raise HTTPException(
                    status_code=409,
                    detail="Photo reference conflicts with its analysis.",
                )
            apply_analysis(proof, receipt)
    update_validation_status(session)


def propagate_result(db: Session, analysis: PhotoAnalysis) -> None:
    session = db.get(WorkoutSession, analysis.session_id, populate_existing=True)
    if session is None:
        return
    for proof in session.proofs:
        if proof.id == analysis.id:
            if not matches_proof(analysis, session, proof):
                raise HTTPException(
                    status_code=409,
                    detail="Photo reference conflicts with its analysis.",
                )
            apply_analysis(proof, analysis)
            update_validation_status(session)
            return
