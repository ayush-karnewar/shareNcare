"""Unit tests for connection code schema logic."""

import pytest
from app.models.schemas import ValidateCodeRequest, ConnectRequest


def test_validate_code_request_accepts_valid_code():
    req = ValidateCodeRequest(code="A3X7K2")
    assert req.code == "A3X7K2"


def test_connect_request_uppercases_code():
    req = ConnectRequest(
        code="a3x7k2",
        controller_device_id="device-uuid",
        controller_nickname="Bob"
    )
    assert req.code == "A3X7K2"


def test_connect_request_rejects_too_long_code():
    with pytest.raises(Exception):
        ConnectRequest(
            code="TOOLONGCODE",
            controller_device_id="device-uuid",
            controller_nickname="Bob"
        )


def test_connect_request_rejects_too_short_code():
    with pytest.raises(Exception):
        ConnectRequest(
            code="AB",
            controller_device_id="device-uuid",
            controller_nickname="Bob"
        )
