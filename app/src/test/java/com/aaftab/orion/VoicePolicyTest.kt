package com.aaftab.orion

import org.junit.Assert.*
import org.junit.Test

class VoicePolicyTest {
    @Test fun preferredInstalledLocaleWinsRegardlessOfOrder() {
        assertEquals("en-IN", Language.ENGLISH.installed(listOf("en-US", "en_in")))
        assertEquals("ur-IN", Language.URDU.installed(listOf("ur-PK", "ur-IN")))
    }

    @Test fun fallbackStaysWithinSelectedLanguage() {
        assertEquals("en-US", Language.ENGLISH.installed(listOf("en-US")))
        assertEquals("ur-PK", Language.URDU.installed(listOf("ur-PK")))
        assertNull(Language.HINDI.installed(listOf("en-IN")))
        assertEquals("en-GB", Language.ENGLISH.installed(listOf("en-GB")))
        assertEquals("en", Language.ENGLISH.installed(listOf("en")))
        assertNull(Language.URDU.installed(listOf("ar-SA")))
        assertNull(Language.URDU.installed(emptyList()))
    }

    @Test fun hinglishUsesAnInstalledPrimaryLanguage() {
        assertEquals("hi-IN", Language.HINGLISH.installed(listOf("hi-IN")))
        assertEquals("en-IN", Language.HINGLISH.installed(listOf("hi-IN", "en-IN")))
        assertNull(Language.HINGLISH.installed(listOf("ur-PK")))
    }

    @Test fun finalCallbackRunsOnce() {
        val gate = VoiceGate()
        val id = gate.next()
        assertTrue(gate.consume(id))
        assertFalse(gate.consume(id))
        assertFalse(gate.active(id))
    }

    @Test fun cancelledCallbackCannotEndNewAudioOwner() {
        val gate = VoiceGate()
        val old = gate.next()
        gate.next()
        val current = gate.next()
        assertFalse(gate.consume(old))
        assertTrue(gate.active(current))
    }
}
