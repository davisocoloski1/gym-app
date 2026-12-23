"""Store ordered motivational messages per account.

Revision ID: 0010
Revises: 0009
"""

from collections.abc import Sequence

import sqlalchemy as sa
from alembic import op

revision: str = "0010"
down_revision: str | Sequence[str] | None = "0009"
branch_labels: str | Sequence[str] | None = None
depends_on: str | Sequence[str] | None = None


def upgrade() -> None:
    op.create_table(
        "motivational_messages",
        sa.Column("user_id", sa.Uuid(), nullable=False),
        sa.Column("id", sa.Uuid(), nullable=False),
        sa.Column("position", sa.Integer(), nullable=False),
        sa.Column("text", sa.String(200), nullable=False),
        sa.PrimaryKeyConstraint("user_id", "id"),
        sa.ForeignKeyConstraint(["user_id"], ["users.id"]),
        sa.CheckConstraint(
            "position >= 0 AND position < 15", name="ck_messages_position"
        ),
        sa.CheckConstraint("char_length(btrim(text)) > 0", name="ck_messages_text"),
        sa.UniqueConstraint("user_id", "position", name="uq_messages_user_position"),
    )


def downgrade() -> None:
    op.drop_table("motivational_messages")
