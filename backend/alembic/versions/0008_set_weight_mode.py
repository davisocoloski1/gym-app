"""Preserve the load mode of each recorded set.

Revision ID: 0008
Revises: 0007
"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

revision: str = "0008"
down_revision: str | Sequence[str] | None = "0007"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.add_column(
        "session_sets", sa.Column("weight_per_side", sa.Boolean(), nullable=True)
    )


def downgrade() -> None:
    op.drop_column("session_sets", "weight_per_side")
