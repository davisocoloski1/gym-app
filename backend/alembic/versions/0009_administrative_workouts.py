"""Store administrative workout interventions and partial cardio.

Revision ID: 0009
Revises: 0008
"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op
from sqlalchemy.dialects.postgresql import JSONB

revision: str = "0009"
down_revision: str | Sequence[str] | None = "0008"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.add_column(
        "workout_sessions",
        sa.Column(
            "administrative_actions", JSONB(), nullable=False, server_default="[]"
        ),
    )
    op.drop_constraint(
        "ck_sessions_validation_status", "workout_sessions", type_="check"
    )
    op.create_check_constraint(
        "ck_sessions_validation_status",
        "workout_sessions",
        "validation_status IN ('pending', 'approved', 'inconclusive', "
        "'rejected', 'administrative')",
    )
    op.drop_constraint("ck_sessions_cardio", "workout_sessions", type_="check")
    op.create_check_constraint(
        "ck_sessions_cardio",
        "workout_sessions",
        "(cardio_duration_seconds IS NULL AND cardio_distance_meters IS NULL) "
        "OR (cardio_duration_seconds > 0 AND cardio_distance_meters >= 0 "
        "AND cardio_duration_seconds IS NOT NULL "
        "AND cardio_distance_meters IS NOT NULL)",
    )


def downgrade() -> None:
    op.drop_constraint("ck_sessions_cardio", "workout_sessions", type_="check")
    op.create_check_constraint(
        "ck_sessions_cardio",
        "workout_sessions",
        "(cardio_duration_seconds IS NULL AND cardio_distance_meters IS NULL) "
        "OR (cardio_duration_seconds > 0 AND cardio_distance_meters > 0 "
        "AND cardio_duration_seconds IS NOT NULL "
        "AND cardio_distance_meters IS NOT NULL)",
    )
    op.drop_constraint(
        "ck_sessions_validation_status", "workout_sessions", type_="check"
    )
    op.create_check_constraint(
        "ck_sessions_validation_status",
        "workout_sessions",
        "validation_status IN ('pending', 'approved', 'inconclusive', 'rejected')",
    )
    op.drop_column("workout_sessions", "administrative_actions")
