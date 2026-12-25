package com.aaftab.orion

import org.junit.Assert.*
import org.junit.Test

class SpokenCommandTest {
    @Test fun onlyLocalCommandsAndOnce() {
        val slot = SpokenCommand()
        for (input in listOf("another ordinary day", "open", "never open youtube", "search for saturn"))
            assertFalse(slot.offer(input, 0))
        assertTrue(slot.offer("open youtube", 1))
        assertFalse(slot.offer("call someone", 2))
        assertEquals("open youtube", slot.take(true, 3))
        assertNull(slot.take(true, 4))
    }

    @Test fun lockStopAndExpiryDiscardSpeech() {
        val slot = SpokenCommand()
        assertTrue(slot.offer("call someone on speaker", 0))
        assertNull(slot.take(false, 1))
        assertNull(slot.take(true, 2))
        assertTrue(slot.offer("open free fire", 10))
        assertNull(slot.take(true, 5010))
        assertTrue(slot.offer("open calculator", 6000))
        slot.clear()
        assertNull(slot.take(true, 6001))
    }
}
