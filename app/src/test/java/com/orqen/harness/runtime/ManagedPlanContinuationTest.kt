package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Test

class ManagedPlanContinuationTest {
    @Test fun verifiedProgressAllowsMoreThanOnePrematureFinal() {
        val policy = ManagedPlanContinuation()
        repeat(8) {
            assertTrue(policy.tryContinue())
            policy.recordProgress()
        }
    }

    @Test fun noProgressAndGlobalLimitsCannotBeBypassed() {
        val policy = ManagedPlanContinuation(maxConsecutive = 3, maxTotal = 5)
        repeat(3) { assertTrue(policy.tryContinue()) }
        assertFalse(policy.tryContinue())
        policy.recordProgress()
        assertTrue(policy.tryContinue())
        policy.recordProgress()
        assertTrue(policy.tryContinue())
        policy.recordProgress()
        assertFalse(policy.tryContinue())
    }
}
