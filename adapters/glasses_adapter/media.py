from __future__ import annotations

import logging
from typing import Any

import aiohttp

from .audio_util import downsample_pcm, pcm_to_wav

log = logging.getLogger("glasses_adapter.media")


class MediaClient:
    def __init__(self, session: aiohttp.ClientSession, settings: Any) -> None:
        self._http = session
        self._settings = settings

    async def transcribe(self, pcm: bytes, sample_rate: int) -> str:
        wav = pcm_to_wav(pcm, sample_rate)
        form = aiohttp.FormData()
        form.add_field("model", self._settings.stt_model)
        form.add_field("file", wav, filename="speech.wav", content_type="audio/wav")
        headers = _auth_header(self._settings.stt_api_key)
        url = f"{self._settings.stt_base_url}/audio/transcriptions"
        async with self._http.post(url, data=form, headers=headers, timeout=aiohttp.ClientTimeout(total=60)) as resp:
            body = await resp.text()
            if resp.status >= 400:
                raise RuntimeError(f"STT {resp.status}: {body[:300]}")
            data = await resp.json(content_type=None)
        return str(data.get("text") or "").strip()

    async def synthesize(self, text: str) -> bytes:
        payload = {
            "model": self._settings.tts_model,
            "voice": self._settings.tts_voice,
            "input": text,
            "response_format": "pcm",
        }
        headers = {
            **_auth_header(self._settings.tts_api_key),
            "Content-Type": "application/json",
        }
        url = f"{self._settings.tts_base_url}/audio/speech"
        async with self._http.post(url, json=payload, headers=headers, timeout=aiohttp.ClientTimeout(total=60)) as resp:
            raw = await resp.read()
            if resp.status >= 400:
                raise RuntimeError(f"TTS {resp.status}: {raw[:300]!r}")
        # OpenAI PCM TTS is 24 kHz s16le mono.
        return downsample_pcm(raw, 24_000, 16_000)


def _auth_header(key: str) -> dict[str, str]:
    if not key:
        return {}
    return {"Authorization": f"Bearer {key}"}
