package com.aaftab.orion

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalesTest {
    @Test fun listsOnlyReportedTargetLocalesOnce() {
        assertEquals("en-IN, ur-PK", supportedLocales(listOf("ur-PK", "en-IN", "en-IN", "fr-FR")))
    }

    @Test fun neverInfersSupportFromAnotherRegion() {
        assertEquals("", supportedLocales(listOf("en-GB")))
    }
}
