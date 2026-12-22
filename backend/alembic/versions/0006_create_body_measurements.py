"""create body measurements

Revision ID: 0006
Revises: 0005
"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

revision: str = "0006"
down_revision: str | Sequence[str] | None = "0005"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.create_table(
        "body_measurements",
        sa.Column("id", sa.Uuid(), nullable=False),
        sa.Column("user_id", sa.Uuid(), nullable=False),
        sa.Column("measured_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("weight_kg", sa.Numeric(6, 2), nullable=True),
        sa.Column("height_cm", sa.Numeric(6, 2), nullable=True),
        sa.CheckConstraint(
            "weight_kg IS NOT NULL OR height_cm IS NOT NULL",
            name="ck_body_measurements_has_value",
        ),
        sa.CheckConstraint("weight_kg > 0", name="ck_body_measurements_weight"),
        sa.CheckConstraint("height_cm > 0", name="ck_body_measurements_height"),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"]),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index(
        "ix_body_measurements_user_measured",
        "body_measurements",
        ["user_id", "measured_at", "id"],
    )


def downgrade() -> None:
    op.drop_index("ix_body_measurements_user_measured", table_name="body_measurements")
    op.drop_table("body_measurements")
