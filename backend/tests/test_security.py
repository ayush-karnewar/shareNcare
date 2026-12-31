"""Unit tests for security utilities."""

import pytest
import time
from app.core.security import (
    generate_connection_code,
    generate_device_code,
    create_session_token,
    decode_session_token,
    generate_turn_credentials,
    CODE_ALPHABET,
)


def test_connection_code_length():
    code = generate_connection_code(6)
    assert len(code) == 6


def test_connection_code_uses_safe_alphabet():
    for _ in range(100):
        code = generate_connection_code(6)
        for ch in code:
            assert ch in CODE_ALPHABET
            assert ch not in "0O1IL"


def test_device_code_is_9_digits():
    code = generate_device_code()
    assert len(code) == 9
    assert code.isdigit()
    assert code[0] != "0"


def test_session_token_round_trip():
    token = create_session_token("sess-1", "host-1", "ctrl-1")
    payload = decode_session_token(token)
    assert payload["sub"] == "sess-1"
    assert payload["host"] == "host-1"
    assert payload["ctrl"] == "ctrl-1"
    assert payload["type"] == "session"


def test_expired_session_token_raises():
    import jwt
    from datetime import datetime, timedelta, timezone
    from app.core.config import settings

    expired_payload = {
        "sub": "sess-x",
        "host": "h",
        "ctrl": "c",
        "exp": datetime.now(timezone.utc) - timedelta(seconds=1),
        "iat": datetime.now(timezone.utc) - timedelta(minutes=5),
        "type": "session",
    }
    token = jwt.encode(expired_payload, settings.secret_key, algorithm=settings.jwt_algorithm)

    with pytest.raises(Exception):
        decode_session_token(token)


def test_turn_credentials_contain_username_and_credential():
    creds = generate_turn_credentials("device-123")
    assert "username" in creds
    assert "credential" in creds
    assert len(creds["urls"]) >= 1
    # Username format: <timestamp>:<device_id>
    parts = creds["username"].split(":")
    assert len(parts) == 2
    assert int(parts[0]) > time.time()  # expiry is in the future


def test_unique_connection_codes():
    codes = {generate_connection_code(6) for _ in range(500)}
    # With 6 chars from ~30-char alphabet (30^6 ≈ 729M), collisions in 500 are vanishingly rare
    assert len(codes) == 500


def test_unique_device_codes():
    codes = {generate_device_code() for _ in range(200)}
    assert len(codes) == 200
