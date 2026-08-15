package com.smartglasses.companion.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartglasses.companion.data.ConversationEntry
import com.smartglasses.companion.ui.theme.Background
import com.smartglasses.companion.ui.theme.SurfaceElevated
import com.smartglasses.companion.ui.theme.TextMuted
import com.smartglasses.companion.ui.theme.TextPrimary
import com.smartglasses.companion.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    conversations: List<ConversationEntry>,
    onDelete: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Background)
                .padding(horizontal = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("History", color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            if (conversations.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) {
                    Text("Clear all", color = TextSecondary)
                }
            }
        }

        if (conversations.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("No conversations yet", color = TextPrimary, fontSize = 18.sp)
                Spacer(Modifier.height(8.dp))
                Text("Finished sessions are saved here.", color = TextMuted, fontSize = 14.sp)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(conversations, key = { it.id }) { item ->
                    ConversationCard(item, onDelete = { pendingDelete = item.id })
                }
            }
        }
    }

    pendingDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete conversation") },
            text = { Text("Are you sure you want to delete this conversation?") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(id)
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear history") },
            text = { Text("Delete every saved conversation?") },
            confirmButton = {
                TextButton(onClick = {
                    onClearAll()
                    confirmClear = false
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ConversationCard(item: ConversationEntry, onDelete: () -> Unit) {
    val date = SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(item.startedAt))
    val time = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(item.startedAt))
    val preview = item.messages.firstOrNull()?.text ?: "No transcript"
    val duration =
        item.endedAt?.let { ((it - item.startedAt) / 1000).toInt() }?.takeIf { it > 0 }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(SurfaceElevated, RoundedCornerShape(16.dp))
                .padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$date  $time", color = TextSecondary, fontSize = 13.sp)
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = TextMuted)
            }
        }
        Text(preview, color = TextPrimary, fontSize = 15.sp, maxLines = 2)
        Spacer(Modifier.height(8.dp))
        Text(
            buildString {
                append("${item.messages.size} messages")
                if (duration != null) {
                    append("  ·  ")
                    append(if (duration < 60) "${duration}s" else "${duration / 60}m ${duration % 60}s")
                }
            },
            color = TextMuted,
            fontSize = 12.sp,
        )
    }
}
