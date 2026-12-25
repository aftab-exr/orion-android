package com.aaftab.orion

import android.Manifest
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.PowerManager
import android.os.SystemClock
import kotlinx.coroutines.flow.collectLatest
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class WakeService : Service() {
    companion object {
        val pending = SpokenCommand()
        var continuous = false

        fun clearCommands() {
            continuous = false
            pending.clear()
        }

        fun unlocked(context: Context): Boolean {
            val keyguard = context.getSystemService(KeyguardManager::class.java) ?: return false
            return !keyguard.isDeviceLocked && !keyguard.isKeyguardLocked &&
                context.getSystemService(PowerManager::class.java)?.isInteractive == true
        }

        val gate = MonitorGate()
        const val TOKEN = "startToken"
        private const val STOP = "com.aaftab.orion.STOP_MONITOR"
        private const val CHANNEL = "wake"
        private const val ACTIVE = 40
        private const val DETECTED = 41
        val status = MutableStateFlow(0)

        fun allowed(context: Context): Boolean {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            if (Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return false
            return context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
                manager.areNotificationsEnabled() &&
                manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        }
    }

    private val scope = MainScope()
    private var worker: Job? = null
    private val notifications by lazy { getSystemService(NotificationManager::class.java)!! }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) return finishMonitoring(0)
        if (worker != null) return START_NOT_STICKY
        if (intent == null || !gate.consume(intent.getLongExtra(TOKEN, -1L))) return finishMonitoring(0)
        val phrase = if (continuous) "" else getSharedPreferences("wake", MODE_PRIVATE).getString("phrase", null)
        if (continuous && (!unlocked(this) || OrionAssistantService.active == null)) return finishMonitoring(R.string.hands_role)
        if (phrase == null || !allowed(this)) return finishMonitoring(R.string.monitor_permission)
        try {
            notifications.createNotificationChannel(NotificationChannel(CHANNEL,
                getString(R.string.monitor_channel), NotificationManager.IMPORTANCE_DEFAULT))
            notifications.cancel(DETECTED)
            startForeground(ACTIVE, notification(true), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } catch (_: RuntimeException) {
            return finishMonitoring(R.string.wake_failed)
        }
        status.value = R.string.wake_loading
        worker = if (continuous) handsFree() else scope.launch {
            val result = WakeDetector.listen(applicationContext, phrase) {
                status.value = R.string.monitor_running
            }
            if (result == Detection.MATCH && allowed(this@WakeService)) {
                val sent = runCatching { notifications.notify(DETECTED, notification(false)) }.isSuccess
                finishMonitoring(if (sent) R.string.monitor_detected else R.string.wake_failed)
            } else {
                finishMonitoring(R.string.wake_failed)
            }
        }
        scope.launch {
            // Android may allow dismissing an ongoing notification. Fail closed.
            while (worker?.isActive == true) {
                delay(2000)
                if ((continuous && OrionAssistantService.active == null) ||
                    !allowed(this@WakeService) || notifications.activeNotifications.none { it.id == ACTIVE }) {
                    finishMonitoring(R.string.monitor_permission)
                    break
                }
            }
        }
        return START_NOT_STICKY
    }

    private val screen = MutableStateFlow(false)
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screen.value = intent.action != Intent.ACTION_SCREEN_OFF && unlocked(context)
            if (!screen.value) pending.clear()
        }
    }

    private fun handsFree() = scope.launch {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        else registerReceiver(receiver, filter)
        try {
            screen.value = unlocked(this@WakeService)
            screen.collectLatest { on ->
                val context = this@WakeService
                if (!on) {
                    status.value = R.string.hands_paused
                    notifications.notify(ACTIVE, notification(true))
                    return@collectLatest
                }
                WakeDetector.commands(context, {
                    status.value = R.string.hands_live
                    notifications.notify(ACTIVE, notification(true))
                }, { screen.value && unlocked(context) }) { text ->
                    val assistant = OrionAssistantService.active
                    if (!continuous || assistant == null || !allowed(context)) return@commands true
                    val now = SystemClock.elapsedRealtime()
                    if (pending.offer(text, now)) {
                        scope.launch {
                            delay(5000)
                            pending.expire(SystemClock.elapsedRealtime())
                        }
                        runCatching { assistant.showSession(android.os.Bundle(), 0) }
                            .onFailure { pending.clear() }
                    }
                    false
                }
                if (!unlocked(context) || !screen.value) {
                    pending.clear()
                    screen.value = false
                } else finishMonitoring(R.string.wake_failed)
            }
        } finally {
            unregisterReceiver(receiver)
        }
    }

    private fun notification(active: Boolean): Notification {
        val immutable = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP), immutable)
        val builder = Notification.Builder(this, CHANNEL)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(when {
                continuous && !screen.value -> R.string.hands_paused
                continuous -> R.string.hands_live
                active -> R.string.monitor_running
                else -> R.string.monitor_detected
            }))
            .setOnlyAlertOnce(true)
            .setSmallIcon(R.drawable.ring).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(open).setOngoing(active).setAutoCancel(!active)
        if (active) {
            val stop = PendingIntent.getService(this, 1, Intent(this, WakeService::class.java)
                .setAction(STOP), immutable)
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .setDeleteIntent(stop)
                .addAction(Notification.Action.Builder(null, getString(R.string.stop), stop).build())
        } else {
            builder.setTimeoutAfter(20_000)
        }
        return builder.build()
    }

    private fun finishMonitoring(message: Int): Int {
        clearCommands()
        gate.cancel()
        worker?.cancel()
        status.value = message
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (continuous) status.value = 0
        clearCommands()
        scope.cancel()
        if (status.value == R.string.monitor_running || status.value == R.string.wake_loading) status.value = 0
        super.onDestroy()
    }
}
