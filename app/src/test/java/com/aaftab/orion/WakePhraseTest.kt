package com.aaftab.orion

import org.junit.Assert.*
import org.junit.Test

class WakePhraseTest {
    private val phrase = WakePhrase(mapOf("▁OR" to -1.0, "ION" to -2.0,
        "▁O" to -1.0, "RION" to -6.0, "▁HEY" to -3.0))

    @Test fun scoreAndSpacing() {
        assertEquals("▁OR ION", phrase.encode(WakePhrase.DEFAULT))
        assertEquals("▁HEY ▁OR ION", phrase.encode(" hey  ORION "))
    }

    @Test fun rejectsInjectionAndUnknownPieces() {
        for (invalid in listOf("", "Or", "ORION/ORION", "Orion @other", "ORION\nORION",
            "HEY HEY HEY ORION", "12345", "ORION X", "HELLO", "UNLISTED", "اوریون")) {
            assertNull(invalid, phrase.encode(invalid))
        }
    }
}
