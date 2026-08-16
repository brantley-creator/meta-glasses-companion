from __future__ import annotations

import base64
import json

from glasses_adapter import protocol
from glasses_adapter.audio_util import chunk_pcm


def test_session_ready() -> None:
    assert protocol.session_ready() == {"type": "command", "action": "session_ready"}


def test_transcript_update() -> None:
    assert protocol.transcript_update("hello") == {
        "type": "transcript_update",
        "transcript": "hello",
    }


def test_turn_start_optional_session() -> None:
    assert protocol.turn_start() == {"type": "turn_start"}
    assert protocol.turn_start("abc") == {"type": "turn_start", "sessionId": "abc"}


def test_task_commands() -> None:
    assert protocol.task_start() == {"type": "command", "action": "task_start"}
    assert protocol.task_end() == {"type": "command", "action": "task_end"}


def test_audio_chunk_base64_payload() -> None:
    pcm = b"\x01\x00\x02\x00"
    frame = protocol.audio_chunk("sid", 3, pcm)
    assert frame["type"] == "audio_chunk"
    assert frame["sessionId"] == "sid"
    assert frame["sequence"] == 3
    assert frame["encoding"] == "pcm_16bit"
    assert base64.b64decode(frame["payload"]) == pcm


def test_turn_end() -> None:
    assert protocol.turn_end("sid", "spoken") == {
        "type": "turn_end",
        "sessionId": "sid",
        "transcript": "spoken",
    }


def test_companion_join_of_chunk_base64_is_not_lossless() -> None:
    """Older clients concatenated per-chunk base64 then decoded once."""
    pcm = bytes(range(256)) * 50
    chunks = chunk_pcm(pcm)
    assert len(chunks) >= 2
    joined = "".join(base64.b64encode(c).decode("ascii") for c in chunks)
    assert base64.b64decode(joined) != pcm


def test_single_audio_chunk_roundtrips() -> None:
    pcm = bytes(range(256)) * 50
    frame = protocol.audio_chunk("sid", 0, pcm)
    assert base64.b64decode(frame["payload"]) == pcm


def test_error_has_no_secret_fields() -> None:
    frame = protocol.error("something went wrong")
    assert frame == {"type": "error", "message": "something went wrong"}
    dumped = json.dumps(frame).lower()
    assert "token" not in dumped
    assert "authorization" not in dumped
