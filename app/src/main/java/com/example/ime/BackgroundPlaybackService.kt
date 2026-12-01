package com.example.ime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.KeyFlowApp
import com.example.MainActivity
import com.example.R
import com.example.domain.PlaybackState
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class BackgroundPlaybackService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.BG_PLAYBACK_START"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.BG_PLAYBACK_TOGGLE_PAUSE"
        const val ACTION_STOP = "com.example.action.BG_PLAYBACK_STOP"

        private const val CHANNEL_ID = "keyflow_background_playback_channel"
        private const val NOTIFICATION_ID = 4109

        fun start(context: Context) {
            val intent = Intent(context, BackgroundPlaybackService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }

    private val crashShield = CoroutineExceptionHandler { _, _ -> }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + crashShield)
    private val appContainer by lazy { (application as KeyFlowApp).container }
    private var isObserving = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (com.example.domain.VersionGate.isCurrentAppBanned(this) ||
            !com.example.domain.VersionGate.isBackgroundPlaybackRemotelyAllowed(this)
        ) {
            appContainer.imePlaybackEngine.stop()
            appContainer.studioPlaybackEngine.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_STOP -> {
                appContainer.imePlaybackEngine.stop()
                appContainer.studioPlaybackEngine.stop()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                if (appContainer.imePlaybackEngine.state.value.isPlaying) {
                    appContainer.imePlaybackEngine.togglePause()
                }
                if (appContainer.studioPlaybackEngine.state.value.isPlaying) {
                    appContainer.studioPlaybackEngine.togglePause()
                }
            }
        }

        startAsForeground(activePlaybackState())
        if (!isObserving) {
            isObserving = true
            observePlayback()
        }
        return START_NOT_STICKY
    }

    private fun observePlayback() {
        serviceScope.launch {
            combine(
                appContainer.imePlaybackEngine.state,
                appContainer.studioPlaybackEngine.state
            ) { imeState, studioState ->
                if (imeState.isPlaying) imeState else studioState
            }.collectLatest { active ->
                if (!active.isPlaying) {
                    stopSelf()
                } else {
                    runCatching {
                        val nm = getSystemService(NotificationManager::class.java)
                        nm?.notify(NOTIFICATION_ID, buildNotification(active))
                    }
                }
            }
        }
    }

    private fun activePlaybackState(): PlaybackState {
        val ime = appContainer.imePlaybackEngine.state.value
        return if (ime.isPlaying) ime else appContainer.studioPlaybackEngine.state.value
    }

    private fun startAsForeground(state: PlaybackState) {
        createNotificationChannel()
        val notification = buildNotification(state)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "KeyFlow Background Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Silent background progress & controls while macro playback runs"
                setSound(null, null)
                enableVibration(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(state: PlaybackState): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            11,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseIntent = PendingIntent.getService(
            this,
            12,
            Intent(this, BackgroundPlaybackService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            13,
            Intent(this, BackgroundPlaybackService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val loopText = when {
            state.totalLoops == 0 -> "∞ Loop ${state.currentLoop}"
            state.totalLoops > 1 -> "Loop ${state.currentLoop}/${state.totalLoops}"
            else -> "${state.currentStep}/${state.totalSteps}"
        }

        val title = when {
            !state.isPlaying -> "KeyFlow Playback"
            state.isWaitingForTargetApp -> "KeyFlow Paused (Other App Active)"
            state.isPaused -> "KeyFlow Paused: ${state.macroTitle}"
            else -> "KeyFlow Running: ${state.macroTitle}"
        }

        val content = when {
            !state.isPlaying -> "Preparing playback…"
            state.isWaitingForTargetApp -> "$loopText • Auto-resumes when you return to chat"
            state.isPaused -> "$loopText • Tap Resume to continue"
            state.countdownSeconds > 0 -> "Starting in ${state.countdownSeconds}s…"
            else -> "$loopText • ${state.currentWord.ifEmpty { "Typing…" }}"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(openIntent)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .addAction(0, if (state.isPaused) "Resume" else "Pause", pauseIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
