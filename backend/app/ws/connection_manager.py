"""
WebSocket connection manager.

Tracks connections by:
  - device_id  → used before a session is established (device-level channel)
  - session_id → used during an active session (bidirectional signaling)

Thread-safe for single-process deployments.
For multi-process, replace with Redis Pub/Sub.
"""

import asyncio
import json
import logging
from collections import defaultdict
from typing import Dict, Set

from fastapi import WebSocket

logger = logging.getLogger(__name__)


class ConnectionManager:
    def __init__(self):
        # device_id -> set of websocket connections
        self._device_connections: Dict[str, Set[WebSocket]] = defaultdict(set)
        # session_id -> set of websocket connections
        self._session_connections: Dict[str, Set[WebSocket]] = defaultdict(set)
        self._lock = asyncio.Lock()

    # ----- Lifecycle -----

    async def connect_device(self, device_id: str, ws: WebSocket):
        await ws.accept()
        async with self._lock:
            self._device_connections[device_id].add(ws)
        logger.debug("Device connected: %s", device_id)

    async def connect_session(self, session_id: str, ws: WebSocket):
        await ws.accept()
        async with self._lock:
            self._session_connections[session_id].add(ws)
        logger.debug("Session WS connected: %s", session_id)

    async def disconnect(self, ws: WebSocket, device_id: str = None, session_id: str = None):
        async with self._lock:
            if device_id:
                self._device_connections[device_id].discard(ws)
            if session_id:
                self._session_connections[session_id].discard(ws)

    # ----- Sending -----

    async def send_to_device(self, device_id: str, message: dict):
        payload = json.dumps(message)
        async with self._lock:
            conns = set(self._device_connections.get(device_id, set()))
        dead = set()
        for ws in conns:
            try:
                await ws.send_text(payload)
            except Exception:
                dead.add(ws)
        if dead:
            async with self._lock:
                self._device_connections[device_id] -= dead

    async def send_to_session(self, session_id: str, message: dict):
        payload = json.dumps(message)
        async with self._lock:
            conns = set(self._session_connections.get(session_id, set()))
        dead = set()
        for ws in conns:
            try:
                await ws.send_text(payload)
            except Exception:
                dead.add(ws)
        if dead:
            async with self._lock:
                self._session_connections[session_id] -= dead

    async def broadcast_to_session_except(
        self, session_id: str, message: dict, exclude: WebSocket
    ):
        """Send to all session participants except the sender."""
        payload = json.dumps(message)
        async with self._lock:
            conns = set(self._session_connections.get(session_id, set()))
        dead = set()
        for ws in conns:
            if ws is exclude:
                continue
            try:
                await ws.send_text(payload)
            except Exception:
                dead.add(ws)
        if dead:
            async with self._lock:
                self._session_connections[session_id] -= dead

    def device_online(self, device_id: str) -> bool:
        return bool(self._device_connections.get(device_id))

    def session_participant_count(self, session_id: str) -> int:
        return len(self._session_connections.get(session_id, set()))


# Global singleton
manager = ConnectionManager()
