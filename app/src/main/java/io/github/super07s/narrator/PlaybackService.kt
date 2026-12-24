package io.github.super07s.narrator

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder

/**
 * Keeps Narrator running while it reads, with play/pause, pick and close in
 * the notification.
 */
class PlaybackService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.notify_channel), NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false)
        })
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        fun action(icon: Int, label: Int, what: String) = Notification.Action.Builder(
            Icon.createWithResource(this, icon), getString(label),
            PendingIntent.getBroadcast(this, what.hashCode(), Intent(this, ActionReceiver::class.java).setAction(what), PendingIntent.FLAG_IMMUTABLE),
        ).build()
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notify_reading))
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(action(R.drawable.ic_play_pause, R.string.action_play_pause, ACTION_TOGGLE))
            .addAction(action(R.drawable.ic_pick, R.string.action_pick, ACTION_PICK))
            .addAction(action(R.drawable.ic_close, R.string.action_close, ACTION_CLOSE))
            .setStyle(Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2))
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(ID, n)
        } catch (_: Exception) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        const val CHANNEL = "reading"
        const val ID = 1
        const val ACTION_TOGGLE = "io.github.super07s.narrator.TOGGLE"
        const val ACTION_PICK = "io.github.super07s.narrator.PICK"
        const val ACTION_CLOSE = "io.github.super07s.narrator.CLOSE"

        fun start(ctx: Context) {
            try {
                ctx.startForegroundService(Intent(ctx, PlaybackService::class.java))
            } catch (_: Exception) {
                // Reading still works; there's just no notification.
            }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, PlaybackService::class.java))
        }
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val n = NarratorApp.instance.narrator
        when (intent.action) {
            PlaybackService.ACTION_TOGGLE -> n.togglePlay()
            PlaybackService.ACTION_PICK -> {
                // close the notification shade so the picture shows the app
                if (Build.VERSION.SDK_INT >= 31) NarratorAccessibility.instance?.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                n.startPick(450)
            }
            PlaybackService.ACTION_CLOSE -> n.closePlayer()
        }
    }
}
