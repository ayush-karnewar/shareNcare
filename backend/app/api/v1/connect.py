"""
Connection request flow:
1. Controller POSTs /request with code → backend records request, pushes to host via WS
2. Host POSTs /respond → backend creates session, distributes tokens
"""

import uuid
from datetime import datetime, timezone

from fastapi import APIRouter, Depends, HTTPException, Request, status
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy import select

from app.core.database import get_db
from app.core.security import (
    create_session_token,
    generate_turn_credentials,
    extract_bearer_token,
)
from app.core.rate_limiter import limiter
from app.models.db_models import ConnectionCode, ConnectionRequest, Device, Session
from app.models.schemas import (
    ConnectRequest,
    ConnectRequestResponse,
    ConnectRespondRequest,
    ConnectRespondResponse,
    TurnCredentialsSchema,
)
from app.ws.connection_manager import manager

router = APIRouter()


@router.post("/request", response_model=ConnectRequestResponse)
@limiter.limit("5/minute")
async def send_connection_request(
    request: Request,
    body: ConnectRequest,
    db: AsyncSession = Depends(get_db),
):
    # Validate code
    code_stmt = select(ConnectionCode).where(
        ConnectionCode.code == body.code.upper(),
        ConnectionCode.used == False,  # noqa: E712
        ConnectionCode.expires_at > datetime.now(timezone.utc),
    )
    result = await db.execute(code_stmt)
    conn_code = result.scalar_one_or_none()

    if not conn_code:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail={"error": "CODE_INVALID", "message": "Code is invalid or expired"},
        )

    # Validate controller device
    ctrl_stmt = select(Device).where(Device.id == body.controller_device_id)
    ctrl_result = await db.execute(ctrl_stmt)
    ctrl_device = ctrl_result.scalar_one_or_none()
    if not ctrl_device:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Controller device not found",
        )

    # Create connection request record
    conn_request = ConnectionRequest(
        code=body.code.upper(),
        host_device_id=conn_code.host_device_id,
        ctrl_device_id=ctrl_device.id,
        ctrl_nickname=body.controller_nickname,
        state="pending",
    )
    db.add(conn_request)
    await db.flush()

    # Push notification to host device via WebSocket
    host_device_id = str(conn_code.host_device_id)
    await manager.send_to_device(
        host_device_id,
        {
            "type": "incoming_request",
            "request_id": str(conn_request.id),
            "controller_device_id": str(ctrl_device.id),
            "controller_nickname": body.controller_nickname,
        },
    )

    return ConnectRequestResponse(
        request_id=str(conn_request.id),
        status="pending",
    )


@router.post("/respond", response_model=ConnectRespondResponse)
@limiter.limit("10/minute")
async def respond_to_connection(
    request: Request,
    body: ConnectRespondRequest,
    db: AsyncSession = Depends(get_db),
):
    # Load connection request
    req_stmt = select(ConnectionRequest).where(
        ConnectionRequest.id == body.request_id,
        ConnectionRequest.state == "pending",
    )
    req_result = await db.execute(req_stmt)
    conn_request = req_result.scalar_one_or_none()

    if not conn_request:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail={"error": "REQUEST_NOT_FOUND", "message": "Connection request not found"},
        )

    now = datetime.now(timezone.utc)
    conn_request.responded_at = now

    if not body.accept:
        conn_request.state = "rejected"
        await db.flush()

        # Notify controller of rejection
        await manager.send_to_device(
            str(conn_request.ctrl_device_id),
            {"type": "session_end", "payload": {"reason": "rejected"}},
        )
        return ConnectRespondResponse()

    # Accept — create session
    conn_request.state = "accepted"

    # Mark code as used
    code_stmt = select(ConnectionCode).where(ConnectionCode.code == conn_request.code)
    code_result = await db.execute(code_stmt)
    conn_code = code_result.scalar_one_or_none()
    if conn_code:
        conn_code.used = True
        conn_code.used_at = now

    # Build permissions JSON
    perms_dict = None
    if body.permissions:
        perms_dict = body.permissions.model_dump()

    duration_dict = None
    if body.duration:
        duration_dict = body.duration.model_dump()

    session_id = str(uuid.uuid4())
    session_token = create_session_token(
        session_id=session_id,
        host_device_id=str(conn_request.host_device_id),
        ctrl_device_id=str(conn_request.ctrl_device_id),
    )

    session = Session(
        id=uuid.UUID(session_id),
        host_device_id=conn_request.host_device_id,
        ctrl_device_id=conn_request.ctrl_device_id,
        session_token=session_token,
        state="active",
        started_at=now,
        permissions=perms_dict,
        duration_config=duration_dict,
    )
    db.add(session)
    await db.flush()

    # Generate TURN credentials
    turn_creds = generate_turn_credentials(str(conn_request.ctrl_device_id))

    # Notify controller with their session token
    await manager.send_to_device(
        str(conn_request.ctrl_device_id),
        {
            "type": "session_accepted",
            "session_id": session_id,
            "session_token": session_token,
            "turn_credentials": turn_creds,
        },
    )

    return ConnectRespondResponse(
        session_id=session_id,
        session_token=session_token,
        turn_credentials=TurnCredentialsSchema(**turn_creds),
    )
