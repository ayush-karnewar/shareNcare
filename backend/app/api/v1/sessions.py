"""
Session management endpoints — get, end, update permissions/duration.
All require a valid session JWT.
"""

from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, Header, Request, status
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy import select

from app.core.database import get_db
from app.core.security import decode_session_token, extract_bearer_token
from app.models.db_models import Session
from app.models.schemas import (
    SessionResponse,
    UpdatePermissionsRequest,
    UpdateDurationRequest,
)
from app.ws.connection_manager import manager

router = APIRouter()


async def get_authorized_session(
    session_id: str,
    authorization: str,
    db: AsyncSession,
    require_host: bool = False,
) -> Session:
    token = extract_bearer_token(authorization)
    payload = decode_session_token(token)

    if payload["sub"] != session_id:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED,
                            detail="Token does not match session")

    stmt = select(Session).where(Session.id == session_id)
    result = await db.execute(stmt)
    session = result.scalar_one_or_none()

    if not session:
        raise HTTPException(status_code=status.HTTP_404_NOT_FOUND,
                            detail={"error": "SESSION_NOT_FOUND", "message": "Session not found"})

    if session.state not in ("active", "pending"):
        raise HTTPException(status_code=status.HTTP_410_GONE,
                            detail="Session has ended")

    return session


@router.get("/{session_id}", response_model=SessionResponse)
async def get_session(
    session_id: str,
    authorization: str = Header(...),
    db: AsyncSession = Depends(get_db),
):
    session = await get_authorized_session(session_id, authorization, db)
    return SessionResponse(
        session_id=str(session.id),
        state=session.state,
        started_at=session.started_at,
        ended_at=session.ended_at,
    )


@router.delete("/{session_id}", status_code=204)
async def end_session(
    session_id: str,
    authorization: str = Header(...),
    db: AsyncSession = Depends(get_db),
):
    session = await get_authorized_session(session_id, authorization, db)
    session.state = "ended"
    session.ended_at = datetime.now(timezone.utc)
    session.end_reason = "disconnect"
    await db.flush()

    # Notify both parties
    for device_id in [str(session.host_device_id), str(session.ctrl_device_id)]:
        await manager.send_to_session(session_id, {
            "type": "session_end",
            "payload": {"reason": "ended"},
        })


@router.patch("/{session_id}/permissions", status_code=204)
async def update_permissions(
    session_id: str,
    body: UpdatePermissionsRequest,
    authorization: str = Header(...),
    db: AsyncSession = Depends(get_db),
):
    session = await get_authorized_session(session_id, authorization, db)
    token = extract_bearer_token(authorization)
    payload = decode_session_token(token)

    # Only host can update permissions
    if str(session.host_device_id) != payload.get("host"):
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN,
                            detail="Only the host can update permissions")

    session.permissions = body.permissions.model_dump()
    await db.flush()

    # Push update to both WebSocket participants
    await manager.send_to_session(session_id, {
        "type": "permissions_update",
        "payload": {"permissions": session.permissions},
        "nonce": __import__("uuid").uuid4().__str__(),
        "timestamp": int(datetime.now(timezone.utc).timestamp() * 1000),
    })


@router.patch("/{session_id}/duration", status_code=204)
async def update_duration(
    session_id: str,
    body: UpdateDurationRequest,
    authorization: str = Header(...),
    db: AsyncSession = Depends(get_db),
):
    session = await get_authorized_session(session_id, authorization, db)
    token = extract_bearer_token(authorization)
    payload = decode_session_token(token)

    if str(session.host_device_id) != payload.get("host"):
        raise HTTPException(status_code=status.HTTP_403_FORBIDDEN,
                            detail="Only the host can update duration")

    session.duration_config = body.new_duration.model_dump()
    await db.flush()
