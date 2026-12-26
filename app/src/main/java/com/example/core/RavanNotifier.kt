package com.example.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Local-only Android notification manager for RAVAN Task Automation.
 * Sends real system notifications when:
 * - An automated blueprint run completes
 * - A serious problem occurs
 * - User permission / choice is required to continue
 * - A structured handoff prompt for Gemini/ChatGPT/other apps is ready
 */
object RavanNotifier {
    const val CHANNEL_ID = "ravan_automation_channel"
    const val EXTRA_OPEN_ROUTE = "extra_open_route"

    private const val NOTIF_ID_COMPLETE = 5201
    private const val NOTIF_ID_ALERT = 5202
    private const val NOTIF_ID_HANDOFF = 5203

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "RAVAN Task Automation",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts for completed runs, serious problems, permission gates, and external AI handoffs"
                enableVibration(true)
            }
            mgr.createNotificationChannel(channel)
        }
    }

    private fun openTasksPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_ROUTE, "tasks")
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    fun notifyCompleted(context: Context, title: String, summary: String): Boolean {
        if (!hasPermission(context)) return false
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openTasksPendingIntent(context, NOTIF_ID_COMPLETE))
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID_COMPLETE, notification)
        return true
    }

    fun notifyPermissionOrProblem(context: Context, title: String, detail: String): Boolean {
        if (!hasPermission(context)) return false
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openTasksPendingIntent(context, NOTIF_ID_ALERT))
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID_ALERT, notification)
        return true
    }

    fun notifyHandoffReady(context: Context, targetApp: String, stepTitle: String): Boolean {
        if (!hasPermission(context)) return false
        ensureChannel(context)
        val body = "Prompt copied & ready for $targetApp: \"${stepTitle.take(80)}\". Share the reply back to RAVAN to mark complete."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("RAVAN Handoff Ready ($targetApp)")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openTasksPendingIntent(context, NOTIF_ID_HANDOFF))
            .build()
        context.getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID_HANDOFF, notification)
        return true
    }
}
