from datetime import timedelta

from fastapi import HTTPException
from sqlalchemy import delete, func, select
from sqlalchemy.dialects.postgresql import insert
from sqlalchemy.orm import Session

from app.auth.security import utc_now
from app.users.models import BodyMeasurement, MotivationalMessage, User
from app.users.schemas import (
    BodyMeasurementFilters,
    BodyMeasurementResponse,
    BodyMeasurementWrite,
    LatestBodyMeasurements,
    MotivationalMessages,
    MotivationalMessageWrite,
)


def list_messages(db: Session, user: User) -> MotivationalMessages:
    items = db.scalars(
        select(MotivationalMessage)
        .where(MotivationalMessage.user_id == user.id)
        .order_by(MotivationalMessage.position)
    ).all()
    return MotivationalMessages(
        messages=[
            MotivationalMessageWrite(id=item.id, text=item.text) for item in items
        ]
    )


def replace_messages(
    db: Session, user: User, data: MotivationalMessages
) -> MotivationalMessages:
    user_id = user.id
    # Lock the account so concurrent replacements cannot interleave.
    db.execute(select(User.id).where(User.id == user_id).with_for_update())
    db.execute(
        delete(MotivationalMessage).where(MotivationalMessage.user_id == user_id)
    )
    db.add_all(
        MotivationalMessage(user_id=user_id, id=item.id, text=item.text, position=index)
        for index, item in enumerate(data.messages)
    )
    db.commit()
    return data


def save_measurement(
    db: Session, user: User, data: BodyMeasurementWrite
) -> tuple[BodyMeasurement, bool]:
    if data.measured_at > utc_now() + timedelta(minutes=5):
        raise HTTPException(status_code=422, detail="Invalid measurement time.")
    created = db.scalar(
        insert(BodyMeasurement)
        .values(user_id=user.id, **data.model_dump())
        .on_conflict_do_nothing(index_elements=[BodyMeasurement.id])
        .returning(BodyMeasurement.id)
    )
    measurement = db.get(BodyMeasurement, data.id)
    if (
        measurement is None
        or measurement.user_id != user.id
        or (
            BodyMeasurementResponse.model_validate(measurement).model_dump()
            != data.model_dump()
        )
    ):
        raise HTTPException(
            status_code=409, detail="Measurement ID already registered."
        )
    db.commit()
    return measurement, created is not None


def list_measurements(
    db: Session, user: User, filters: BodyMeasurementFilters
) -> tuple[list[BodyMeasurement], int]:
    query = select(BodyMeasurement).where(BodyMeasurement.user_id == user.id)
    total = db.scalar(select(func.count()).select_from(query.subquery())) or 0
    items = db.scalars(
        query.order_by(BodyMeasurement.measured_at.desc(), BodyMeasurement.id.desc())
        .limit(filters.limit)
        .offset(filters.offset)
    ).all()
    return list(items), total


def latest_measurements(db: Session, user: User) -> LatestBodyMeasurements:
    query = (
        select(BodyMeasurement)
        .where(BodyMeasurement.user_id == user.id)
        .order_by(BodyMeasurement.measured_at.desc(), BodyMeasurement.id.desc())
        .limit(1)
    )
    weight = db.scalar(query.where(BodyMeasurement.weight_kg.is_not(None)))
    height = db.scalar(query.where(BodyMeasurement.height_cm.is_not(None)))
    return LatestBodyMeasurements(
        weight=BodyMeasurementResponse.model_validate(weight) if weight else None,
        height=BodyMeasurementResponse.model_validate(height) if height else None,
    )
