package com.aaftab.orion

import com.aaftab.orion.databinding.AssistantBinding

// The standard build shows the layout's "unavailable" message and owns no microphone.
@Suppress("UNUSED_PARAMETER")
class WakePanel(activity: AssistantActivity, ui: AssistantBinding) {
    companion object { fun endMonitoring(context: android.content.Context) = Unit }
    fun pause() = Unit
    fun close() = Unit
}
