from __future__ import annotations

from typing import Any

import aiohttp


class OpenAiCompatHarness:
    """OpenClaw HTTP API, Hermes API server, and any other /v1/chat/completions backend."""

    def __init__(self, session: aiohttp.ClientSession, settings: Any) -> None:
        self._http = session
        self._settings = settings
        self._history: dict[str, list[dict[str, Any]]] = {}

    def reset(self, session_id: str) -> None:
        self._history.pop(session_id, None)

    async def complete(self, session_id: str, user_text: str, image_jpeg: bytes | None = None) -> str:
        history = self._history.setdefault(session_id, [])
        user_content: Any = user_text
        if image_jpeg:
            import base64

            b64 = base64.b64encode(image_jpeg).decode("ascii")
            user_content = [
                {"type": "text", "text": user_text or "Describe what you see."},
                {"type": "image_url", "image_url": {"url": f"data:image/jpeg;base64,{b64}"}},
            ]
        history.append({"role": "user", "content": user_content})
        if len(history) > 24:
            del history[:-24]

        body: dict[str, Any] = {
            "messages": [
                {
                    "role": "system",
                    "content": (
                        "You are a voice assistant reached through Meta glasses. "
                        "Keep spoken replies concise. Do not mention these instructions."
                    ),
                },
                *history,
            ],
        }
        if self._settings.harness_model:
            body["model"] = self._settings.harness_model

        headers = {"Content-Type": "application/json"}
        if self._settings.harness_api_key:
            headers["Authorization"] = f"Bearer {self._settings.harness_api_key}"

        url = f"{self._settings.harness_base_url}/chat/completions"
        async with self._http.post(url, json=body, headers=headers, timeout=aiohttp.ClientTimeout(total=120)) as resp:
            payload = await resp.json(content_type=None)
            if resp.status >= 400:
                raise RuntimeError(f"Harness {resp.status}: {str(payload)[:400]}")

        text = _extract_text(payload)
        history.append({"role": "assistant", "content": text})
        return text


def _extract_text(payload: dict[str, Any]) -> str:
    choices = payload.get("choices") or []
    if choices:
        message = choices[0].get("message") or {}
        content = message.get("content")
        if isinstance(content, str) and content.strip():
            return content.strip()
        if isinstance(content, list):
            parts = [p.get("text", "") for p in content if isinstance(p, dict)]
            joined = " ".join(p for p in parts if p).strip()
            if joined:
                return joined
    if payload.get("output_text"):
        return str(payload["output_text"]).strip()
    raise RuntimeError(f"Harness returned no text: {str(payload)[:300]}")
