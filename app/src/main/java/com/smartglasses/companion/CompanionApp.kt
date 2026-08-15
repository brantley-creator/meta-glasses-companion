package com.smartglasses.companion

import android.app.Application
import com.smartglasses.companion.agent.AgentSocket
import com.smartglasses.companion.audio.AudioRouter
import com.smartglasses.companion.audio.PcmPlayer
import com.smartglasses.companion.audio.PcmRecorder
import com.smartglasses.companion.data.HistoryStore
import com.smartglasses.companion.data.SettingsStore
import com.smartglasses.companion.glasses.CameraSession
import com.smartglasses.companion.session.SessionRuntime

class CompanionApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(app: Application) {
    val settingsStore = SettingsStore(app)
    val historyStore = HistoryStore(app)
    val audioRouter = AudioRouter(app)
    val pcmRecorder = PcmRecorder()
    val pcmPlayer = PcmPlayer()
    val agentSocket = AgentSocket()
    val cameraSession = CameraSession(app)
    val sessionRuntime =
        SessionRuntime(
            settingsStore = settingsStore,
            historyStore = historyStore,
            audioRouter = audioRouter,
            recorder = pcmRecorder,
            player = pcmPlayer,
            socket = agentSocket,
            camera = cameraSession,
        )
}
