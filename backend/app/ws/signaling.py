"""
WebSocket signaling router.

Two endpoint types:
  /ws/device/{device_id}   — pre-session device channel (receives incoming requests)
  /ws/signal/{session_token} — bidirectional session signaling (SDP, ICE, events)

Security:
  - Session token validated on connection
  - All relayed messages include their original nonce (not generated here)
  - Backend never inspects SDP content — it only relays
  - No screen/audio data passes through the backend
"""

import json
import logging
from typing import Optional

from fastapi import APIRouter, WebSocket, WebSocketDisconnect, Query
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.database import AsyncSessionLocal
from app.core.security import decode_session_token
from app.models.db_models import Session
from app.ws.connection_manager import manager

logger = logging.getLogger(__name__)
router = APIRouter()

ALLOWED_RELAY_TYPES = {
    "offer", "answer", "ice_candidate",
    "permissions_update", "session_end",
    "privacy_event", "heartbeat",
}


@router.websocket("/device/{device_id}")
async def device_channel(websocket: WebSocket, device_id: str):
    """
    Pre-session channel used to deliver incoming connection requests to the host.
    Authentication is lightweight (device_id only) since no sensitive data flows here.
    The host only receives notification metadata — no session tokens.
    """
    await manager.connect_device(device_id, websocket)
    logger.info("Device channel open: %s", device_id)
    try:
        while True:
            # Keep connection alive; device channel is receive-only from server perspective
            data = await websocket.receive_text()
            # Heartbeat acknowledgement
            try:
                msg = json.loads(data)
                if msg.get("type") == "ping":
                    await websocket.send_text(json.dumps({"type": "pong"}))
            except json.JSONDecodeError:
                pass
    except WebSocketDisconnect:
        logger.info("Device channel closed: %s", device_id)
    finally:
        await manager.disconnect(websocket, device_id=device_id)


@router.websocket("/signal/{session_token}")
async def session_signaling(websocket: WebSocket, session_token: str):
    """
    Bidirectional signaling channel for an active session.
    - Validates JWT on connection
    - Relays SDP and ICE messages between host and controller
    - Never stores or logs SDP content
    - Ends when either party disconnects or sends session_end
    """
    # Validate token before accepting
    try:
        payload = decode_session_token(session_token)
    except Exception:
        await websocket.close(code=4001, reason="Invalid session token")
        return

    session_id = payload["sub"]

    # Verify session is active in DB
    async with AsyncSessionLocal() as db:
        stmt = select(Session).where(
            Session.id == session_id,
            Session.state == "active",
        )
        result = await db.execute(stmt)
        session = result.scalar_one_or_none()
        if not session:
            await websocket.close(code=4002, reason="Session not active")
            return

    await manager.connect_session(session_id, websocket)
    logger.info("Signaling connected for session %s", session_id)

    try:
        while True:
            raw = await websocket.receive_text()

            try:
                envelope = json.loads(raw)
            except json.JSONDecodeError:
                logger.warning("Malformed JSON from session %s", session_id)
                continue

            msg_type = envelope.get("type", "")

            # Only relay known, safe message types
            if msg_type not in ALLOWED_RELAY_TYPES:
                logger.warning("Blocked unknown message type '%s' in session %s", msg_type, session_id)
                continue

            # Validate nonce presence (replay mitigation — full replay prevention
            # requires a nonce store, which is left to production hardening)
            if not envelope.get("nonce"):
                logger.warning("Message missing nonce in session %s", session_id)
                continue

            if msg_type == "session_end":
                # Update DB and notify both sides
                async with AsyncSessionLocal() as db:
                    stmt = select(Session).where(Session.id == session_id)
                    result = await db.execute(stmt)
                    s = result.scalar_one_or_none()
                    if s:
                        s.state = "ended"
                        from datetime import datetime, timezone
                        s.ended_at = datetime.now(timezone.utc)
                        reason = envelope.get("payload", {}).get("reason", "disconnect")
                        s.end_reason = reason
                        await db.commit()
                await manager.send_to_session(session_id, envelope)
                break

            # Relay to all other participants in this session
            await manager.broadcast_to_session_except(session_id, envelope, exclude=websocket)

    except WebSocketDisconnect:
        logger.info("Signaling disconnected for session %s", session_id)
        # Notify remaining participant
        await manager.send_to_session(session_id, {
            "type": "session_end",
            "payload": {"reason": "peer_disconnected"},
            "nonce": __import__("uuid").uuid4().__str__(),
            "timestamp": __import__("time").time_ns() // 1_000_000,
        })
    finally:
        await manager.disconnect(websocket, session_id=session_id)
        logger.info("Signaling cleanup done for session %s", session_id)
