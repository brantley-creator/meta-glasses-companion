from __future__ import annotations

import http

import pytest

from glasses_adapter.server import _process_request


class _FakeRequest:
    def __init__(self, authorization: str | None) -> None:
        self.headers = {} if authorization is None else {"Authorization": authorization}


class _FakeConnection:
    def respond(self, status: http.HTTPStatus, text: str):
        return status, text


@pytest.mark.asyncio
async def test_rejects_missing_bearer() -> None:
    result = await _process_request(_FakeConnection(), _FakeRequest(None), "secret")
    assert result[0] == http.HTTPStatus.UNAUTHORIZED


@pytest.mark.asyncio
async def test_rejects_wrong_bearer() -> None:
    result = await _process_request(
        _FakeConnection(), _FakeRequest("Bearer nope"), "secret"
    )
    assert result[0] == http.HTTPStatus.UNAUTHORIZED


@pytest.mark.asyncio
async def test_accepts_matching_bearer() -> None:
    result = await _process_request(
        _FakeConnection(), _FakeRequest("Bearer secret"), "secret"
    )
    assert result is None
