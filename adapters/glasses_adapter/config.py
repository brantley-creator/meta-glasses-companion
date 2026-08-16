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
    stt_prompt: str = ""
    tts_instructions: str = ""
    tts_speed: float = 1.0
    send_task_frames: bool = False
    silence_ms: int = 450
    min_speech_ms: int = 400
    energy_threshold: int = 400
    hesitation_ms: int = 800
    harness_timeout_s: int = 300


def load_settings() -> Settings:
    load_dotenv()
    token = os.getenv("GLASSES_ADAPTER_TOKEN", "").strip()
    if not token:
        raise SystemExit(
            "GLASSES_ADAPTER_TOKEN is required. Copy adapters/.env.example to adapters/.env "
            "and set a random token (openssl rand -hex 32)."
        )

    kind = os.getenv("HARNESS_KIND", "openai").strip().lower() or "openai"
    if kind not in {"openclaw", "hermes", "openai", "echo"}:
        raise SystemExit("HARNESS_KIND must be openclaw, hermes, openai, or echo.")

    stt_api_key = os.getenv("STT_API_KEY", os.getenv("OPENAI_API_KEY", "")).strip()
    tts_api_key = os.getenv("TTS_API_KEY", "").strip() or stt_api_key
    if not stt_api_key:
        raise SystemExit("STT_API_KEY is required (or set OPENAI_API_KEY).")
    if not tts_api_key:
        raise SystemExit("TTS_API_KEY is required (or set STT_API_KEY as fallback).")

    harness_base_url = os.getenv("HARNESS_BASE_URL", "").strip().rstrip("/")
    if kind != "echo" and not harness_base_url:
        raise SystemExit("HARNESS_BASE_URL is required unless HARNESS_KIND=echo.")

    return Settings(
        token=token,
        host=os.getenv("GLASSES_ADAPTER_HOST", "127.0.0.1").strip() or "127.0.0.1",
        port=int(os.getenv("GLASSES_ADAPTER_PORT", "7443")),
        harness_kind=kind,
        harness_base_url=harness_base_url,
        harness_api_key=os.getenv("HARNESS_API_KEY", "").strip(),
        harness_model=os.getenv("HARNESS_MODEL", "").strip(),
        stt_base_url=os.getenv("STT_BASE_URL", "https://api.openai.com/v1").rstrip("/"),
        stt_api_key=stt_api_key,
        stt_model=os.getenv("STT_MODEL", "gpt-transcribe").strip() or "gpt-transcribe",
        stt_prompt=os.getenv(
            "STT_PROMPT",
            "Voice assistant reached through Meta glasses.",
        ).strip(),
        tts_base_url=os.getenv("TTS_BASE_URL", os.getenv("STT_BASE_URL", "https://api.openai.com/v1")).rstrip("/"),
        tts_api_key=tts_api_key,
        tts_model=os.getenv("TTS_MODEL", "gpt-4o-mini-tts").strip() or "gpt-4o-mini-tts",
        tts_voice=os.getenv("TTS_VOICE", "alloy").strip() or "alloy",
        tts_instructions=os.getenv(
            "TTS_INSTRUCTIONS",
            "Speak clearly and concisely as a glasses voice assistant. Natural pace. No stage directions.",
        ).strip(),
        tts_speed=_tts_speed(os.getenv("TTS_SPEED", "1.0")),
        send_task_frames=_truthy(os.getenv("SEND_TASK_FRAMES", "")),
        silence_ms=int(os.getenv("VAD_SILENCE_MS", "450")),
        min_speech_ms=int(os.getenv("VAD_MIN_SPEECH_MS", "400")),
        energy_threshold=int(os.getenv("VAD_ENERGY_THRESHOLD", "400")),
        hesitation_ms=int(os.getenv("HESITATION_MS", "800")),
        harness_timeout_s=int(os.getenv("HARNESS_TIMEOUT_S", "300")),
    )


def _truthy(value: str) -> bool:
    return value.strip().lower() in {"1", "true", "yes", "on"}


def _tts_speed(raw: str) -> float:
    try:
        speed = float(raw.strip() or "1.0")
    except ValueError:
        return 1.0
    return min(4.0, max(0.25, speed))
