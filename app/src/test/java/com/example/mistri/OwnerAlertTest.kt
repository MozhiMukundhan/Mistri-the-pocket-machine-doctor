package com.example.mistri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerAlertTest {
    private val minute = 60_000L

    @Test fun waitsUntilTheProblemLasts() {
        val a = OwnerAlerts()
        assertFalse(a.problem(true, 0))
        assertFalse(a.problem(true, 9_000))
        assertTrue(a.problem(true, 10_000))
    }

    @Test fun aShortBumpSendsNothing() {
        val a = OwnerAlerts()
        assertFalse(a.problem(true, 0))
        assertFalse(a.problem(false, 5_000))
        assertFalse(a.problem(true, 11_000))
    }

    @Test fun oneMessagePerProblem() {
        val a = OwnerAlerts()
        a.problem(true, 0)
        assertTrue(a.problem(true, 10_000))
        assertFalse(a.problem(true, 20_000))
        assertFalse(a.problem(true, 90 * minute))
    }

    @Test fun aNewProblemWaitsHalfAnHour() {
        val a = OwnerAlerts()
        a.problem(true, 0)
        assertTrue(a.problem(true, 10_000))
        a.problem(false, 20_000)
        a.problem(true, 5 * minute)
        assertFalse(a.problem(true, 6 * minute))
        assertTrue(a.problem(true, 31 * minute))
    }

    @Test fun triesAgainAMinuteAfterAFailure() {
        val a = OwnerAlerts()
        a.problem(true, 0)
        assertTrue(a.problem(true, 10_000))
        a.problemFailed(12_000)
        assertFalse(a.problem(true, 30_000))
        assertTrue(a.problem(true, 12_000 + minute))
    }

    @Test fun batteryWarnsOnceUntilCharged() {
        val a = OwnerAlerts()
        assertFalse(a.battery(21, charging = false))
        assertTrue(a.battery(20, charging = false))
        assertFalse(a.battery(19, charging = false))
        assertFalse(a.battery(19, charging = true))
        assertTrue(a.battery(18, charging = false))
    }

    @Test fun batteryTriesAgainAfterAFailure() {
        val a = OwnerAlerts()
        assertTrue(a.battery(15, charging = false))
        a.batteryFailed()
        assertTrue(a.battery(14, charging = false))
    }

    @Test fun cleansPhoneNumbers() {
        assertEquals("+919876543210", cleanNumber(" +91 98765-43210 "))
        assertEquals("9876543210", cleanNumber("(98765) 43210"))
        assertNull(cleanNumber("12345"))
        assertNull(cleanNumber("98765abcde"))
        assertNull(cleanNumber("98765+43210"))
        assertNull(cleanNumber(""))
    }

    @Test fun everyLanguageHasEverySms() {
        for (lang in Lang.entries) for (kind in Sms.entries) {
            val text = smsText(lang, kind, 17)
            assertTrue("$lang $kind", text.startsWith("Mistri"))
            assertEquals("$lang $kind", kind == Sms.BATTERY, "17%" in text)
        }
    }
}
