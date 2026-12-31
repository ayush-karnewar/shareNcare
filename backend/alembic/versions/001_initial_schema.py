"""Initial schema

Revision ID: 001
Revises:
Create Date: 2026-12-29
"""

from typing import Sequence, Union
from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects import postgresql

revision: str = "001"
down_revision: Union[str, None] = None
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    op.create_table(
        "devices",
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("device_code", sa.String(9), nullable=False),
        sa.Column("nickname", sa.String(64), nullable=True),
        sa.Column("push_token", sa.Text(), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("last_seen", sa.DateTime(timezone=True), nullable=False),
        sa.PrimaryKeyConstraint("id"),
        sa.UniqueConstraint("device_code"),
    )
    op.create_index("ix_devices_device_code", "devices", ["device_code"])

    op.create_table(
        "connection_codes",
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("code", sa.String(8), nullable=False),
        sa.Column("host_device_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("expires_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("used", sa.Boolean(), nullable=False, server_default="false"),
        sa.Column("used_at", sa.DateTime(timezone=True), nullable=True),
        sa.ForeignKeyConstraint(["host_device_id"], ["devices.id"], ondelete="CASCADE"),
        sa.PrimaryKeyConstraint("id"),
        sa.UniqueConstraint("code"),
    )
    op.create_index("ix_conn_codes_code", "connection_codes", ["code"])
    op.create_index("ix_conn_codes_expires", "connection_codes", ["expires_at"])

    op.create_table(
        "sessions",
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("host_device_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("ctrl_device_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("session_token", sa.Text(), nullable=False),
        sa.Column("state", sa.String(16), nullable=False, server_default="pending"),
        sa.Column("started_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("ended_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("end_reason", sa.String(32), nullable=True),
        sa.Column("duration_config", postgresql.JSONB(), nullable=True),
        sa.Column("permissions", postgresql.JSONB(), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.ForeignKeyConstraint(["host_device_id"], ["devices.id"]),
        sa.ForeignKeyConstraint(["ctrl_device_id"], ["devices.id"]),
        sa.PrimaryKeyConstraint("id"),
    )

    op.create_table(
        "connection_requests",
        sa.Column("id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("code", sa.String(8), nullable=False),
        sa.Column("host_device_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("ctrl_device_id", postgresql.UUID(as_uuid=True), nullable=False),
        sa.Column("ctrl_nickname", sa.String(64), nullable=True),
        sa.Column("state", sa.String(16), nullable=False, server_default="pending"),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("responded_at", sa.DateTime(timezone=True), nullable=True),
        sa.ForeignKeyConstraint(["host_device_id"], ["devices.id"]),
        sa.ForeignKeyConstraint(["ctrl_device_id"], ["devices.id"]),
        sa.PrimaryKeyConstraint("id"),
    )


def downgrade() -> None:
    op.drop_table("connection_requests")
    op.drop_table("sessions")
    op.drop_index("ix_conn_codes_expires", "connection_codes")
    op.drop_index("ix_conn_codes_code", "connection_codes")
    op.drop_table("connection_codes")
    op.drop_index("ix_devices_device_code", "devices")
    op.drop_table("devices")
