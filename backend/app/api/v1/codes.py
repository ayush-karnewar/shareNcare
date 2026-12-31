"""
Connection code generation and validation.
Codes are 6-character alphanumeric, single-use, 10-minute TTL.
"""

from datetime import datetime, timedelta, timezone

from fastapi import APIRouter, Depends, HTTPException, Request, status
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy import select

from app.core.database import get_db
from app.core.security import generate_connection_code, settings
from app.core.rate_limiter import limiter
from app.models.db_models import ConnectionCode, Device
from app.models.schemas import (
    GenerateCodeRequest,
    GenerateCodeResponse,
    ValidateCodeRequest,
    ValidateCodeResponse,
)

router = APIRouter()


@router.post("/generate", response_model=GenerateCodeResponse)
@limiter.limit("10/minute")
async def generate_code(
    request: Request,
    body: GenerateCodeRequest,
    db: AsyncSession = Depends(get_db),
):
    # Validate device exists
    stmt = select(Device).where(Device.id == body.device_id)
    result = await db.execute(stmt)
    device = result.scalar_one_or_none()
    if not device:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND, detail="Device not found")

    # Invalidate any existing unused codes for this device
    existing_stmt = select(ConnectionCode).where(
        ConnectionCode.host_device_id == device.id,
        ConnectionCode.used == False,  # noqa: E712
    )
    existing_result = await db.execute(existing_stmt)
    for old_code in existing_result.scalars():
        old_code.used = True

    # Generate unique code
    for _ in range(20):
        code = generate_connection_code(settings.code_length)
        check = await db.execute(
            select(ConnectionCode).where(
                ConnectionCode.code == code,
                ConnectionCode.used == False,  # noqa: E712
            )
        )
        if not check.scalar_one_or_none():
            break

    expires_at = datetime.now(timezone.utc) + timedelta(seconds=settings.code_ttl_seconds)

    conn_code = ConnectionCode(
        code=code,
        host_device_id=device.id,
        expires_at=expires_at,
    )
    db.add(conn_code)
    await db.flush()

    return GenerateCodeResponse(
        code=code,
        expires_at=expires_at,
        ttl_seconds=settings.code_ttl_seconds,
    )


@router.post("/validate", response_model=ValidateCodeResponse)
@limiter.limit("20/minute")
async def validate_code(
    request: Request,
    body: ValidateCodeRequest,
    db: AsyncSession = Depends(get_db),
):
    stmt = (
        select(ConnectionCode)
        .where(
            ConnectionCode.code == body.code.upper(),
            ConnectionCode.used == False,  # noqa: E712
            ConnectionCode.expires_at > datetime.now(timezone.utc),
        )
    )
    result = await db.execute(stmt)
    conn_code = result.scalar_one_or_none()

    if not conn_code:
        return ValidateCodeResponse(valid=False)

    # Load host device for nickname
    device_stmt = select(Device).where(Device.id == conn_code.host_device_id)
    device_result = await db.execute(device_stmt)
    host = device_result.scalar_one_or_none()

    return ValidateCodeResponse(valid=True, host_nickname=host.nickname if host else None)
