package com.aaftab.orion

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.content.pm.PackageManager
import android.view.WindowInsets
import android.view.WindowManager
import com.aaftab.orion.databinding.AssistantBinding
import com.aaftab.orion.databinding.WakeBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class WakePanel(private val activity: AssistantActivity, ui: AssistantBinding) {
    companion object {
        val localEnglish = true
        val continuous get() = WakeService.continuous
        fun take(context: Context) = WakeService.pending.take(
            continuous && OrionAssistantService.active != null && WakeService.allowed(context) && WakeService.unlocked(context), android.os.SystemClock.elapsedRealtime())

        suspend fun once(context: Context, ready: () -> Unit): String {
            var text = ""
            WakeDetector.commands(context, ready, { WakeService.unlocked(context) }) {
                text = it
                true
            }
            return text
        }

        fun endMonitoring(context: Context) {
            WakeService.clearCommands()
            WakeService.gate.cancel()
            context.stopService(Intent(context, WakeService::class.java))
            WakeService.status.value = 0
        }
    }

    private val scope = MainScope()
    private val prefs = activity.getSharedPreferences("wake", Context.MODE_PRIVATE)
    private val view = WakeBinding.inflate(activity.layoutInflater, ui.controls, true)
    private var preview: Job? = null

    init {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        ui.wakeStatus.setText(R.string.wake_title)
        showSelected()
        scope.launch {
            WakeService.status.collect { message ->
                val running = continuous || message == R.string.wake_loading || message == R.string.monitor_running
                view.hands.setText(if (continuous) R.string.stop else R.string.hands_start)
                view.hands.isEnabled = !running || continuous
                view.monitor.isEnabled = !continuous
                view.monitor.setText(if (running && !continuous) R.string.monitor_stop else R.string.monitor_start)
                view.preview.isEnabled = !running
                view.reset.isEnabled = !running
                view.phrase.isEnabled = !running
                if (message != 0) view.feedback.setText(message) else view.feedback.text = ""
            }
        }
        view.hands.setOnClickListener {
            if (continuous) endMonitoring(activity) else monitor(true)
        }
        view.monitor.setOnClickListener {
            if (!view.preview.isEnabled) endMonitoring(activity) else monitor()
        }
        view.reset.setOnClickListener {
            prefs.edit().remove("phrase").apply()
            showSelected()
            view.feedback.text = ""
        }
        view.preview.setOnClickListener {
            if (preview != null) pause() else startPreview()
        }
    }

    private fun showSelected() {
        val phrase = prefs.getString("phrase", null) ?: WakePhrase.DEFAULT
        view.selected.text = activity.getString(R.string.wake_active, phrase)
        view.phrase.setText(phrase)
    }

    private fun busy(value: Boolean) {
        view.hands.isEnabled = !value
        view.monitor.isEnabled = !value
        view.phrase.isEnabled = !value
        view.reset.isEnabled = !value
        view.preview.setText(if (value) R.string.stop else R.string.wake_preview)
    }

    fun pause() {
        preview?.cancel()
        preview = null
        if (view.preview.isEnabled) {
            busy(false)
            view.feedback.text = ""
        }
    }

    fun close() = scope.cancel()

    private fun monitor(hands: Boolean = false) {
        if (hands && OrionAssistantService.active == null) {
            view.feedback.setText(R.string.hands_role)
            return
        }
        if (hands && activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 40)
            return
        }
        val saved = if (hands) "commands" else prefs.getString("phrase", null)
        val shown = if (hands) "commands" else view.phrase.text.toString()
        if (saved == null || saved != shown) {
            view.feedback.setText(R.string.monitor_preview)
            return
        }
        if (!WakeService.allowed(activity)) {
            if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
            } else view.feedback.setText(R.string.monitor_permission)
            return
        }
        val token = WakeService.gate.request(saved, shown, activity.hasWindowFocus(),
            WakeService.allowed(activity)) ?: return
        WakeService.continuous = hands
        WakeService.status.value = R.string.wake_loading
        runCatching {
            activity.startForegroundService(Intent(activity, WakeService::class.java)
                .putExtra(WakeService.TOKEN, token)) ?: error("Service unavailable")
        }.onFailure {
            WakeService.gate.cancel()
            WakeService.clearCommands()
            WakeService.status.value = R.string.wake_failed
        }
    }

    private fun startPreview() {
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 40)
            return
        }
        activity.window.insetsController?.hide(WindowInsets.Type.ime())
        val phrase = view.phrase.text.toString().trim().replace(Regex(" +"), " ")
        busy(true)
        view.feedback.setText(R.string.wake_loading)
        preview = scope.launch {
            val result = withTimeoutOrNull(12_000) {
                WakeDetector.listen(activity.applicationContext, phrase) {
                    view.feedback.text = activity.getString(R.string.wake_say, phrase)
                }
            }
            view.feedback.setText(when (result) {
                Detection.INVALID -> R.string.wake_invalid
                Detection.UNAVAILABLE -> R.string.wake_failed
                Detection.MATCH -> {
                    prefs.edit().putString("phrase", phrase).apply()
                    showSelected()
                    R.string.wake_success
                }
                null -> R.string.wake_timeout
            })
            preview = null
            busy(false)
        }
    }
}
