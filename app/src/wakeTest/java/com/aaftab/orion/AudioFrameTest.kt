package com.aaftab.orion

import org.junit.Assert.*
import org.junit.Test

class AudioFrameTest {
    @Test fun repeatedShortReadsReuseStorageAndExcludeStaleSamples() {
        val frame = AudioFrame()
        val input = shortArrayOf(-32768, 16384, 17)
        val first = frame.convert(input, 2)
        assertArrayEquals(floatArrayOf(-1f, 0.5f), first, 0f)
        frame.clear()
        assertArrayEquals(FloatArray(2), first, 0f)
        input[0] = 8192
        assertSame(first, frame.convert(input, 2))
        assertEquals(0.25f, first[0], 0f)
        val shorter = frame.convert(input, 1)
        assertArrayEquals(FloatArray(2), first, 0f)
        assertArrayEquals(floatArrayOf(0.25f), shorter, 0f)
        frame.clear()
        assertEquals(0f, shorter[0], 0f)
    }
}
