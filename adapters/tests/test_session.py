from __future__ import annotations

import base64
import json
import struct

import pytest

from glasses_adapter.audio_util import SAMPLE_RATE
from glasses_adapter.config import Settings
from glasses_adapter.harness import AUTH_ERROR_SPEECH, HarnessAuthError
from glasses_adapter.session import GlassesSession
from glasses_adapter.turns import VoiceState


def _settings(kind: str = "openai") -> Settings:
    return Settings(
        token="phone-token",
        host="127.0.0.1",
        port=7443,
        harness_kind=kind,
        harness_base_url="http://127.0.0.1:18789/v1",
        harness_api_key="hk",
        harness_model="",
        stt_base_url="https://api.openai.com/v1",
        stt_api_key="sk-stt",
        stt_model="whisper-1",
        tts_base_url="https://api.openai.com/v1",
        tts_api_key="sk-tts",
        tts_model="tts-1",
        tts_voice="alloy",
        hesitation_ms=50,
        silence_ms=200,
        min_speech_ms=400,
        energy_threshold=400,
    )


class _FakeWs:
    def __init__(self) -> None:
        self.sent: list[dict] = []

    async def send(self, raw: str) -> None:
        self.sent.append(json.loads(raw))


class _FakeSpeech:
    def __init__(self, transcript: str = "hello") -> None:
        self.transcript = transcript
        self.spoken: list[str] = []

    async def transcribe(self, pcm: bytes, sample_rate: int) -> str:
        return self.transcript

    async def synthesize(self, text: str) -> bytes:
        self.spoken.append(text)
        return b"\x00\x00" * 160


class _FakeHarness:
    def __init__(self, reply: str = "Hi **there**", error: Exception | None = None) -> None:
        self.reply = reply
        self.error = error
        self.messages: list[str] = []

    def reset(self, session_id: str) -> None:
        return None

    async def complete(self, session_id: str, user_text: str, image_jpeg: bytes | None = None) -> str:
        self.messages.append(user_text)
        if self.error:
            raise self.error
        return self.reply


def _types(ws: _FakeWs) -> list[str]:
    out: list[str] = []
    for frame in ws.sent:
        if frame.get("type") == "command":
            out.append(f"command:{frame.get('action')}")
        else:
            out.append(str(frame.get("type")))
    return out


@pytest.mark.asyncio
async def test_session_ready_and_ignores_video() -> None:
    ws = _FakeWs()
    session = GlassesSession(ws, _settings("echo"), _FakeSpeech(), None)
    await session.handle({"type": "session_start", "sessionId": "s1"})
    await session.handle({"type": "video_frame", "data": "yyyy"})
    assert ws.sent == [{"type": "command", "action": "session_ready"}]


@pytest.mark.asyncio
async def test_echo_turn_skips_harness() -> None:
    ws = _FakeWs()
    speech = _FakeSpeech("hello")
    harness = _FakeHarness()
    session = GlassesSession(ws, _settings("echo"), speech, harness)  # type: ignore[arg-type]
    session.session_id = "s1"
    session.generation = 1
    await session._run_turn(b"\x00\x00", 1)
    assert harness.messages == []
    assert "command:task_start" not in _types(ws)
    assert _types(ws)[:2] == ["transcript_update", "turn_start"]
    assert _types(ws)[-1] == "turn_end"
    assert speech.spoken == ["hello"]


@pytest.mark.asyncio
async def test_harness_turn_skips_task_frames_and_strips_markdown() -> None:
    ws = _FakeWs()
    speech = _FakeSpeech("hello")
    harness = _FakeHarness("Hi **there**")
    session = GlassesSession(ws, _settings("openai"), speech, harness)  # type: ignore[arg-type]
    session.session_id = "s1"
    session.generation = 1
    await session._run_turn(b"\x00\x00", 1)
    assert harness.messages == ["hello"]
    assert _types(ws) == [
        "transcript_update",
        "turn_start",
        "audio_chunk",
        "turn_end",
    ]
    assert "command:task_start" not in _types(ws)
    assert speech.spoken == ["Hi there"]
    assert ws.sent[-1]["transcript"] == "Hi there"


@pytest.mark.asyncio
async def test_harness_auth_error_speaks_and_ends_turn() -> None:
    ws = _FakeWs()
    speech = _FakeSpeech("hello")
    harness = _FakeHarness(error=HarnessAuthError(AUTH_ERROR_SPEECH))
    session = GlassesSession(ws, _settings("openai"), speech, harness)  # type: ignore[arg-type]
    session.session_id = "s1"
    session.generation = 1
    await session._run_turn(b"\x00\x00", 1)
    assert speech.spoken == [AUTH_ERROR_SPEECH]
    assert _types(ws)[-1] == "turn_end"
    assert "command:task_start" not in _types(ws)


@pytest.mark.asyncio
async def test_optional_task_frames_always_end_on_cancel() -> None:
    import asyncio

    class _SlowHarness(_FakeHarness):
        async def complete(self, session_id: str, user_text: str, image_jpeg: bytes | None = None) -> str:
            self.messages.append(user_text)
            await asyncio.sleep(30)
            return self.reply

    ws = _FakeWs()
    settings = _settings("openai")
    object.__setattr__(settings, "send_task_frames", True)
    session = GlassesSession(ws, settings, _FakeSpeech("hello"), _SlowHarness())  # type: ignore[arg-type]
    session.session_id = "s1"
    session.generation = 1
    session.turn_task = asyncio.create_task(session._run_turn(b"\x00\x00", 1))
    await asyncio.sleep(0.05)
    await session.cancel_turn()
    assert "command:task_start" in _types(ws)
    assert "command:task_end" in _types(ws)
    assert _types(ws).count("command:task_end") == 1


def _pcm(ms: int, amplitude: int) -> bytes:
    n = SAMPLE_RATE * ms // 1000
    return struct.pack(f"<{n}h", *([amplitude] * n))


def _audio_msg(pcm: bytes) -> dict:
    return {
        "type": "audio_chunk",
        "payload": base64.b64encode(pcm).decode("ascii"),
        "sampleRate": SAMPLE_RATE,
    }


@pytest.mark.asyncio
async def test_hesitation_delays_harness_until_turn_final() -> None:
    import asyncio

    ws = _FakeWs()
    speech = _FakeSpeech("hello")
    harness = _FakeHarness("ok")
    session = GlassesSession(ws, _settings("openai"), speech, harness)  # type: ignore[arg-type]
    await session.handle(_audio_msg(_pcm(400, 8_000)))
    await session.handle(_audio_msg(_pcm(200, 0)))
    assert session.turns.state == VoiceState.POSSIBLY_DONE
    assert harness.messages == []
    await asyncio.sleep(0.02)
    assert harness.messages == []
    await asyncio.sleep(0.08)
    assert harness.messages == ["hello"]
    assert _types(ws)[-1] == "turn_end"


@pytest.mark.asyncio
async def test_speech_during_hesitation_does_not_call_harness() -> None:
    import asyncio

    ws = _FakeWs()
    harness = _FakeHarness("ok")
    session = GlassesSession(ws, _settings("openai"), _FakeSpeech("hello"), harness)  # type: ignore[arg-type]
    await session.handle(_audio_msg(_pcm(400, 8_000)))
    await session.handle(_audio_msg(_pcm(200, 0)))
    assert session.turns.state == VoiceState.POSSIBLY_DONE
    await session.handle(_audio_msg(_pcm(100, 8_000)))
    assert session.turns.state == VoiceState.LISTENING
    await asyncio.sleep(0.08)
    assert harness.messages == []
