from __future__ import annotations

import struct

from glasses_adapter.audio_util import SAMPLE_RATE
from glasses_adapter.vad import EnergyVad


def _pcm(ms: int, amplitude: int) -> bytes:
    n = SAMPLE_RATE * ms // 1000
    return struct.pack(f"<{n}h", *([amplitude] * n))


def test_silence_never_triggers() -> None:
    vad = EnergyVad(threshold=400, min_speech_ms=400, silence_ms=900)
    assert vad.feed(_pcm(500, 0)) is None
    assert vad.feed(_pcm(500, 0)) is None


def test_speech_then_silence_returns_utterance() -> None:
    vad = EnergyVad(threshold=400, min_speech_ms=400, silence_ms=200)
    assert vad.feed(_pcm(400, 8_000)) is None
    utterance = vad.feed(_pcm(200, 0))
    assert utterance is not None
    assert len(utterance) >= SAMPLE_RATE * 2 * 400 // 1000


def test_short_blip_does_not_trigger() -> None:
    vad = EnergyVad(threshold=400, min_speech_ms=400, silence_ms=200)
    assert vad.feed(_pcm(100, 8_000)) is None
    assert vad.feed(_pcm(200, 0)) is None


def test_reset_clears_in_progress_speech() -> None:
    vad = EnergyVad(threshold=400, min_speech_ms=400, silence_ms=200)
    vad.feed(_pcm(400, 8_000))
    vad.reset()
    assert vad.feed(_pcm(200, 0)) is None
