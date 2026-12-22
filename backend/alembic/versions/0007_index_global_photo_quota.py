"""index global photo quota

Revision ID: 0007
Revises: 0006
"""

from collections.abc import Sequence

from alembic import op

revision: str = "0007"
down_revision: str | Sequence[str] | None = "0006"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.create_index(
        "ix_photo_analysis_calls_requested_at",
        "photo_analysis_calls",
        ["requested_at"],
    )


def downgrade() -> None:
    op.drop_index(
        "ix_photo_analysis_calls_requested_at", table_name="photo_analysis_calls"
    )
