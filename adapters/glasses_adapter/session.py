from __future__ import annotations

import asyncio
import base64
import logging
from typing import Any

from .audio_util import SAMPLE_RATE, chunk_pcm_for_wire, rms
from .config import Settings
from .harness import AUTH_ERROR_SPEECH, HarnessAuthError, OpenAiCompatHarness
from .markdown import strip_markdown_for_speech
from .media import SpeechProvider
from . import protocol
from .turns import TurnAssembler, VoiceState
from .vad import EnergyVad

log = logging.getLogger("glasses_adapter.session")


class GlassesSession:
    def __init__(
        self,
        ws: Any,
        settings: Settings,
        speech: SpeechProvider,
        harness: OpenAiCompatHarness | None,
    ) -> None:
        self.ws = ws
        self.settings = settings
        self.speech = speech
        self.harness = harness
        self.session_id = ""
        self.sample_rate = SAMPLE_RATE
        self.vad = EnergyVad(
            settings.energy_threshold,
            settings.min_speech_ms,
            settings.silence_ms,
        )
        self.turns = TurnAssembler()
        self.turn_task: asyncio.Task[None] | None = None
        self._hesitation_task: asyncio.Task[None] | None = None
        self.generation = 0
        self.busy = False
        self._task_open = False
        self.latest_jpeg: bytes | None = None

    async def send(self, frame: dict[str, Any]) -> None:
        raw = protocol.encode(frame)
        log.info("out %s", _wire_summary(frame, len(raw)))
        await self.ws.send(raw)

    async def handle(self, msg: dict[str, Any]) -> None:
        kind = msg.get("type")
        if kind != "audio_chunk":
            log.info("in %s", _wire_summary(msg))
        if kind == "session_start":
            self.session_id = str(msg.get("sessionId") or "")
            if self.harness:
                self.harness.reset(self.session_id)
            log.info("session_start %s", self.session_id)
            await self.send(protocol.session_ready())
            return
        if kind == "audio_chunk":
            await self._on_audio(msg)
            return
        if kind == "interrupt":
            await self.cancel_turn()
            return
        if kind == "session_end":
            await self.cancel_turn()
            self.vad.reset()
            self.turns.reset()
            return
        if kind == "image_capture":
            data = msg.get("data")
            if data:
                self.latest_jpeg = base64.b64decode(data)
            return
        if kind == "video_frame":
            return

    async def _on_audio(self, msg: dict[str, Any]) -> None:
        payload = msg.get("payload") or msg.get("data")
        if not payload:
            return
        self.sample_rate = int(msg.get("sampleRate") or SAMPLE_RATE)
        pcm = base64.b64decode(payload)
        log.debug(
            "in audio_chunk session=%s pcm=%s state=%s",
            self.session_id,
            len(pcm),
            self.turns.state.value,
        )

        if self.turns.state in {VoiceState.THINKING, VoiceState.SPEAKING}:
            if rms(pcm) >= self.settings.energy_threshold:
                log.info("barge-in while %s", self.turns.state.value)
                await self.cancel_turn()
            else:
                return

        utterance = self.vad.feed(pcm)
        if self.vad.in_speech and self.turns.state == VoiceState.POSSIBLY_DONE:
            self._cancel_hesitation()
            self.turns.on_speech_started()
        if utterance:
            log.info(
                "vad end session=%s utterance_bytes=%s → POSSIBLY_DONE",
                self.session_id,
                len(utterance),
            )
            self.turns.on_speech_stopped(utterance)
            self._arm_hesitation()

    def _cancel_hesitation(self) -> None:
        if self._hesitation_task and not self._hesitation_task.done():
            self._hesitation_task.cancel()
        self._hesitation_task = None

    def _arm_hesitation(self) -> None:
        self._cancel_hesitation()
        self._hesitation_task = asyncio.create_task(self._hesitation_wait())

    async def _hesitation_wait(self) -> None:
        try:
            await asyncio.sleep(self.settings.hesitation_ms / 1000)
        except asyncio.CancelledError:
            return
        pcm = self.turns.take_final()
        if pcm is None:
            return
        log.info("turn_final session=%s pcm=%s", self.session_id, len(pcm))
        # Detach so cancel_turn does not cancel this running task.
        self._hesitation_task = None
        await self._start_turn(pcm)

    async def _start_turn(self, pcm: bytes) -> None:
        if not self.turns.can_execute:
            log.info("blocked model turn: state=%s speaking=%s", self.turns.state, self.turns.user_speaking)
            return
        await self.cancel_turn()
        self.generation += 1
        gen = self.generation
        self.turns.mark_thinking()
        self.turn_task = asyncio.create_task(self._run_turn(pcm, gen))

    async def cancel_turn(self) -> None:
        self.generation += 1
        self._cancel_hesitation()
        if self.turn_task and not self.turn_task.done():
            self.turn_task.cancel()
            try:
                await self.turn_task
            except (asyncio.CancelledError, Exception):
                pass
        self.turn_task = None
        await self._maybe_task_end()
        self.busy = False
        self.turns.mark_listening()

    async def _maybe_task_start(self) -> None:
        if not self.settings.send_task_frames:
            return
        self._task_open = True
        await self.send(protocol.task_start())

    async def _maybe_task_end(self) -> None:
        if not self._task_open:
            return
        self._task_open = False
        try:
            await self.send(protocol.task_end())
        except Exception:
            log.debug("task_end send failed", exc_info=True)

    async def _run_turn(self, pcm: bytes, gen: int) -> None:
        self.busy = True
        turn_started = False
        try:
            text = await self.speech.transcribe(pcm, self.sample_rate)
            if gen != self.generation:
                return
            if not text:
                log.info("empty STT, skip turn")
                return
            log.info("stt session=%s chars=%s text=%r", self.session_id, len(text), text[:80])
            await self.send(protocol.transcript_update(text))
            await self.send(protocol.turn_start(self.session_id))
            turn_started = True

            if self.settings.harness_kind == "echo" or self.harness is None:
                reply = text
            else:
                if self.turns.user_speaking:
                    return
                await self._maybe_task_start()
                image = self.latest_jpeg
                self.latest_jpeg = None
                try:
                    reply = await self.harness.complete(self.session_id, text, image)
                except HarnessAuthError:
                    reply = AUTH_ERROR_SPEECH
                finally:
                    await self._maybe_task_end()

            if gen != self.generation:
                return

            spoken = strip_markdown_for_speech(reply)
            if not spoken:
                spoken = reply.strip() or AUTH_ERROR_SPEECH
            log.info("harness reply session=%s chars=%s", self.session_id, len(spoken))
            self.turns.mark_speaking()
            await self._speak(spoken, gen)
        except asyncio.CancelledError:
            raise
        except Exception as exc:
            log.exception("turn failed")
            if gen == self.generation and turn_started:
                await self.send(protocol.error(str(exc)[:240]))
                try:
                    self.turns.mark_speaking()
                    await self._speak("Something went wrong on the sidecar.", gen)
                except Exception:
                    if gen == self.generation:
                        await self.send(protocol.turn_end(self.session_id, ""))
        finally:
            await self._maybe_task_end()
            if gen == self.generation:
                self.busy = False
                self.turns.mark_listening()

    async def _speak(self, spoken: str, gen: int) -> None:
        pcm_out = await self.speech.synthesize(spoken)
        if gen != self.generation:
            return
        chunks = chunk_pcm_for_wire(pcm_out)
        log.info(
            "tts session=%s bytes=%s chunks=%s spoken_chars=%s",
            self.session_id,
            len(pcm_out),
            len(chunks),
            len(spoken),
        )
        for index, chunk in enumerate(chunks):
            if gen != self.generation:
                return
            await self.send(protocol.audio_chunk(self.session_id, index, chunk))
        await self.send(protocol.turn_end(self.session_id, spoken))
        log.info(
            "turn complete session=%s audio_frames=%s pcm_bytes=%s",
            self.session_id,
            len(chunks),
            len(pcm_out),
        )


def _wire_summary(frame: dict[str, Any], raw_len: int | None = None) -> str:
    kind = str(frame.get("type") or "?")
    parts = [kind]
    if frame.get("action"):
        parts.append(f"action={frame.get('action')}")
    if "sequence" in frame:
        parts.append(f"seq={frame.get('sequence')}")
    payload = frame.get("payload") or frame.get("data")
    if isinstance(payload, str):
        parts.append(f"b64={len(payload)}")
    transcript = frame.get("transcript")
    if isinstance(transcript, str):
        parts.append(f"chars={len(transcript)}")
    if raw_len is not None:
        parts.append(f"json={raw_len}")
    return " ".join(parts)
