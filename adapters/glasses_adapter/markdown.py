from __future__ import annotations

import re

_FENCE = re.compile(r"```[\s\S]*?```")
_HEADING = re.compile(r"^#{1,6}\s+", re.MULTILINE)
_LINK = re.compile(r"\[([^\]]+)\]\([^)]+\)")
_EMPHASIS = re.compile(r"[*_]{1,3}([^*_]+)[*_]{1,3}")
_INLINE_CODE = re.compile(r"`([^`]+)`")
_WS = re.compile(r"\s+")


def strip_markdown_for_speech(text: str) -> str:
    """Strip headings, fences, and link syntax so TTS speaks the reply, not markup."""
    cleaned = _FENCE.sub(" ", text)
    cleaned = _HEADING.sub("", cleaned)
    cleaned = _LINK.sub(r"\1", cleaned)
    cleaned = _EMPHASIS.sub(r"\1", cleaned)
    cleaned = _INLINE_CODE.sub(r"\1", cleaned)
    return _WS.sub(" ", cleaned).strip()
