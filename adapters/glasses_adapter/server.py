from __future__ import annotations

import asyncio
import base64
import json
import logging
from typing import Any

import aiohttp
import websockets
from websockets.exceptions import ConnectionClosed

from .audio_util import SAMPLE_RATE, chunk_pcm
from .config import Settings
from .harness import OpenAiCompatHarness
from .media import MediaClient
from .vad import EnergyVad

log = logging.getLogger("glasses_adapter")


class GlassesSession:
    def __init__(
        self,
        ws: websockets.WebSocketServerProtocol,
        settings: Settings,
        media: MediaClient,
        harness: OpenAiCompatHarness | None,
    ) -> None:
        self.ws = ws
        self.settings = settings
        self.media = media
        self.harness = harness
        self.session_id = ""
        self.sample_rate = SAMPLE_RATE
        self.vad = EnergyVad(settings.energy_threshold, settings.min_speech_ms, settings.silence_ms)
        self.turn_task: asyncio.Task[None] | None = None
        self.generation = 0
        self.latest_jpeg: bytes | None = None
        self.busy = False

    async def send(self, payload: dict[str, Any]) -> None:
        await self.ws.send(json.dumps(payload))

    async def handle(self, msg: dict[str, Any]) -> None:
        kind = msg.get("type")
        if kind == "session_start":
            self.session_id = str(msg.get("sessionId") or "")
            if self.harness:
                self.harness.reset(self.session_id)
            log.info("session_start %s", self.session_id)
            await self.send({"type": "command", "action": "session_ready"})
            return
        if kind == "audio_chunk":
            if self.busy:
                return
            payload = msg.get("payload") or msg.get("data")
            if not payload:
                return
            self.sample_rate = int(msg.get("sampleRate") or SAMPLE_RATE)
            pcm = base64.b64decode(payload)
            utterance = self.vad.feed(pcm)
            if utterance:
                await self._start_turn(utterance)
            return
        if kind == "interrupt":
            await self._cancel_turn()
            return
        if kind == "session_end":
            await self._cancel_turn()
            self.vad.reset()
            return
        if kind == "image_capture":
            data = msg.get("data")
            if data:
                self.latest_jpeg = base64.b64decode(data)
            return
        if kind == "video_frame":
            return

    async def _start_turn(self, pcm: bytes) -> None:
        await self._cancel_turn()
        self.generation += 1
        gen = self.generation
        self.turn_task = asyncio.create_task(self._run_turn(pcm, gen))

    async def _cancel_turn(self) -> None:
        self.generation += 1
        if self.turn_task and not self.turn_task.done():
            self.turn_task.cancel()
            try:
                await self.turn_task
            except (asyncio.CancelledError, Exception):
                pass
        self.turn_task = None
        self.busy = False

    async def _run_turn(self, pcm: bytes, gen: int) -> None:
        self.busy = True
        try:
            text = await self.media.transcribe(pcm, self.sample_rate)
            if gen != self.generation:
                return
            if not text:
                return
            await self.send({"type": "transcript_update", "transcript": text})
            await self.send({"type": "turn_start", "sessionId": self.session_id})
            if self.settings.harness_kind == "echo" or self.harness is None:
                reply = text
            else:
                image = self.latest_jpeg
                self.latest_jpeg = None
                reply = await self.harness.complete(self.session_id, text, image)
            if gen != self.generation:
                return
            pcm_out = await self.media.synthesize(reply)
            if gen != self.generation:
                return
            for index, chunk in enumerate(chunk_pcm(pcm_out)):
                if gen != self.generation:
                    return
                await self.send(
                    {
                        "type": "audio_chunk",
                        "sessionId": self.session_id,
                        "sequence": index,
                        "encoding": "pcm_16bit",
                        "payload": base64.b64encode(chunk).decode("ascii"),
                    }
                )
            await self.send({"type": "turn_end", "sessionId": self.session_id, "transcript": reply})
        except asyncio.CancelledError:
            raise
        except Exception as exc:
            log.exception("turn failed")
            if gen == self.generation:
                await self.send({"type": "error", "message": str(exc)[:240]})
                await self.send({"type": "turn_end", "sessionId": self.session_id, "transcript": ""})
        finally:
            if gen == self.generation:
                self.busy = False


async def _process_request(path: str, request_headers: Any, token: str):
    import http

    auth = request_headers.get("Authorization", "")
    if auth != f"Bearer {token}":
        log.warning("rejecting connection without a valid Bearer token")
        return http.HTTPStatus.UNAUTHORIZED, [], b"unauthorized\n"
    return None


async def run(settings: Settings) -> None:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    if settings.host in {"0.0.0.0", "::"}:
        log.warning("Binding %s — use Tailscale or a firewall; do not expose this on the public internet", settings.host)

    timeout = aiohttp.ClientTimeout(total=None)
    async with aiohttp.ClientSession(timeout=timeout) as http:
        media = MediaClient(http, settings)
        harness = None if settings.harness_kind == "echo" else OpenAiCompatHarness(http, settings)

        async def handler(ws: websockets.WebSocketServerProtocol) -> None:
            session = GlassesSession(ws, settings, media, harness)
            try:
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
                await session._cancel_turn()

        async def process_request(path: str, request_headers: Any):
            return await _process_request(path, request_headers, settings.token)

        log.info(
            "Glasses adapter listening on ws://%s:%s (harness=%s)",
            settings.host,
            settings.port,
            settings.harness_kind,
        )
        async with websockets.serve(
            handler,
            settings.host,
            settings.port,
            process_request=process_request,
            max_size=8 * 1024 * 1024,
        ):
            await asyncio.Future()
