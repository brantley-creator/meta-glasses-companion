from __future__ import annotations

import asyncio
import http
import json
import logging
from logging.handlers import RotatingFileHandler
from pathlib import Path
from typing import Any

import aiohttp
from websockets.asyncio.server import serve
from websockets.exceptions import ConnectionClosed

from .config import Settings
from .harness import OpenAiCompatHarness
from .media import MediaClient
from .session import GlassesSession

log = logging.getLogger("glasses_adapter")

_LOG_FORMAT = "%(asctime)s %(levelname)s %(name)s: %(message)s"


def _configure_logging() -> None:
    root = logging.getLogger()
    if root.handlers:
        return
    root.setLevel(logging.INFO)
    formatter = logging.Formatter(_LOG_FORMAT)
    stream = logging.StreamHandler()
    stream.setFormatter(formatter)
    root.addHandler(stream)
    log_dir = Path("logs")
    log_dir.mkdir(exist_ok=True)
    file_handler = RotatingFileHandler(
        log_dir / "sidecar.log",
        maxBytes=2_000_000,
        backupCount=3,
        encoding="utf-8",
    )
    file_handler.setFormatter(formatter)
    root.addHandler(file_handler)


async def _process_request(connection: Any, request: Any, token: str) -> Any:
    auth = request.headers.get("Authorization", "")
    if auth != f"Bearer {token}":
        log.warning("rejecting connection without a valid Bearer token")
        return connection.respond(http.HTTPStatus.UNAUTHORIZED, "unauthorized\n")
    return None


async def run(settings: Settings) -> None:
    _configure_logging()
    if settings.host in {"0.0.0.0", "::"}:
        log.warning(
            "Binding %s — use Tailscale or a firewall; do not expose this on the public internet",
            settings.host,
        )

    timeout = aiohttp.ClientTimeout(total=None)
    async with aiohttp.ClientSession(timeout=timeout) as http_session:
        speech = MediaClient(http_session, settings)
        harness = None if settings.harness_kind == "echo" else OpenAiCompatHarness(http_session, settings)

        async def handler(ws: Any) -> None:
            session = GlassesSession(ws, settings, speech, harness)
            try:
                # Keep this loop free of STT / harness / TTS awaits so WebSocket
                # pings still get pongs while a long agent turn is in flight.
                async for raw in ws:
                    try:
                        msg = json.loads(raw)
                    except json.JSONDecodeError:
                        continue
                    if not isinstance(msg, dict):
                        continue
                    await session.handle(msg)
            except ConnectionClosed:
                log.info("socket closed session=%s", session.session_id)
            finally:
                await session.cancel_turn()

        async def process_request(connection: Any, request: Any) -> Any:
            return await _process_request(connection, request, settings.token)

        log.info(
            "Glasses adapter listening bind=%s:%s harness=%s",
            settings.host,
            settings.port,
            settings.harness_kind,
        )
        if settings.host in {"0.0.0.0", "::"}:
            log.info(
                "Phone Settings URL is ws://<this-host-tailscale-ip>:%s — do not paste 0.0.0.0",
                settings.port,
            )
        async with serve(
            handler,
            settings.host,
            settings.port,
            process_request=process_request,
            max_size=8 * 1024 * 1024,
            ping_interval=20,
            ping_timeout=None,
        ):
            await asyncio.Future()
