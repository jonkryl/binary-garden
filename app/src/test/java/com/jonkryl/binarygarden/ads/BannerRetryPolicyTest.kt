package com.jonkryl.binarygarden.ads

import org.junit.Assert.*
import org.junit.Test

class BannerRetryPolicyTest {
    @Test fun oneRequestInFlightAndThirtySecondFirstCooldown() {
        val policy = BannerRetryPolicy()
        assertTrue(policy.tryStart(0))
        assertFalse(policy.tryStart(1))
        assertEquals(30_000L, policy.failed(1_000))
        assertFalse(policy.tryStart(30_999))
        assertEquals(1L, policy.remainingDelay(30_999))
        assertTrue(policy.tryStart(31_000))
    }

    @Test fun repeatedFailuresPreserveBackoffAndFiveMinuteCooldown() {
        val policy = BannerRetryPolicy()
        assertTrue(policy.tryStart(0))
        assertEquals(30_000L, policy.failed(0))
        assertTrue(policy.tryStart(30_000))
        assertEquals(45_000L, policy.failed(30_000))
        assertTrue(policy.tryStart(75_000))
        assertEquals(300_000L, policy.failed(75_000))
        assertFalse(policy.tryStart(374_999))
        assertTrue(policy.tryStart(375_000))
        assertEquals(30_000L, policy.failed(375_000))
    }

    @Test fun loadedBannerNeverTriggersAnotherAppInitiatedRequest() {
        val policy = BannerRetryPolicy()
        assertTrue(policy.tryStart(0))
        policy.succeeded()
        assertNull(policy.remainingDelay(90_000))
        assertFalse(policy.tryStart(90_000))
        assertNull(policy.failed(90_000))
    }

    @Test fun returningFromBackgroundKeepsTheOriginalCooldown() {
        val policy = BannerRetryPolicy()
        assertTrue(policy.tryStart(0))
        policy.failed(2_000)
        assertEquals(20_000L, policy.remainingDelay(12_000))
        assertEquals(0L, policy.remainingDelay(42_000))
        assertTrue(policy.tryStart(42_000))
    }

    @Test fun staleFailureCannotMoveCooldownWithoutAnInFlightRequest() {
        val policy = BannerRetryPolicy()
        assertNull(policy.failed(0))
        assertTrue(policy.tryStart(0))
        assertEquals(30_000L, policy.failed(1_000))
        assertNull(policy.failed(20_000))
        assertEquals(1_000L, policy.remainingDelay(30_000))
    }
}
