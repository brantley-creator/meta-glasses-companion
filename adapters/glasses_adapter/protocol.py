from __future__ import annotations

import base64
import json
from typing import Any


def session_ready() -> dict[str, Any]:
    return {"type": "command", "action": "session_ready"}


def transcript_update(transcript: str) -> dict[str, Any]:
    return {"type": "transcript_update", "transcript": transcript}


def turn_start(session_id: str = "") -> dict[str, Any]:
    frame: dict[str, Any] = {"type": "turn_start"}
    if session_id:
        frame["sessionId"] = session_id
    return frame


def task_start() -> dict[str, Any]:
    return {"type": "command", "action": "task_start"}


def task_end() -> dict[str, Any]:
    return {"type": "command", "action": "task_end"}


def audio_chunk(session_id: str, sequence: int, pcm: bytes) -> dict[str, Any]:
    return {
        "type": "audio_chunk",
        "sessionId": session_id,
        "sequence": sequence,
        "encoding": "pcm_16bit",
        "payload": base64.b64encode(pcm).decode("ascii"),
    }


def turn_end(session_id: str, transcript: str) -> dict[str, Any]:
    return {"type": "turn_end", "sessionId": session_id, "transcript": transcript}


def error(message: str) -> dict[str, Any]:
    return {"type": "error", "message": message}


def encode(frame: dict[str, Any]) -> str:
    return json.dumps(frame)
