package com.smartglasses.companion.ui.voice

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartglasses.companion.data.ConversationPhase
import com.smartglasses.companion.data.MicSource
import com.smartglasses.companion.data.SessionState
import com.smartglasses.companion.data.WsStatus
import com.smartglasses.companion.session.SessionUiState
import com.smartglasses.companion.session.TranscriptEntry
import com.smartglasses.companion.ui.components.MicSourceChip
import com.smartglasses.companion.ui.components.StatusChip
import com.smartglasses.companion.ui.theme.Accent
import com.smartglasses.companion.ui.theme.Background
import com.smartglasses.companion.ui.theme.Error
import com.smartglasses.companion.ui.theme.SurfaceElevated
import com.smartglasses.companion.ui.theme.TextMuted
import com.smartglasses.companion.ui.theme.TextPrimary
import com.smartglasses.companion.ui.theme.TextSecondary
import com.smartglasses.companion.ui.theme.Warning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VoiceScreen(
    state: SessionUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onTapWhileActive: () -> Unit,
    onLoopback: () -> Unit,
    onRefreshMic: () -> Unit,
) {
    LaunchedEffect(Unit) { onRefreshMic() }

    val loopback = state.sessionState == SessionState.Loopback
    val active = state.sessionState == SessionState.Active
    val connecting = state.sessionState == SessionState.Connecting
    val micLabel =
        when (state.micSource) {
            MicSource.Glasses -> "Glasses mic"
            MicSource.PhoneDebug -> "Phone mic (debug)"
            MicSource.NotRouted -> "Not routed"
        }
    val agentStatus =
        when (state.wsStatus) {
            WsStatus.Connected -> "connected"
            WsStatus.Connecting -> "connecting"
            WsStatus.Error -> "error"
            WsStatus.Disconnected -> "disconnected"
        }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Background)
                .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StatusChip(
                label = "Glasses",
                status = if (state.glassesScoPresent || state.micSource == MicSource.Glasses) "connected" else "disconnected",
            )
            if (loopback) {
                StatusChip(label = "Loopback", status = "connected")
            } else {
                StatusChip(label = "Agent", status = agentStatus)
            }
        }
        Spacer(Modifier.height(8.dp))
        MicSourceChip(
            label = micLabel,
            routed = state.micSource != MicSource.NotRouted,
        )

        if (state.capturingPhoto || state.videoStreaming) {
            Text(
                text = if (state.videoStreaming) "Video streaming to agent" else "Capturing photo...",
                color = if (state.videoStreaming) Error else Accent,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        state.errorMessage?.let {
            Text(
                text = it,
                color = Error,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        if (state.holdToEndHint) {
            Text(
                text = "Hold the button to end, or tap End on the notification.",
                color = Warning,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        if (state.transcript.isEmpty() && state.currentText.isBlank()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EmptyState(active = active, connecting = connecting, loopback = loopback, phase = state.phase)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.transcript, key = { it.id }) { entry ->
                    TranscriptBubble(entry)
                }
                if (state.currentText.isNotBlank()) {
                    item {
                        Text(
                            text = state.currentText,
                            color = TextSecondary,
                            fontSize = 15.sp,
                        )
                    }
                }
            }
        }

        val buttonLabel =
            when {
                connecting -> "Connecting... tap to cancel"
                loopback -> "Tap to end loopback"
                !active -> "Tap to start"
                else -> "Hold to end · or use the notification"
            }

        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(if (active || loopback) Error else Accent)
                        .combinedClickable(
                            onClick = {
                                when {
                                    active -> onTapWhileActive()
                                    connecting || loopback -> onStop()
                                    else -> onStart()
                                }
                            },
                            onLongClick = {
                                if (active || connecting || loopback) onStop()
                            },
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (active || loopback) Icons.Outlined.Stop else Icons.Outlined.Mic,
                    contentDescription = buttonLabel,
                    tint = Background,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(buttonLabel, color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
            if (!active && !connecting && !loopback) {
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onLoopback) {
                    Text("Loopback test", color = Accent, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptyState(
    active: Boolean,
    connecting: Boolean,
    loopback: Boolean,
    phase: ConversationPhase,
) {
    val title: String
    val subtitle: String
    val color =
        when {
            loopback -> Accent
            !active -> TextMuted
            phase == ConversationPhase.Working -> Warning
            phase == ConversationPhase.Responding -> Accent
            else -> TextPrimary
        }
    when {
        connecting -> {
            title = "Connecting"
            subtitle = "Opening the adapter socket"
        }
        loopback -> {
            title = "Hearing yourself"
            subtitle = "Speak — your voice should play in the glasses. No agent is involved."
        }
        !active -> {
            title = "Ready to talk"
            subtitle = "Set an adapter URL in Settings, or run Loopback test to hear yourself in the glasses"
        }
        phase == ConversationPhase.Working -> {
            title = "Working on a task..."
            subtitle = "The agent is working — mic is paused"
        }
        phase == ConversationPhase.Thinking -> {
            title = "Processing..."
            subtitle = "The agent is thinking"
        }
        phase == ConversationPhase.Responding -> {
            title = "Agent is speaking"
            subtitle = "Speak to interrupt"
        }
        else -> {
            title = "Listening..."
            subtitle = "Speak through your glasses. You can lock the phone — a notification stays up. Hold the button or tap End there to stop."
        }
    }
    Text(title, color = color, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    Spacer(Modifier.height(8.dp))
    Text(subtitle, color = TextMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
}

@Composable
private fun TranscriptBubble(entry: TranscriptEntry) {
    val isUser = entry.role == "user"
    val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(entry.timestamp))
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Text(
            text = entry.text,
            color = TextPrimary,
            fontSize = 15.sp,
            modifier =
                Modifier
                    .background(
                        if (isUser) SurfaceElevated else SurfaceElevated.copy(alpha = 0.7f),
                        RoundedCornerShape(14.dp),
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
        )
        Text(time, color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
