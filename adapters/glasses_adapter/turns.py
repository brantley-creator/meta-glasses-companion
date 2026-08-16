from __future__ import annotations

from enum import Enum


class VoiceState(str, Enum):
    LISTENING = "LISTENING"
    POSSIBLY_DONE = "POSSIBLY_DONE"
    TURN_FINAL = "TURN_FINAL"
    THINKING = "THINKING"
    SPEAKING = "SPEAKING"


class TurnAssembler:
    """Application-level hesitation window on top of energy VAD.

    VAD may suggest the user paused. That is POSSIBLY_DONE, not permission
    to transcribe or call the harness. Only TURN_FINAL may start a model turn.
    """

    def __init__(self) -> None:
        self.state = VoiceState.LISTENING
        self.user_speaking = False
        self.pending = bytearray()

    def reset(self) -> None:
        self.state = VoiceState.LISTENING
        self.user_speaking = False
        self.pending.clear()

    def on_speech_started(self) -> None:
        self.user_speaking = True
        if self.state == VoiceState.POSSIBLY_DONE:
            self.state = VoiceState.LISTENING

    def on_speech_stopped(self, pcm: bytes) -> None:
        self.user_speaking = False
        self.pending.extend(pcm)
        self.state = VoiceState.POSSIBLY_DONE

    def take_final(self) -> bytes | None:
        """Promote POSSIBLY_DONE → TURN_FINAL. None if the user started talking again."""
        if self.user_speaking or self.state != VoiceState.POSSIBLY_DONE:
            return None
        pcm = bytes(self.pending)
        self.pending.clear()
        if not pcm:
            self.state = VoiceState.LISTENING
            return None
        self.state = VoiceState.TURN_FINAL
        return pcm

    def mark_thinking(self) -> None:
        self.state = VoiceState.THINKING

    def mark_speaking(self) -> None:
        self.state = VoiceState.SPEAKING

    def mark_listening(self) -> None:
        self.state = VoiceState.LISTENING
        self.user_speaking = False

    @property
    def can_execute(self) -> bool:
        """The harness may run only after the user turn is final and they are silent."""
        return self.state in {VoiceState.TURN_FINAL, VoiceState.THINKING} and not self.user_speaking
