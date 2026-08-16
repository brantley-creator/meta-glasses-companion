from __future__ import annotations

from glasses_adapter.turns import TurnAssembler, VoiceState


def test_hesitation_then_final() -> None:
    turns = TurnAssembler()
    turns.on_speech_stopped(b"abc")
    assert turns.state == VoiceState.POSSIBLY_DONE
    assert turns.take_final() == b"abc"
    assert turns.state == VoiceState.TURN_FINAL
    assert turns.can_execute


def test_speech_restart_cancels_finalize() -> None:
    turns = TurnAssembler()
    turns.on_speech_stopped(b"abc")
    turns.on_speech_started()
    assert turns.state == VoiceState.LISTENING
    assert turns.take_final() is None
    assert turns.pending == b"abc"


def test_resume_appends_then_finalizes() -> None:
    turns = TurnAssembler()
    turns.on_speech_stopped(b"abc")
    turns.on_speech_started()
    turns.on_speech_stopped(b"def")
    assert turns.take_final() == b"abcdef"


def test_cannot_execute_while_speaking() -> None:
    turns = TurnAssembler()
    turns.on_speech_stopped(b"abc")
    turns.take_final()
    turns.user_speaking = True
    assert not turns.can_execute
