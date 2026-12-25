package com.aaftab.orion

import org.junit.Assert.*
import org.junit.Test

class MonitorGateTest {
    @Test fun requiresVisibleConsentAndSuccessfulPreview() {
        val gate = MonitorGate()
        assertNull(gate.request(null, "Orion", true, true))
        assertNull(gate.request("Orion", "Blue Planet", true, true))
        assertNull(gate.request("Orion", "Orion", false, true))
        assertNull(gate.request("Orion", "Orion", true, false))
    }

    @Test fun cannotReplayOrRestartAfterProcessDeath() {
        val gate = MonitorGate()
        val token = gate.request("Orion", "Orion", true, true)!!
        assertNull(gate.request("Orion", "Orion", true, true))
        assertFalse(MonitorGate().consume(token))
        assertTrue(gate.consume(token))
        assertFalse(gate.consume(token))
    }

    @Test fun stopInvalidatesPendingStartWithoutConsumingItsReplacement() {
        val gate = MonitorGate()
        val first = gate.request("Orion", "Orion", true, true)!!
        gate.cancel()
        val second = gate.request("Blue Planet", "Blue Planet", true, true)!!
        assertFalse(gate.consume(first))
        assertTrue(gate.consume(second))
    }
}
