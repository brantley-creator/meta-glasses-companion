from __future__ import annotations

from glasses_adapter.markdown import strip_markdown_for_speech


def test_strips_heading() -> None:
    assert strip_markdown_for_speech("# Hello there") == "Hello there"


def test_strips_fenced_code() -> None:
    text = "Before\n```python\nprint('x')\n```\nAfter"
    assert strip_markdown_for_speech(text) == "Before After"


def test_strips_link_keeps_label() -> None:
    assert (
        strip_markdown_for_speech("See [the docs](https://example.com) now")
        == "See the docs now"
    )


def test_strips_emphasis_and_inline_code() -> None:
    assert strip_markdown_for_speech("**Bold** and `code`") == "Bold and code"
