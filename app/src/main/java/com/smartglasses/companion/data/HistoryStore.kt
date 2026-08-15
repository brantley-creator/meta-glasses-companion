package com.smartglasses.companion.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.historyDataStore by preferencesDataStore(name = "glasses_companion_history")

class HistoryStore(private val context: Context) {
    private val conversationsKey = stringPreferencesKey("conversations_json")
    private val json = Json { ignoreUnknownKeys = true }

    val conversations: Flow<List<ConversationEntry>> =
        context.historyDataStore.data.map { prefs ->
            val raw = prefs[conversationsKey].orEmpty()
            if (raw.isBlank()) {
                emptyList()
            } else {
                runCatching { json.decodeFromString<List<ConversationEntry>>(raw) }
                    .getOrDefault(emptyList())
            }
        }

    suspend fun add(messages: List<TranscriptMessage>) {
        if (messages.isEmpty()) return
        mutate { current ->
            val entry =
                ConversationEntry(
                    id = UUID.randomUUID().toString(),
                    startedAt = messages.first().timestamp,
                    endedAt = System.currentTimeMillis(),
                    messages = messages,
                )
            listOf(entry) + current
        }
    }

    suspend fun delete(id: String) {
        mutate { current -> current.filterNot { it.id == id } }
    }

    suspend fun clear() {
        mutate { emptyList() }
    }

    private suspend fun mutate(transform: (List<ConversationEntry>) -> List<ConversationEntry>) {
        context.historyDataStore.edit { prefs ->
            val raw = prefs[conversationsKey].orEmpty()
            val current =
                if (raw.isBlank()) {
                    emptyList()
                } else {
                    runCatching { json.decodeFromString<List<ConversationEntry>>(raw) }
                        .getOrDefault(emptyList())
                }
            prefs[conversationsKey] = json.encodeToString(transform(current))
        }
    }
}
