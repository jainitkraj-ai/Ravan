package com.example.core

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
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BackgroundWorkState(
    val isRunning: Boolean = false,
    val taskTitle: String = "",
    val detail: String = "",
    val waitingForExternalApp: String? = null
)

/**
 * Play-compliant Foreground Service (dataSync) that keeps RAVAN executing local work
 * when the screen is off/locked or while the user switches to Claude, ChatGPT, Gemini,
 * or another app.
 *
 * Uses a bounded partial WakeLock (max 30 min) so CPU finishes local tasks and fires a
 * completion notification, and always releases the WakeLock cleanly on completion or Stop.
 */
class RavanBackgroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            // Android restarted the service with no pending task; stop immediately so no WakeLock is held.
            stopAndClear(startId)
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_STOP -> {
                stopAndClear(startId)
                return START_NOT_STICKY
            }
            ACTION_COMPLETE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "RAVAN Work Finished"
                val summary = intent.getStringExtra(EXTRA_DETAIL) ?: "Background task completed."
                releaseWakeLock()
                _workState.value = BackgroundWorkState()
                RavanNotifier.notifyCompleted(this, title, summary)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
                return START_NOT_STICKY
            }
            ACTION_START_OR_UPDATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "RAVAN Running in Background"
                val detail = intent.getStringExtra(EXTRA_DETAIL) ?: "Working locally with screen off or across apps."
                val externalApp = intent.getStringExtra(EXTRA_EXTERNAL_APP)
                val keepAwake = intent.getBooleanExtra(EXTRA_KEEP_AWAKE, true)

                _workState.value = BackgroundWorkState(
                    isRunning = true,
                    taskTitle = title,
                    detail = detail,
                    waitingForExternalApp = externalApp
                )
                if (keepAwake) acquireWakeLock() else releaseWakeLock()
                startForegroundCompat(buildNotification(title, detail))
                return START_NOT_STICKY
            }
            else -> {
                stopAndClear(startId)
                return START_NOT_STICKY
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+ dataSync foreground service limit reached: release WakeLock and stop cleanly to avoid crash.
        releaseWakeLock()
        _workState.value = BackgroundWorkState()
        RavanNotifier.notifyCompleted(
            this,
            "RAVAN Background Work Paused",
            "Android's background time limit was reached. Open RAVAN to resume."
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    private fun stopAndClear(startId: Int) {
        releaseWakeLock()
        _workState.value = BackgroundWorkState()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        releaseWakeLock()
        _workState.value = BackgroundWorkState()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RAVAN::BackgroundWorkLock").apply {
            setReferenceCounted(false)
            acquire(MAX_WAKE_LOCK_MS)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun buildNotification(title: String, detail: String): Notification {
        ensureChannel(this)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = Intent(this, RavanBackgroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            NOTIFICATION_ID + 1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "ravan_background_work_channel"
        private const val NOTIFICATION_ID = 5301
        private const val MAX_WAKE_LOCK_MS = 30L * 60L * 1000L // 30 minutes max safety cap

        private const val ACTION_START_OR_UPDATE = "com.example.ravan.BG_START_OR_UPDATE"
        private const val ACTION_COMPLETE = "com.example.ravan.BG_COMPLETE"
        private const val ACTION_STOP = "com.example.ravan.BG_STOP"

        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_DETAIL = "extra_detail"
        private const val EXTRA_EXTERNAL_APP = "extra_external_app"
        private const val EXTRA_KEEP_AWAKE = "extra_keep_awake"

        private val _workState = MutableStateFlow(BackgroundWorkState())
        val workState: StateFlow<BackgroundWorkState> = _workState.asStateFlow()

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(NotificationManager::class.java) ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "RAVAN Background Work",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps RAVAN running while the screen is off or when switching to Claude, ChatGPT, or Gemini."
                }
                mgr.createNotificationChannel(channel)
            }
        }

        fun startWork(context: Context, title: String, detail: String, keepAwake: Boolean = true) {
            val intent = Intent(context, RavanBackgroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_KEEP_AWAKE, keepAwake)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun keepAliveForExternalApp(context: Context, targetApp: String, taskTitle: String) {
            val intent = Intent(context, RavanBackgroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_TITLE, "RAVAN Companion Active ($targetApp)")
                putExtra(
                    EXTRA_DETAIL,
                    "Staying alive in background for \"${taskTitle.take(70)}\". Share or copy the reply back to RAVAN to finish."
                )
                putExtra(EXTRA_EXTERNAL_APP, targetApp)
                putExtra(EXTRA_KEEP_AWAKE, true)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun completeWork(context: Context, title: String, summary: String) {
            if (!_workState.value.isRunning) {
                RavanNotifier.notifyCompleted(context, title, summary)
                return
            }
            val intent = Intent(context, RavanBackgroundService::class.java).apply {
                action = ACTION_COMPLETE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, summary)
            }
            runCatching { context.startService(intent) }
                .onFailure { RavanNotifier.notifyCompleted(context, title, summary) }
        }

        fun stop(context: Context) {
            if (!_workState.value.isRunning) return
            val intent = Intent(context, RavanBackgroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
