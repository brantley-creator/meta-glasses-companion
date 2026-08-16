from __future__ import annotations

import pytest

from glasses_adapter.config import load_settings


def _base_env(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.setenv("GLASSES_ADAPTER_TOKEN", "phone-token")
    monkeypatch.setenv("GLASSES_ADAPTER_HOST", "127.0.0.1")
    monkeypatch.setenv("GLASSES_ADAPTER_PORT", "7443")
    monkeypatch.setenv("STT_API_KEY", "sk-stt")
    monkeypatch.setenv("TTS_API_KEY", "sk-tts")
    monkeypatch.setenv("HARNESS_KIND", "openai")
    monkeypatch.setenv("HARNESS_BASE_URL", "http://127.0.0.1:9/v1")
    monkeypatch.delenv("OPENAI_API_KEY", raising=False)
    monkeypatch.delenv("TTS_MODEL", raising=False)
    monkeypatch.delenv("STT_MODEL", raising=False)
    monkeypatch.delenv("SEND_TASK_FRAMES", raising=False)
    monkeypatch.delenv("HESITATION_MS", raising=False)
    monkeypatch.delenv("VAD_SILENCE_MS", raising=False)
    monkeypatch.delenv("HARNESS_TIMEOUT_S", raising=False)


def test_openai_mode_loads(monkeypatch: pytest.MonkeyPatch) -> None:
    _base_env(monkeypatch)
    settings = load_settings()
    assert settings.harness_kind == "openai"
    assert settings.host == "127.0.0.1"
    assert settings.port == 7443
    assert settings.tts_model == "gpt-4o-mini-tts"
    assert settings.stt_model == "gpt-transcribe"
    assert settings.hesitation_ms == 800
    assert settings.silence_ms == 450
    assert settings.send_task_frames is False
    assert settings.harness_timeout_s == 300


def test_refuses_without_phone_token(monkeypatch: pytest.MonkeyPatch) -> None:
    _base_env(monkeypatch)
    monkeypatch.setenv("GLASSES_ADAPTER_TOKEN", "")
    with pytest.raises(SystemExit, match="GLASSES_ADAPTER_TOKEN"):
        load_settings()


def test_refuses_without_stt_key(monkeypatch: pytest.MonkeyPatch) -> None:
    _base_env(monkeypatch)
    monkeypatch.setenv("STT_API_KEY", "")
    with pytest.raises(SystemExit, match="STT_API_KEY"):
        load_settings()


def test_empty_tts_key_falls_back_to_stt(monkeypatch: pytest.MonkeyPatch) -> None:
    _base_env(monkeypatch)
    monkeypatch.setenv("TTS_API_KEY", "")
    settings = load_settings()
    assert settings.tts_api_key == "sk-stt"


def test_echo_mode_still_needs_speech_keys(monkeypatch: pytest.MonkeyPatch) -> None:
    _base_env(monkeypatch)
    monkeypatch.setenv("HARNESS_KIND", "echo")
    settings = load_settings()
    assert settings.harness_kind == "echo"
    assert settings.stt_api_key == "sk-stt"


def test_openai_requires_harness_url(monkeypatch: pytest.MonkeyPatch) -> None:
    _base_env(monkeypatch)
    monkeypatch.setenv("HARNESS_BASE_URL", "")
    with pytest.raises(SystemExit, match="HARNESS_BASE_URL"):
        load_settings()


def test_echo_allows_empty_harness_url(monkeypatch: pytest.MonkeyPatch) -> None:
    _base_env(monkeypatch)
    monkeypatch.setenv("HARNESS_KIND", "echo")
    monkeypatch.setenv("HARNESS_BASE_URL", "")
    settings = load_settings()
    assert settings.harness_base_url == ""


def test_rejects_unknown_harness_kind(monkeypatch: pytest.MonkeyPatch) -> None:
    _base_env(monkeypatch)
    monkeypatch.setenv("HARNESS_KIND", "not-a-kind")
    with pytest.raises(SystemExit, match="HARNESS_KIND"):
        load_settings()
