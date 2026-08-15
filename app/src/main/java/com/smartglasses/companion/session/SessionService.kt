package com.smartglasses.companion.session

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.smartglasses.companion.CompanionApp
import com.smartglasses.companion.MainActivity
import com.smartglasses.companion.R
import com.smartglasses.companion.data.ConversationPhase
import com.smartglasses.companion.data.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class SessionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observeJob: Job? = null
    private var sawLiveSession = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val runtime = (application as CompanionApp).container.sessionRuntime
        when (intent?.action) {
            ACTION_STOP -> {
                runtime.stopSession()
                stopForegroundAndSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (!hasMicrophonePermission()) {
                    Log.e(TAG, "RECORD_AUDIO missing — not starting foreground session")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startInForeground()
                if (observeJob == null) {
                    observeJob =
                        scope.launch {
                            runtime.ui
                                .map { it.sessionState to it.phase }
                                .distinctUntilChanged()
                                .collect { (state, phase) ->
                                    if (state == SessionState.Connecting || state == SessionState.Active) {
                                        sawLiveSession = true
                                    }
                                    if (state == SessionState.Active || state == SessionState.Connecting) {
                                        notify(phase)
                                    }
                                    if (sawLiveSession &&
                                        (state == SessionState.Idle || state == SessionState.Error)
                                    ) {
                                        stopForegroundAndSelf()
                                    }
                                }
                        }
                }
                scope.launch {
                    val ok = runtime.startAgentSession()
                    if (!ok) {
                        stopForegroundAndSelf()
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        observeJob?.cancel()
        observeJob = null
        super.onDestroy()
    }

    private fun hasMicrophonePermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun startInForeground() {
        val types =
            if (Build.VERSION.SDK_INT >= 34) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            } else {
                0
            }
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(ConversationPhase.Listening),
            types,
        )
    }

    private fun notify(phase: ConversationPhase) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(phase))
    }

    private fun buildNotification(phase: ConversationPhase): Notification {
        val open =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val stop =
            PendingIntent.getService(
                this,
                1,
                Intent(this, SessionService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val text =
            when (phase) {
                ConversationPhase.Working -> getString(R.string.session_notif_working)
                ConversationPhase.Thinking -> getString(R.string.session_notif_thinking)
                ConversationPhase.Responding -> getString(R.string.session_notif_speaking)
                else -> getString(R.string.session_notif_listening)
            }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_session_notification)
            .setContentTitle(getString(R.string.session_notif_title))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(open)
            .addAction(0, getString(R.string.session_notif_end), stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.session_notif_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
        channel.description = getString(R.string.session_notif_channel_desc)
        manager.createNotificationChannel(channel)
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val TAG = "SessionService"
        private const val CHANNEL_ID = "glasses_session"
        private const val NOTIFICATION_ID = 41
        const val ACTION_STOP = "com.smartglasses.companion.STOP_SESSION"

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, SessionService::class.java),
            )
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, SessionService::class.java).setAction(ACTION_STOP),
            )
        }
    }
}
