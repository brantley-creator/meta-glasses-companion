from __future__ import annotations

import struct

from glasses_adapter.audio_util import (
    SAMPLE_RATE,
    chunk_pcm,
    chunk_pcm_for_wire,
    downsample_pcm,
    pcm_to_wav,
    rms,
)


def _pcm(samples: list[int]) -> bytes:
    return struct.pack(f"<{len(samples)}h", *samples)


def test_rms_silence_is_zero() -> None:
    assert rms(_pcm([0] * 160)) == 0


def test_rms_loud_signal() -> None:
    assert rms(_pcm([10_000] * 160)) > 400


def test_pcm_to_wav_has_riff_header() -> None:
    wav = pcm_to_wav(_pcm([0] * 160), SAMPLE_RATE)
    assert wav[:4] == b"RIFF"
    assert b"WAVE" in wav[:16]


def test_downsample_24k_to_16k_length() -> None:
    src_rate = 24_000
    duration_s = 0.2
    samples = int(src_rate * duration_s)
    pcm_24k = _pcm([1000] * samples)
    pcm_16k = downsample_pcm(pcm_24k, src_rate, SAMPLE_RATE)
    expected = int(SAMPLE_RATE * duration_s) * 2
    assert abs(len(pcm_16k) - expected) <= 4


def test_wire_chunks_survive_companion_base64_join() -> None:
    import base64

    pcm = _pcm([1_000] * (SAMPLE_RATE * 2))
    chunks = chunk_pcm_for_wire(pcm)
    assert len(chunks) > 1
    joined = "".join(base64.b64encode(c).decode("ascii") for c in chunks)
    decoded = base64.b64decode(joined)
    assert decoded[: len(pcm)] == pcm


def test_chunk_pcm_splits_on_200ms() -> None:
    samples = SAMPLE_RATE
    pcm = _pcm([0] * samples)
    chunks = chunk_pcm(pcm)
    assert len(chunks) == 5
    assert all(len(c) == SAMPLE_RATE * 2 * 200 // 1000 for c in chunks)
