"""
Pydantic v2 request/response schemas — mirrors API_CONTRACTS.md.
"""

import uuid
from datetime import datetime
from typing import Optional
from pydantic import BaseModel, Field, field_validator


# ---------------------------------------------------------------------------
# Devices
# ---------------------------------------------------------------------------

class RegisterDeviceRequest(BaseModel):
    device_fingerprint: str = Field(..., min_length=10, max_length=100)
    nickname: str = Field("My Device", min_length=1, max_length=64)


class RegisterDeviceResponse(BaseModel):
    device_code: str
    device_id: str
    created: bool


# ---------------------------------------------------------------------------
# Connection Codes
# ---------------------------------------------------------------------------

class GenerateCodeRequest(BaseModel):
    device_id: str


class GenerateCodeResponse(BaseModel):
    code: str
    expires_at: datetime
    ttl_seconds: int


class ValidateCodeRequest(BaseModel):
    code: str = Field(..., min_length=4, max_length=8)


class ValidateCodeResponse(BaseModel):
    valid: bool
    host_nickname: Optional[str] = None


# ---------------------------------------------------------------------------
# Connection Requests
# ---------------------------------------------------------------------------

class ConnectRequest(BaseModel):
    code: str = Field(..., min_length=4, max_length=8)
    controller_device_id: str
    controller_nickname: str = Field("Unknown", max_length=64)

    @field_validator("code")
    @classmethod
    def code_uppercase(cls, v: str) -> str:
        return v.upper()


class ConnectRequestResponse(BaseModel):
    request_id: str
    status: str


class PermissionsSchema(BaseModel):
    view: bool = True
    touch: bool = False
    text_input: bool = False
    navigation: bool = False
    clipboard: bool = False
    app_access: bool = False


class DurationSchema(BaseModel):
    type: str = "minutes"   # minutes | custom | unlimited
    value: int = 15


class ConnectRespondRequest(BaseModel):
    request_id: str
    accept: bool
    permissions: Optional[PermissionsSchema] = None
    duration: Optional[DurationSchema] = None


class TurnCredentialsSchema(BaseModel):
    urls: list[str]
    username: str
    credential: str


class ConnectRespondResponse(BaseModel):
    session_id: Optional[str] = None
    session_token: Optional[str] = None
    turn_credentials: Optional[TurnCredentialsSchema] = None


# ---------------------------------------------------------------------------
# Sessions
# ---------------------------------------------------------------------------

class SessionResponse(BaseModel):
    session_id: str
    state: str
    started_at: Optional[datetime] = None
    ended_at: Optional[datetime] = None


class UpdatePermissionsRequest(BaseModel):
    permissions: PermissionsSchema


class UpdateDurationRequest(BaseModel):
    new_duration: DurationSchema


# ---------------------------------------------------------------------------
# Health
# ---------------------------------------------------------------------------

class HealthResponse(BaseModel):
    status: str
    version: str
    db: str


# ---------------------------------------------------------------------------
# Errors
# ---------------------------------------------------------------------------

class ApiError(BaseModel):
    error: str
    message: str
    retry_after: Optional[int] = None
