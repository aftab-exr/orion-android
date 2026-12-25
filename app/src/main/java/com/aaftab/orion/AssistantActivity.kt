package com.aaftab.orion

import android.app.KeyguardManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import com.aaftab.orion.databinding.AssistantBinding

class AssistantActivity : OrionActivity() {
    private lateinit var ui: AssistantBinding
    private lateinit var wake: WakePanel
    override fun onDestroy() {
        if (::wake.isInitialized) wake.close()
        super.onDestroy()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        ui = AssistantBinding.inflate(layoutInflater)
        setContentView(ui.root)
        wake = WakePanel(this, ui)
        ui.select.setOnClickListener {
            val role = getSystemService(RoleManager::class.java)
            val requested = runCatching {
                if (role == null || !role.isRoleAvailable(RoleManager.ROLE_ASSISTANT) ||
                    role.isRoleHeld(RoleManager.ROLE_ASSISTANT)) return@runCatching false
                startActivity(role.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT))
                true
            }.getOrDefault(false)
            if (!requested) {
                runCatching { startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
                    .onFailure { ui.status.setText(R.string.assist_unavailable) }
            }
        }
    }

    override fun onPause() {
        wake.pause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        val active = VoiceInteractionService.isActiveService(
            this, ComponentName(this, OrionAssistantService::class.java)
        )
        ui.status.setText(if (active) R.string.assist_active else R.string.assist_inactive)
    }
}

class OrionAssistantService : VoiceInteractionService() {
    companion object {
        var active: OrionAssistantService? = null
            private set
    }

    override fun onShutdown() {
        if (active === this) active = null
        super.onShutdown()
    }

    override fun onReady() {
        super.onReady()
        active = this
        setDisabledShowContext(VoiceInteractionSession.SHOW_WITH_ASSIST or
            VoiceInteractionSession.SHOW_WITH_SCREENSHOT)
    }
}

class OrionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = OrionSession(this)
}

private class OrionSession(context: Context) : VoiceInteractionSession(context) {
    override fun onCreate() {
        super.onCreate()
        setUiEnabled(false)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        // Discard all supplied extras. Never start capture or execute an incoming command.
        if (context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked != false) {
            finish()
            return
        }
        runCatching { startAssistantActivity(Intent(context, MainActivity::class.java)) }
            .onFailure { finish() }
    }
}
