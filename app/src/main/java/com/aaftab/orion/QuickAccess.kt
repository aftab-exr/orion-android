package com.aaftab.orion

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val preferences = Appearance(context)
        if (preferences.quickAccess) QuickAccess.show(preferences.localize(context))
    }
}

// A static shortcut has no live service, microphone, timer or command payload.
object QuickAccess {
    private const val CHANNEL = "quick_access"
    private const val ID = 62

    fun allowed(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun show(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!allowed(context)) return false
        return try {
            manager.createNotificationChannel(NotificationChannel(
                CHANNEL, context.getString(R.string.quick_access), NotificationManager.IMPORTANCE_LOW
            ).apply { setShowBadge(false) })
            val open = PendingIntent.getActivity(context, ID,
                Intent(context, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val notification = Notification.Builder(context, CHANNEL)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(context.getString(R.string.quick_open))
                .setContentIntent(open)
                .setSmallIcon(R.drawable.ring)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .build()
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
            manager.notify(ID, notification)
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    fun hide(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(ID)
    }
}
