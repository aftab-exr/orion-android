package com.aaftab.orion

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ModelTest {
    @Test fun matchesPublishedKeywordsAndDefault() {
        val cache = File("../.tools/kws")
        val assets = cache.resolve("assets/wake")
        val encoder = assets.resolve("scores.txt").useLines { WakePhrase.parseScores(it) }
        val phrases = cache.resolve("keywords_raw.txt").readLines()
        val expected = cache.resolve("keywords.txt").readLines()
        assertEquals(9, phrases.size)
        assertEquals(expected, phrases.map { encoder.encode(it) })
        assertEquals(assets.resolve("base.txt").readText().trim(), encoder.encode("Orion") + " @default")
        assertNotEquals(encoder.encode("Orion"), encoder.encode("Blue Planet"))
        assertNotNull(encoder.encode("Blue Planet"))
    }
}
