package com.imageguard.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockPolicyTest {

    @Test fun codesLookRightAndDiffer() {
        val a = UnlockPolicy.newCode()
        val b = UnlockPolicy.newCode()
        assertTrue(a, Regex("^[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}$").matches(a))
        assertFalse(a.any { it in "01OIL" })
        assertNotEquals(a, b)
    }

    @Test fun matchingIgnoresCaseSpacesAndDashes() {
        assertTrue(UnlockPolicy.matches("K7QM-3XPA-HW9D", "k7qm 3xpa hw9d"))
        assertTrue(UnlockPolicy.matches("K7QM-3XPA-HW9D", "K7QM3XPAHW9D"))
        assertFalse(UnlockPolicy.matches("K7QM-3XPA-HW9D", "K7QM-3XPA-HW9E"))
        assertFalse(UnlockPolicy.matches(null, "anything"))
        assertFalse(UnlockPolicy.matches("", ""))
        assertFalse(UnlockPolicy.matches("K7QM-3XPA-HW9D", ""))
    }

    @Test fun codeOnlyRevealedAfterSevenDays() {
        val t = 1_800_000_000_000L
        assertFalse(UnlockPolicy.canReveal(0L, t))
        assertFalse(UnlockPolicy.canReveal(t, t))
        assertFalse(UnlockPolicy.canReveal(t, t + UnlockPolicy.WAIT_MS - 1))
        assertTrue(UnlockPolicy.canReveal(t, t + UnlockPolicy.WAIT_MS))
        assertEquals(7L * 24 * 3600 * 1000, UnlockPolicy.WAIT_MS)
    }

    @Test fun thresholdCanOnlyGetStricterWhileLocked() {
        assertEquals(0.5f, UnlockPolicy.allowedThreshold(true, 0.6f, 0.5f))
        assertEquals(0.6f, UnlockPolicy.allowedThreshold(true, 0.6f, 0.8f))
        assertEquals(0.8f, UnlockPolicy.allowedThreshold(false, 0.6f, 0.8f))
    }
}
