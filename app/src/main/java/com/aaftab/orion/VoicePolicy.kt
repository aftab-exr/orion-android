package com.aaftab.orion

import java.util.Locale

enum class Language(vararg val tags: String) {
    ENGLISH("en-IN", "en-US"), HINDI("hi-IN"), URDU("ur-IN", "ur-PK"),
    HINGLISH("en-IN", "hi-IN", "en-US");

    fun installed(available: Collection<String>): String? {
        val tagsOnDevice = available.map { Locale.forLanguageTag(it.replace('_', '-')).toLanguageTag() }
        return tags.firstOrNull { it in tagsOnDevice }
            ?: tags.firstNotNullOfOrNull { preferred ->
                tagsOnDevice.firstOrNull { it.substringBefore('-') == preferred.substringBefore('-') }
            }
    }
}

enum class Phase { IDLE, CHECKING, LISTENING, THINKING, SPEAKING, CHOICE, HANDOFF, ERROR }

// Every asynchronous callback belongs to one generation and one audio owner.
class VoiceGate {
    private var generation = 0
    fun next() = ++generation
    fun active(id: Int) = generation == id
    fun consume(id: Int): Boolean {
        if (!active(id)) return false
        next()
        return true
    }
}
