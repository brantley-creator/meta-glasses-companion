package com.smartglasses.companion.session

import android.util.Base64
import android.util.Log
import com.smartglasses.companion.agent.AgentSocket
import com.smartglasses.companion.agent.SocketStatus
import com.smartglasses.companion.agent.int
import com.smartglasses.companion.agent.obj
import com.smartglasses.companion.agent.string
import com.smartglasses.companion.audio.AudioRouter
import com.smartglasses.companion.audio.PcmPlayer
import com.smartglasses.companion.audio.PcmRecorder
import com.smartglasses.companion.data.AppSettings
import com.smartglasses.companion.data.ConversationPhase
import com.smartglasses.companion.data.HistoryStore
import com.smartglasses.companion.data.MicSource
import com.smartglasses.companion.data.SessionState
import com.smartglasses.companion.data.SettingsStore
import com.smartglasses.companion.data.TranscriptMessage
import com.smartglasses.companion.data.WsStatus
import com.smartglasses.companion.glasses.CameraSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import java.util.UUID

private const val TAG = "SessionController"

data class TranscriptEntry(
    val id: String,
    val role: String,
    val text: String,
    val timestamp: Long,
)

data class SessionUiState(
    val sessionState: SessionState = SessionState.Idle,
    val wsStatus: WsStatus = WsStatus.Disconnected,
    val phase: ConversationPhase = ConversationPhase.Idle,
    val transcript: List<TranscriptEntry> = emptyList(),
    val currentText: String = "",
    val micSource: MicSource = MicSource.NotRouted,
    val glassesScoPresent: Boolean = false,
    val capturingPhoto: Boolean = false,
    val videoStreaming: Boolean = false,
    val errorMessage: String? = null,
    val settings: AppSettings = AppSettings(),
    val holdToEndHint: Boolean = false,
)

/**
 * Process-scoped session. Agent conversations outlive the Activity via [SessionService].
 * Loopback stays a foreground-only desk test.
 */
class SessionRuntime(
    private val settingsStore: SettingsStore,
    private val historyStore: HistoryStore,
    private val audioRouter: AudioRouter,
    private val recorder: PcmRecorder,
    private val player: PcmPlayer,
    private val socket: AgentSocket,
    private val camera: CameraSession,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _ui = MutableStateFlow(SessionUiState())
    val ui: StateFlow<SessionUiState> = _ui.asStateFlow()

    private var sendingAudio = false
    private var sessionActive = false
    private var loopbackActive = false
    private var taskInFlight = false
    private var turnId = 0
    private var resumeJob: Job? = null

    val isAgentSessionLive: Boolean
        get() {
            val state = _ui.value.sessionState
            return sessionActive ||
                state == SessionState.Active ||
                state == SessionState.Connecting
        }

    init {
        scope.launch {
            settingsStore.settings.collect { settings ->
                _ui.update { it.copy(settings = settings) }
            }
        }
        refreshMicStatus()
        player.onPlaybackComplete = { onPlaybackComplete() }
        socket.onMessage = { handleServerMessage(it) }
        socket.onStatus = { status ->
            when (status) {
                SocketStatus.Connecting ->
                    _ui.update { it.copy(wsStatus = WsStatus.Connecting) }
                SocketStatus.Connected -> {
                    sessionActive = true
                    sendingAudio = true
                    _ui.update {
                        it.copy(
                            wsStatus = WsStatus.Connected,
                            sessionState = SessionState.Active,
                            phase = ConversationPhase.Listening,
                            errorMessage = null,
                        )
                    }
                }
                SocketStatus.Error -> {
                    if (!loopbackActive) {
                        sessionActive = false
                        sendingAudio = false
                        _ui.update {
                            it.copy(
                                wsStatus = WsStatus.Error,
                                sessionState = SessionState.Error,
                                phase = ConversationPhase.Idle,
                            )
                        }
                        stopAudioPipeline()
                    }
                }
                SocketStatus.Disconnected -> {
                    if (!loopbackActive) {
                        sessionActive = false
                        sendingAudio = false
                        stopAudioPipeline()
                        _ui.update {
                            it.copy(
                                wsStatus = WsStatus.Disconnected,
                                sessionState = if (it.sessionState == SessionState.Active) SessionState.Idle else it.sessionState,
                                phase = ConversationPhase.Idle,
                            )
                        }
                    }
                }
            }
        }
    }

    fun refreshMicStatus() {
        val settings = _ui.value.settings
        _ui.update {
            it.copy(
                micSource = audioRouter.currentSource(settings.phoneMicDebug),
                glassesScoPresent = audioRouter.glassesScoPresent(),
            )
        }
    }

    fun showHoldToEndHint() {
        _ui.update { it.copy(holdToEndHint = true, errorMessage = null) }
        scope.launch {
            delay(2_000)
            _ui.update { it.copy(holdToEndHint = false) }
        }
    }

    suspend fun startAgentSession(): Boolean {
        if (sessionActive || loopbackActive) return sessionActive
        val settings = _ui.value.settings
        if (settings.wsUrl.isBlank() || settings.authToken.isBlank()) {
            _ui.update {
                it.copy(
                    sessionState = SessionState.Idle,
                    errorMessage = "Set the WebSocket URL and auth token in Settings before starting a session.",
                )
            }
            return false
        }

        _ui.update {
            it.copy(
                sessionState = SessionState.Connecting,
                transcript = emptyList(),
                currentText = "",
                phase = ConversationPhase.Idle,
                errorMessage = null,
                holdToEndHint = false,
            )
        }

        val route = audioRouter.routeForCapture(settings.phoneMicDebug)
        val source = route.getOrNull()
        if (source == null) {
            _ui.update {
                it.copy(
                    sessionState = SessionState.Idle,
                    micSource = MicSource.NotRouted,
                    errorMessage = "Glasses microphone not routed.",
                )
            }
            return false
        }

        _ui.update { it.copy(micSource = source) }
        socket.setAudioSource(if (source == MicSource.Glasses) "glasses" else "phone")
        val started =
            recorder.start(source) { pcm ->
                if (sendingAudio) {
                    socket.sendAudioChunk(
                        Base64.encodeToString(pcm, Base64.NO_WRAP),
                        recorder.outputSampleRate,
                    )
                }
            }
        if (!started) {
            audioRouter.clearRoute()
            _ui.update {
                it.copy(
                    sessionState = SessionState.Idle,
                    errorMessage =
                        if (source == MicSource.Glasses) {
                            "Glasses microphone not routed."
                        } else {
                            "Microphone failed to start."
                        },
                )
            }
            return false
        }

        camera.warmup()
        socket.configure(settings.wsUrl, settings.authToken, settings.autoReconnect)
        socket.connect()
        return true
    }

    suspend fun startLoopback(): Boolean {
        if (sessionActive || loopbackActive) return false
        val settings = _ui.value.settings
        _ui.update {
            it.copy(
                transcript = emptyList(),
                currentText = "",
                phase = ConversationPhase.Idle,
                errorMessage = null,
                holdToEndHint = false,
            )
        }

        val route = audioRouter.routeForCapture(settings.phoneMicDebug)
        val source = route.getOrNull()
        if (source == null) {
            _ui.update {
                it.copy(
                    sessionState = SessionState.Idle,
                    micSource = MicSource.NotRouted,
                    errorMessage = "Glasses microphone not routed.",
                )
            }
            return false
        }

        if (!player.startLoopback()) {
            audioRouter.clearRoute()
            _ui.update {
                it.copy(
                    sessionState = SessionState.Idle,
                    errorMessage = "Loopback speaker failed to start.",
                )
            }
            return false
        }

        val started =
            recorder.start(
                source = source,
                chunkMs = 40,
                enableAec = true,
                onChunk = { pcm -> player.writeLoopback(pcm) },
            )
        if (!started) {
            player.stopLoopback()
            audioRouter.clearRoute()
            _ui.update {
                it.copy(
                    sessionState = SessionState.Idle,
                    errorMessage =
                        if (source == MicSource.Glasses) {
                            "Glasses microphone not routed."
                        } else {
                            "Microphone failed to start."
                        },
                )
            }
            return false
        }

        loopbackActive = true
        _ui.update {
            it.copy(
                sessionState = SessionState.Loopback,
                micSource = source,
                glassesScoPresent = audioRouter.glassesScoPresent() || source == MicSource.Glasses,
                phase = ConversationPhase.Listening,
                errorMessage = null,
            )
        }
        return true
    }

    fun stopSession() {
        scope.launch {
            val wasLoopback = loopbackActive
            val messages =
                _ui.value.transcript.map {
                    TranscriptMessage(role = it.role, text = it.text, timestamp = it.timestamp)
                }
            if (!wasLoopback && messages.isNotEmpty()) {
                historyStore.add(messages)
            }
            sessionActive = false
            loopbackActive = false
            sendingAudio = false
            taskInFlight = false
            resumeJob?.cancel()
            camera.stopVideo()
            stopAudioPipeline()
            socket.disconnect()
            _ui.update {
                it.copy(
                    sessionState = SessionState.Idle,
                    wsStatus = WsStatus.Disconnected,
                    phase = ConversationPhase.Idle,
                    videoStreaming = false,
                    capturingPhoto = false,
                    holdToEndHint = false,
                )
            }
            refreshMicStatus()
        }
    }

    fun clearError() {
        _ui.update { it.copy(errorMessage = null) }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        scope.launch {
            settingsStore.update(transform)
            refreshMicStatus()
        }
    }

    fun deleteConversation(id: String) {
        scope.launch { historyStore.delete(id) }
    }

    fun clearHistory() {
        scope.launch { historyStore.clear() }
    }

    fun startRegistration(activity: android.app.Activity) {
        camera.warmup()
        try {
            com.smartglasses.companion.glasses.WearablesInit.startRegistration(activity)
        } catch (e: Exception) {
            Log.e(TAG, "Registration unavailable", e)
        }
    }

    private fun stopAudioPipeline() {
        recorder.stop()
        player.interrupt()
        audioRouter.clearRoute()
    }

    private fun onPlaybackComplete() {
        if (!sessionActive) return
        if (sendingAudio) return
        if (taskInFlight) {
            _ui.update { it.copy(phase = ConversationPhase.Working) }
            return
        }
        _ui.update { state ->
            state.copy(
                phase = if (state.phase == ConversationPhase.Responding) ConversationPhase.Listening else state.phase,
            )
        }
        resumeJob?.cancel()
        resumeJob =
            scope.launch {
                delay(250)
                if (sessionActive && !sendingAudio && !taskInFlight) {
                    sendingAudio = true
                }
            }
    }

    private fun handleServerMessage(message: JsonObject) {
        when (message.string("type")) {
            "audio_chunk" -> {
                val payload = message.string("payload") ?: message.string("data") ?: return
                val seq = message.int("sequence") ?: 0
                Log.i(TAG, "audio_chunk seq=$seq b64=${payload.length} turn=$turnId")
                player.bufferChunk(payload, "turn-$turnId", seq)
            }
            "transcript_update" -> {
                val text = message.string("transcript") ?: return
                _ui.update { it.copy(currentText = text) }
            }
            "turn_start" -> {
                turnId++
                sendingAudio = false
                resumeJob?.cancel()
                val current = _ui.value.currentText
                if (current.isNotBlank()) {
                    addTranscript("user", current)
                }
                if (player.isPlaying) {
                    player.interrupt()
                }
                _ui.update { it.copy(phase = ConversationPhase.Thinking, currentText = "") }
            }
            "turn_end" -> {
                val reply = message.string("transcript").orEmpty()
                Log.i(TAG, "turn_end turn=$turnId chars=${reply.length}")
                if (reply.isNotBlank()) addTranscript("assistant", reply)
                sendingAudio = false
                resumeJob?.cancel()
                _ui.update { it.copy(phase = ConversationPhase.Responding, currentText = "") }
                player.playTurn("turn-$turnId")
            }
            "interrupt" -> {
                if (taskInFlight) return
                player.interrupt()
                sendingAudio = true
                resumeJob?.cancel()
                _ui.update { it.copy(phase = ConversationPhase.Listening) }
            }
            "error" -> Log.e(TAG, "Backend error: ${message.string("message")}")
            "command" -> {
                val action = message.string("action") ?: return
                val params = message.obj("params") ?: message.obj("payload")
                handleCommand(action, params)
            }
        }
    }

    private fun handleCommand(action: String, params: JsonObject?) {
        when (action) {
            "capture_photo" -> {
                scope.launch {
                    _ui.update { it.copy(capturingPhoto = true) }
                    val jpeg = camera.captureJpeg()
                    if (jpeg != null) {
                        socket.sendImage(
                            Base64.encodeToString(jpeg, Base64.NO_WRAP),
                            params?.string("context").orEmpty(),
                        )
                        addTranscript("assistant", "[Photo captured and sent to the agent]")
                    } else {
                        addTranscript("assistant", "[Photo capture failed - camera not available]")
                    }
                    _ui.update { it.copy(capturingPhoto = false) }
                }
            }
            "start_video" -> {
                if (_ui.value.videoStreaming) return
                scope.launch {
                    val started =
                        camera.startVideo { data, index ->
                            socket.sendVideoFrame(data, index)
                        }
                    if (started) {
                        _ui.update { it.copy(videoStreaming = true) }
                        addTranscript("assistant", "[Video stream started]")
                    } else {
                        addTranscript("assistant", "[Video stream failed - camera not available]")
                    }
                }
            }
            "stop_video" -> {
                camera.stopVideo()
                _ui.update { it.copy(videoStreaming = false) }
                addTranscript("assistant", "[Video stream stopped]")
            }
            "task_start" -> {
                taskInFlight = true
                sendingAudio = false
                resumeJob?.cancel()
                _ui.update {
                    it.copy(
                        phase = ConversationPhase.Working,
                        currentText = params?.string("message").orEmpty().ifBlank { it.currentText },
                    )
                }
            }
            "task_end" -> {
                taskInFlight = false
                if (sessionActive) {
                    sendingAudio = true
                    _ui.update { it.copy(phase = ConversationPhase.Listening, currentText = "") }
                }
            }
            "session_ready" -> Log.d(TAG, "Session ready acknowledged")
            else -> Log.d(TAG, "Unknown command: $action")
        }
    }

    private fun addTranscript(role: String, text: String) {
        val entry =
            TranscriptEntry(
                id = UUID.randomUUID().toString(),
                role = role,
                text = text,
                timestamp = System.currentTimeMillis(),
            )
        _ui.update { it.copy(transcript = it.transcript + entry) }
    }
}
