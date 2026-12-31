"""Unit tests for the WebSocket connection manager."""

import asyncio
import json
import pytest
from unittest.mock import AsyncMock, MagicMock

from app.ws.connection_manager import ConnectionManager


@pytest.mark.asyncio
async def test_device_connect_adds_to_registry():
    manager = ConnectionManager()
    ws = AsyncMock()
    await manager.connect_device("device-001", ws)
    assert manager.device_online("device-001")


@pytest.mark.asyncio
async def test_device_disconnect_removes_from_registry():
    manager = ConnectionManager()
    ws = AsyncMock()
    await manager.connect_device("device-001", ws)
    await manager.disconnect(ws, device_id="device-001")
    assert not manager.device_online("device-001")


@pytest.mark.asyncio
async def test_send_to_device_calls_send_text():
    manager = ConnectionManager()
    ws = AsyncMock()
    await manager.connect_device("device-001", ws)
    await manager.send_to_device("device-001", {"type": "test", "value": 1})
    ws.send_text.assert_called_once()
    payload = json.loads(ws.send_text.call_args[0][0])
    assert payload["type"] == "test"


@pytest.mark.asyncio
async def test_send_to_nonexistent_device_does_not_raise():
    manager = ConnectionManager()
    # Should complete silently with no connections registered
    await manager.send_to_device("ghost-device", {"type": "ping"})


@pytest.mark.asyncio
async def test_session_participant_count():
    manager = ConnectionManager()
    ws1, ws2 = AsyncMock(), AsyncMock()
    await manager.connect_session("sess-001", ws1)
    await manager.connect_session("sess-001", ws2)
    assert manager.session_participant_count("sess-001") == 2


@pytest.mark.asyncio
async def test_broadcast_excludes_sender():
    manager = ConnectionManager()
    ws1, ws2, ws3 = AsyncMock(), AsyncMock(), AsyncMock()
    await manager.connect_session("sess-001", ws1)
    await manager.connect_session("sess-001", ws2)
    await manager.connect_session("sess-001", ws3)

    await manager.broadcast_to_session_except("sess-001", {"type": "offer", "sdp": "..."}, exclude=ws1)

    ws1.send_text.assert_not_called()
    ws2.send_text.assert_called_once()
    ws3.send_text.assert_called_once()


@pytest.mark.asyncio
async def test_dead_connection_removed_on_send():
    manager = ConnectionManager()
    dead_ws = AsyncMock()
    dead_ws.send_text.side_effect = Exception("connection closed")
    await manager.connect_device("device-002", dead_ws)

    await manager.send_to_device("device-002", {"type": "ping"})

    # Dead connection should have been pruned
    assert not manager.device_online("device-002")
