"""Unit tests for Pydantic schema validation."""

import pytest
from pydantic import ValidationError
from app.models.schemas import (
    RegisterDeviceRequest,
    PermissionsSchema,
    DurationSchema,
    ConnectRespondRequest,
    UpdatePermissionsRequest,
)


def test_register_device_requires_fingerprint():
    with pytest.raises(ValidationError):
        RegisterDeviceRequest(device_fingerprint="short")  # too short


def test_register_device_accepts_valid_fingerprint():
    r = RegisterDeviceRequest(
        device_fingerprint="a" * 44,
        nickname="Test Phone"
    )
    assert r.nickname == "Test Phone"


def test_permissions_defaults_are_secure():
    p = PermissionsSchema()
    assert p.view is True
    assert p.touch is False
    assert p.text_input is False
    assert p.navigation is False
    assert p.clipboard is False
    assert p.app_access is False


def test_permissions_can_enable_touch():
    p = PermissionsSchema(touch=True, navigation=True)
    assert p.touch is True
    assert p.navigation is True
    assert p.text_input is False   # still off


def test_duration_unlimited_has_zero_value():
    d = DurationSchema(type="unlimited", value=0)
    assert d.type == "unlimited"
    assert d.value == 0


def test_connect_respond_reject_does_not_require_permissions():
    r = ConnectRespondRequest(request_id="req-001", accept=False)
    assert r.permissions is None
    assert r.duration is None


def test_update_permissions_requires_permissions_object():
    with pytest.raises(ValidationError):
        UpdatePermissionsRequest()


def test_update_permissions_accepts_valid():
    r = UpdatePermissionsRequest(permissions=PermissionsSchema(touch=True))
    assert r.permissions.touch is True
