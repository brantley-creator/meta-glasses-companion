from __future__ import annotations

from typing import Protocol

import aiohttp

from .audio_util import downsample_pcm, pcm_to_wav
from .config import Settings


class SpeechProvider(Protocol):
    async def transcribe(self, pcm: bytes, sample_rate: int) -> str: ...

    async def synthesize(self, text: str) -> bytes: ...


class MediaClient:
    """OpenAI-compatible STT/TTS. Point STT_BASE_URL / TTS_BASE_URL at a local server if you want."""

    def __init__(self, session: aiohttp.ClientSession, settings: Settings) -> None:
        self._http = session
        self._settings = settings

    async def transcribe(self, pcm: bytes, sample_rate: int) -> str:
        wav = pcm_to_wav(pcm, sample_rate)
        form = aiohttp.FormData()
        form.add_field("model", self._settings.stt_model)
        form.add_field("file", wav, filename="speech.wav", content_type="audio/wav")
        if self._settings.stt_prompt:
            form.add_field("prompt", self._settings.stt_prompt)
        headers = _auth_header(self._settings.stt_api_key)
        url = f"{self._settings.stt_base_url}/audio/transcriptions"
        async with self._http.post(
            url, data=form, headers=headers, timeout=aiohttp.ClientTimeout(total=60)
        ) as resp:
            if resp.status >= 400:
                body = await resp.text()
                raise RuntimeError(f"STT {resp.status}: {body[:300]}")
            data = await resp.json(content_type=None)
        return str(data.get("text") or "").strip()

    async def synthesize(self, text: str) -> bytes:
        payload: dict[str, object] = {
            "model": self._settings.tts_model,
            "voice": self._settings.tts_voice,
            "input": text,
            "response_format": "pcm",
        }
        if self._settings.tts_model.startswith("tts-"):
            payload["speed"] = self._settings.tts_speed
        elif self._settings.tts_instructions:
            payload["instructions"] = self._settings.tts_instructions
        headers = {
            **_auth_header(self._settings.tts_api_key),
            "Content-Type": "application/json",
        }
        url = f"{self._settings.tts_base_url}/audio/speech"
        async with self._http.post(
            url, json=payload, headers=headers, timeout=aiohttp.ClientTimeout(total=60)
        ) as resp:
            raw = await resp.read()
            if resp.status >= 400:
                raise RuntimeError(f"TTS {resp.status}: {raw[:300]!r}")
        # OpenAI PCM TTS is 24 kHz s16le mono.
        return downsample_pcm(raw, 24_000, 16_000)


def _auth_header(key: str) -> dict[str, str]:
    if not key:
        return {}
    return {"Authorization": f"Bearer {key}"}
