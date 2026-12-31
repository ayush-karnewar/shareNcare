"""Pytest configuration — async support."""

import pytest


@pytest.fixture(scope="session")
def anyio_backend():
    return "asyncio"
