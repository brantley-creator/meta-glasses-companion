from __future__ import annotations

import io
import wave

try:
    import audioop
except ImportError:  # Python 3.13+
    import audioop_lts as audioop  # type: ignore[no-redef]


SAMPLE_RATE = 16_000
SAMPLE_WIDTH = 2
CHANNELS = 1
CHUNK_MS = 200
# 150 ms at 16 kHz s16le = 4800 bytes. 4800 % 3 == 0, so each chunk's
# base64 has no padding. Safer if a client concatenates base64 then decodes.
WIRE_CHUNK_BYTES = 4_800


def pcm_to_wav(pcm: bytes, sample_rate: int = SAMPLE_RATE) -> bytes:
    buf = io.BytesIO()
    with wave.open(buf, "wb") as wav:
        wav.setnchannels(CHANNELS)
        wav.setsampwidth(SAMPLE_WIDTH)
        wav.setframerate(sample_rate)
        wav.writeframes(pcm)
    return buf.getvalue()


def downsample_pcm(pcm: bytes, src_rate: int, dst_rate: int = SAMPLE_RATE) -> bytes:
    if src_rate == dst_rate:
        return pcm
    converted, _ = audioop.ratecv(pcm, SAMPLE_WIDTH, CHANNELS, src_rate, dst_rate, None)
    return converted


def chunk_pcm(pcm: bytes, sample_rate: int = SAMPLE_RATE, chunk_ms: int = CHUNK_MS) -> list[bytes]:
    bytes_per_chunk = sample_rate * SAMPLE_WIDTH * chunk_ms // 1000
    if bytes_per_chunk <= 0:
        return [pcm] if pcm else []
    return [pcm[i : i + bytes_per_chunk] for i in range(0, len(pcm), bytes_per_chunk)]


def chunk_pcm_for_wire(pcm: bytes, chunk_bytes: int = WIRE_CHUNK_BYTES) -> list[bytes]:
    """Split TTS into small frames whose base64 is padding-free."""
    if not pcm:
        return []
    pad = (6 - len(pcm) % 6) % 6
    if pad:
        pcm = pcm + b"\x00" * pad
    size = max(chunk_bytes - (chunk_bytes % 6), 6)
    return [pcm[i : i + size] for i in range(0, len(pcm), size)]


def rms(pcm: bytes) -> int:
    if len(pcm) < SAMPLE_WIDTH:
        return 0
    return audioop.rms(pcm, SAMPLE_WIDTH)


def wav_pcm_rate(wav_bytes: bytes) -> tuple[bytes, int]:
    with wave.open(io.BytesIO(wav_bytes), "rb") as wav:
        rate = wav.getframerate()
        width = wav.getsampwidth()
        channels = wav.getnchannels()
        frames = wav.readframes(wav.getnframes())
    if channels == 2:
        frames = audioop.tomono(frames, width, 0.5, 0.5)
    if width != SAMPLE_WIDTH:
        frames = audioop.lin2lin(frames, width, SAMPLE_WIDTH)
    return frames, rate
