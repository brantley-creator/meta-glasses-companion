from __future__ import annotations

import os
from dataclasses import dataclass

from dotenv import load_dotenv


@dataclass(frozen=True)
class Settings:
    token: str
    host: str
    port: int
    harness_kind: str
    harness_base_url: str
    harness_api_key: str
    harness_model: str
    stt_base_url: str
    stt_api_key: str
    stt_model: str
    tts_base_url: str
    tts_api_key: str
    tts_model: str
    tts_voice: str
    silence_ms: int = 900
    min_speech_ms: int = 400
    energy_threshold: int = 400


def load_settings() -> Settings:
    load_dotenv()
    token = os.getenv("GLASSES_ADAPTER_TOKEN", "").strip()
    if not token:
        raise SystemExit("GLASSES_ADAPTER_TOKEN is required. Copy adapters/.env.example to adapters/.env")
    return Settings(
        token=token,
        host=os.getenv("GLASSES_ADAPTER_HOST", "127.0.0.1").strip() or "127.0.0.1",
        port=int(os.getenv("GLASSES_ADAPTER_PORT", "7443")),
        harness_kind=os.getenv("HARNESS_KIND", "openai").strip().lower() or "openai",
        harness_base_url=os.getenv("HARNESS_BASE_URL", "http://127.0.0.1:18789/v1").rstrip("/"),
        harness_api_key=os.getenv("HARNESS_API_KEY", "").strip(),
        harness_model=os.getenv("HARNESS_MODEL", "").strip(),
        stt_base_url=os.getenv("STT_BASE_URL", "https://api.openai.com/v1").rstrip("/"),
        stt_api_key=os.getenv("STT_API_KEY", os.getenv("OPENAI_API_KEY", "")).strip(),
        stt_model=os.getenv("STT_MODEL", "whisper-1").strip() or "whisper-1",
        tts_base_url=os.getenv("TTS_BASE_URL", os.getenv("STT_BASE_URL", "https://api.openai.com/v1")).rstrip("/"),
        tts_api_key=os.getenv("TTS_API_KEY", os.getenv("STT_API_KEY", os.getenv("OPENAI_API_KEY", ""))).strip(),
        tts_model=os.getenv("TTS_MODEL", "tts-1").strip() or "tts-1",
        tts_voice=os.getenv("TTS_VOICE", "alloy").strip() or "alloy",
    )
