package com.smartglasses.companion.agent

import android.util.Log
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

private const val TAG = "AgentSocket"

enum class SocketStatus {
    Connecting,
    Connected,
    Disconnected,
    Error,
}

class AgentSocket {
    private val json = Json { ignoreUnknownKeys = true }
    private val client =
        OkHttpClient.Builder()
            .pingInterval(20, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()

    private val scope = CoroutineScope(Dispatchers.IO)
    private var socket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var disconnectTimer: Job? = null
    private var shouldReconnect = false
    private var isDisconnecting = false
    private var reconnectAttempts = 0
    private var url: String = ""
    private var token: String = ""
    private var autoReconnect = true
    private var audioSource: String = "phone"
    private var sequence = 0
    var sessionId: String = ""
        private set

    var onMessage: ((JsonObject) -> Unit)? = null
    var onStatus: ((SocketStatus) -> Unit)? = null

    fun configure(url: String, token: String, autoReconnect: Boolean) {
        this.url = url.trim()
        this.token = token.trim()
        this.autoReconnect = autoReconnect
    }

    fun setAudioSource(source: String) {
        audioSource = source
    }

    fun connect() {
        if (url.isBlank() || token.isBlank()) {
            Log.e(TAG, "URL and auth token are required — refusing to connect.")
            onStatus?.invoke(SocketStatus.Error)
            return
        }
        reconnectJob?.cancel()
        reconnectAttempts = 0
        shouldReconnect = autoReconnect
        newSession()
        open()
    }

    fun disconnect() {
        shouldReconnect = false
        reconnectAttempts = RECONNECT_DELAYS.size
        reconnectJob?.cancel()
        disconnectTimer?.cancel()

        val current = socket
        if (current == null) {
            isDisconnecting = false
            onStatus?.invoke(SocketStatus.Disconnected)
            return
        }

        isDisconnecting = true
        sendSessionEnd()
        disconnectTimer =
            scope.launch {
                delay(5_000)
                if (socket != null) {
                    Log.w(TAG, "Server did not close within 5s — forcing close.")
                    socket?.close(1000, "Client timeout")
                }
            }
    }

    fun sendAudioChunk(base64: String, sampleRate: Int = 16_000) {
        send(
            buildJsonObject {
                put("type", "audio_chunk")
                put("sessionId", sessionId)
                put("sequence", sequence)
                put("encoding", "pcm_16bit")
                put("mimeType", "audio/pcm")
                put("sampleRate", sampleRate)
                put("payload", base64)
            },
        )
        if (sequence % 10 == 0) {
            Log.d(TAG, "Sent audio_chunk seq=$sequence")
        }
        sequence++
    }

    fun sendImage(base64: String, context: String = "") {
        send(
            buildJsonObject {
                put("type", "image_capture")
                put("sessionId", sessionId)
                put("data", base64)
                put("context", context)
            },
        )
    }

    fun sendVideoFrame(base64: String, frameIndex: Int) {
        send(
            buildJsonObject {
                put("type", "video_frame")
                put("sessionId", sessionId)
                put("data", base64)
                put("frameIndex", frameIndex)
            },
        )
    }

    fun sendInterrupt() {
        send(
            buildJsonObject {
                put("type", "interrupt")
                put("sessionId", sessionId)
                put("reason", "user_interrupted")
            },
        )
    }

    fun sendSessionEnd() {
        send(
            buildJsonObject {
                put("type", "session_end")
                put("sessionId", sessionId)
                put("reason", "client_closed")
            },
        )
    }

    private fun newSession() {
        sessionId = UUID.randomUUID().toString()
        sequence = 0
        Log.d(TAG, "New session: $sessionId")
    }

    private fun open() {
        onStatus?.invoke(SocketStatus.Connecting)
        Log.d(TAG, "Connecting to $url (auth token present: true)")
        val request =
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .build()
        socket = client.newWebSocket(request, listener)
    }

    private fun sendSessionStart() {
        send(
            buildJsonObject {
                put("type", "session_start")
                put("sessionId", sessionId)
                put("metadata", buildJsonObject {
                    put("deviceId", "android-v1")
                    put("audioSource", audioSource)
                    put(
                        "traits",
                        buildJsonObject {
                            put("appVersion", "v1")
                        },
                    )
                })
            },
        )
        Log.d(TAG, "Sent session_start for session $sessionId")
    }

    private fun send(obj: JsonObject) {
        val current = socket ?: return
        current.send(obj.toString())
    }

    private val listener =
        object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempts = 0
                onStatus?.invoke(SocketStatus.Connected)
                sendSessionStart()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val parsed =
                    runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                val type = parsed["type"]?.jsonPrimitive?.contentOrNull
                Log.d(TAG, "Received: $type")
                onMessage?.invoke(parsed)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "Closed. Code: $code Reason: $reason")
                handleClosed()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "Connection error: ${t.message}", t)
                onStatus?.invoke(SocketStatus.Error)
                handleClosed()
            }
        }

    private fun handleClosed() {
        disconnectTimer?.cancel()
        socket = null
        if (isDisconnecting) {
            isDisconnecting = false
            onStatus?.invoke(SocketStatus.Disconnected)
            return
        }
        onStatus?.invoke(SocketStatus.Disconnected)
        if (shouldReconnect && reconnectAttempts < RECONNECT_DELAYS.size) {
            val delayMs = RECONNECT_DELAYS[reconnectAttempts]
            reconnectAttempts++
            sequence = 0
            Log.d(TAG, "Reconnecting in ${delayMs}ms (attempt $reconnectAttempts), keeping session $sessionId")
            reconnectJob =
                scope.launch {
                    delay(delayMs)
                    open()
                }
        }
    }

    companion object {
        private val RECONNECT_DELAYS = listOf(250L, 500L, 1_000L, 2_000L, 5_000L)
    }
}

fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.intOrNull

fun JsonObject.obj(key: String): JsonObject? =
    this[key] as? JsonObject
