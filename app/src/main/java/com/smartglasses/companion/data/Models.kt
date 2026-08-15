package com.smartglasses.companion.data

import kotlinx.serialization.Serializable

@Serializable
data class AppSettings(
    val wsUrl: String = "",
    val authToken: String = "",
    val autoReconnect: Boolean = true,
    val phoneMicDebug: Boolean = false,
    val harnessId: String = "custom",
)

@Serializable
data class TranscriptMessage(
    val role: String,
    val text: String,
    val timestamp: Long,
)

@Serializable
data class ConversationEntry(
    val id: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val messages: List<TranscriptMessage> = emptyList(),
)

enum class SessionState {
    Idle,
    Connecting,
    Active,
    Loopback,
    Error,
}

enum class WsStatus {
    Disconnected,
    Connecting,
    Connected,
    Error,
}

enum class ConversationPhase {
    Idle,
    Listening,
    Thinking,
    Responding,
    Working,
}

enum class MicSource {
    Glasses,
    PhoneDebug,
    NotRouted,
}
