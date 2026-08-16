from __future__ import annotations

from .audio_util import SAMPLE_RATE, rms


class EnergyVad:
    def __init__(self, threshold: int, min_speech_ms: int, silence_ms: int) -> None:
        self.threshold = threshold
        self.min_speech_bytes = SAMPLE_RATE * 2 * min_speech_ms // 1000
        self.silence_bytes = SAMPLE_RATE * 2 * silence_ms // 1000
        self._speech = bytearray()
        self._silence = 0
        self._in_speech = False

    @property
    def in_speech(self) -> bool:
        return self._in_speech

    def reset(self) -> None:
        self._speech.clear()
        self._silence = 0
        self._in_speech = False

    def feed(self, pcm: bytes) -> bytes | None:
        level = rms(pcm)
        if level >= self.threshold:
            self._in_speech = True
            self._silence = 0
            self._speech.extend(pcm)
            return None
        if not self._in_speech:
            return None
        self._speech.extend(pcm)
        self._silence += len(pcm)
        if self._silence >= self.silence_bytes and len(self._speech) >= self.min_speech_bytes:
            utterance = bytes(self._speech)
            self.reset()
            return utterance
        return None
