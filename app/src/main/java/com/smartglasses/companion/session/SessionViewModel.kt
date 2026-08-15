package com.smartglasses.companion.session

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartglasses.companion.CompanionApp
import com.smartglasses.companion.data.AppSettings
import com.smartglasses.companion.data.SessionState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SessionViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as CompanionApp).container
    private val runtime = container.sessionRuntime

    val ui: StateFlow<SessionUiState> = runtime.ui

    val conversations =
        container.historyStore.conversations.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            emptyList(),
        )

    fun refreshMicStatus() {
        runtime.refreshMicStatus()
    }

    fun startSession() {
        SessionService.start(getApplication())
    }

    fun startLoopback() {
        viewModelScope.launch { runtime.startLoopback() }
    }

    fun stopSession() {
        val state = ui.value.sessionState
        if (state == SessionState.Loopback) {
            runtime.stopSession()
        } else {
            SessionService.stop(getApplication())
        }
    }

    fun onMicTapWhileListening() {
        runtime.showHoldToEndHint()
    }

    fun clearError() {
        runtime.clearError()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        runtime.updateSettings(transform)
    }

    fun deleteConversation(id: String) {
        runtime.deleteConversation(id)
    }

    fun clearHistory() {
        runtime.clearHistory()
    }

    fun startRegistration(activity: android.app.Activity) {
        runtime.startRegistration(activity)
    }

    override fun onCleared() {
        super.onCleared()
        if (ui.value.sessionState == SessionState.Loopback) {
            runtime.stopSession()
        }
    }
}
