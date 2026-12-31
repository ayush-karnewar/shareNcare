"""
JWT creation/validation and TURN credential generation.
Uses HMAC-SHA256 for session tokens.
TURN credentials use time-limited HMAC as per RFC 8489.
"""

import hashlib
import hmac
import base64
import time
import secrets
import string
from datetime import datetime, timedelta, timezone
from typing import Optional

import jwt
from fastapi import HTTPException, status

from app.core.config import settings


# ---------------------------------------------------------------------------
# JWT helpers
# ---------------------------------------------------------------------------

def create_session_token(
    session_id: str,
    host_device_id: str,
    ctrl_device_id: str,
) -> str:
    expire = datetime.now(timezone.utc) + timedelta(
        minutes=settings.jwt_session_expire_minutes
    )
    payload = {
        "sub": session_id,
        "host": host_device_id,
        "ctrl": ctrl_device_id,
        "exp": expire,
        "iat": datetime.now(timezone.utc),
        "type": "session",
    }
    return jwt.encode(payload, settings.secret_key, algorithm=settings.jwt_algorithm)


def decode_session_token(token: str) -> dict:
    try:
        payload = jwt.decode(
            token,
            settings.secret_key,
            algorithms=[settings.jwt_algorithm],
        )
        if payload.get("type") != "session":
            raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED,
                                detail="Invalid token type")
        return payload
    except jwt.ExpiredSignatureError:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED,
                            detail="Session token expired")
    except jwt.InvalidTokenError:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED,
                            detail="Invalid session token")


def create_device_token(device_id: str) -> str:
    """Short-lived device registration token used for code generation."""
    expire = datetime.now(timezone.utc) + timedelta(hours=24)
    payload = {
        "sub": device_id,
        "exp": expire,
        "iat": datetime.now(timezone.utc),
        "type": "device",
    }
    return jwt.encode(payload, settings.secret_key, algorithm=settings.jwt_algorithm)


def decode_device_token(token: str) -> str:
    """Returns device_id from token or raises 401."""
    try:
        payload = jwt.decode(
            token,
            settings.secret_key,
            algorithms=[settings.jwt_algorithm],
        )
        if payload.get("type") != "device":
            raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED,
                                detail="Invalid token type")
        return payload["sub"]
    except jwt.InvalidTokenError:
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED,
                            detail="Invalid device token")


# ---------------------------------------------------------------------------
# Connection code generation
# ---------------------------------------------------------------------------

CODE_ALPHABET = string.ascii_uppercase + string.digits
# Remove easily confused characters
CODE_ALPHABET = CODE_ALPHABET.translate(str.maketrans("", "", "0O1IL"))


def generate_connection_code(length: int = 6) -> str:
    return "".join(secrets.choice(CODE_ALPHABET) for _ in range(length))


def generate_device_code() -> str:
    """9-digit numeric device ID."""
    # Ensure it doesn't start with 0
    first = secrets.choice("123456789")
    rest = "".join(secrets.choice(string.digits) for _ in range(8))
    return first + rest


# ---------------------------------------------------------------------------
# TURN credential generation (time-limited HMAC per coturn spec)
# ---------------------------------------------------------------------------

def generate_turn_credentials(device_id: str) -> dict:
    """
    Generates temporary TURN credentials using the coturn REST API method.
    username = "<timestamp>:<user_id>"
    password = HMAC-SHA1(secret, username) base64-encoded
    """
    expiry = int(time.time()) + settings.turn_credential_ttl
    username = f"{expiry}:{device_id}"
    password = base64.b64encode(
        hmac.new(
            settings.turn_secret.encode("utf-8"),
            username.encode("utf-8"),
            hashlib.sha1,
        ).digest()
    ).decode("utf-8")

    urls = [settings.turn_server_url, settings.turn_server_tls_url]

    return {
        "urls": urls,
        "username": username,
        "credential": password,
    }


# ---------------------------------------------------------------------------
# Token extraction helper
# ---------------------------------------------------------------------------

def extract_bearer_token(authorization: str) -> str:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Missing or malformed Authorization header",
        )
    return authorization[7:]
