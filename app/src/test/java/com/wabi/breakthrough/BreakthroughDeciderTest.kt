package com.wabi.breakthrough

import org.junit.Assert.assertEquals
import org.junit.Test

class BreakthroughDeciderTest {
    private val now = 1_700_000_000_000L

    @Test
    fun focusOffRingsForAnyone() {
        val decision = BreakthroughDecider.decide("9000000001", false, 0L, now, focusOn = false)
        assertEquals(BreakthroughAction.RING, decision.action)
        assertEquals("focus_off", decision.reasonCode)
    }

    @Test
    fun vipRingsThroughInFocus() {
        val decision = BreakthroughDecider.decide("9000000001", true, 0L, now, focusOn = true)
        assertEquals(BreakthroughAction.RING, decision.action)
        assertEquals("vip", decision.reasonCode)
    }

    @Test
    fun repeatCallerWithinThreeMinutesRings() {
        val decision = BreakthroughDecider.decide(
            "9000000001", false, now - 60_000L, now, focusOn = true
        )
        assertEquals(BreakthroughAction.RING, decision.action)
        assertEquals("repeat", decision.reasonCode)
    }

    @Test
    fun repeatCallerExactlyAtWindowEdgeRings() {
        val decision = BreakthroughDecider.decide(
            "9000000001", false, now - BreakthroughDecider.REPEAT_WINDOW_MS, now, focusOn = true
        )
        assertEquals(BreakthroughAction.RING, decision.action)
        assertEquals("repeat", decision.reasonCode)
    }

    @Test
    fun repeatCallerAfterWindowIsSilenced() {
        val decision = BreakthroughDecider.decide(
            "9000000001", false, now - BreakthroughDecider.REPEAT_WINDOW_MS - 1L, now, focusOn = true
        )
        assertEquals(BreakthroughAction.SILENCE, decision.action)
        assertEquals("unknown", decision.reasonCode)
    }

    @Test
    fun unknownCallerIsSilencedInFocus() {
        val decision = BreakthroughDecider.decide("9000000001", false, 0L, now, focusOn = true)
        assertEquals(BreakthroughAction.SILENCE, decision.action)
        assertEquals("unknown", decision.reasonCode)
    }

    @Test
    fun withheldNumberIsSilencedInFocus() {
        val decision = BreakthroughDecider.decide("", false, 0L, now, focusOn = true)
        assertEquals(BreakthroughAction.SILENCE, decision.action)
        assertEquals("withheld", decision.reasonCode)
    }

    @Test
    fun canonicalStripsCountryCodeAndFormatting() {
        assertEquals("9876543210", BreakthroughDecider.canonical("+91 98765 43210"))
        assertEquals("9876543210", BreakthroughDecider.canonical("09876543210"))
        assertEquals("9876543210", BreakthroughDecider.canonical("9876543210"))
        assertEquals("", BreakthroughDecider.canonical(""))
    }
}
