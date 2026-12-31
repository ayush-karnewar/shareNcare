"""
Device registration endpoint.
Devices register with a fingerprint hash; same device always gets same record.
"""

import hashlib
import uuid
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, Request
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy import select

from app.core.database import get_db
from app.core.security import generate_device_code
from app.core.rate_limiter import limiter
from app.models.db_models import Device
from app.models.schemas import RegisterDeviceRequest, RegisterDeviceResponse

router = APIRouter()


@router.post("/register", response_model=RegisterDeviceResponse)
@limiter.limit("20/minute")
async def register_device(
    request: Request,
    body: RegisterDeviceRequest,
    db: AsyncSession = Depends(get_db),
):
    # Deterministic fingerprint key — same device always maps to same row
    fp_key = hashlib.sha256(body.device_fingerprint.encode()).hexdigest()[:32]

    # Look up existing device by fingerprint key stored in push_token field
    stmt = select(Device).where(Device.push_token == fp_key)
    result = await db.execute(stmt)
    existing = result.scalar_one_or_none()

    if existing:
        existing.nickname = body.nickname
        existing.last_seen = datetime.now(timezone.utc)
        await db.flush()
        return RegisterDeviceResponse(
            device_code=existing.device_code,
            device_id=str(existing.id),
            created=False,
        )

    # Generate a unique 9-digit device code
    code = None
    for _ in range(20):
        candidate = generate_device_code()
        check = await db.execute(
            select(Device).where(Device.device_code == candidate)
        )
        if not check.scalar_one_or_none():
            code = candidate
            break

    if not code:
        code = generate_device_code()  # fallback

    device = Device(
        device_code=code,
        nickname=body.nickname,
        push_token=fp_key,          # store fingerprint hash here for lookup
    )
    db.add(device)
    await db.flush()

    return RegisterDeviceResponse(
        device_code=device.device_code,
        device_id=str(device.id),
        created=True,
    )
