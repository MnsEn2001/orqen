package com.orqen.harness.runtime

import org.junit.Assert.assertEquals
import org.junit.Test

class ParallelCompletionPolicyTest {
    private fun decide(
        fileOnly: Boolean = true,
        changed: Boolean = false,
        outstanding: Boolean = false,
        rejected: Boolean = false,
        failed: Boolean = false,
        interrupted: Boolean = false,
    ) = parallelCompletion(fileOnly, changed, outstanding, rejected, failed, interrupted)

    @Test fun ordinaryFileOnlyReplyIsNotFalselyUnverified() {
        assertEquals(ParallelCompletion.REPLIED, decide())
    }

    @Test fun savedChangesAreNotAnExecutedVerification() {
        assertEquals(ParallelCompletion.UNVERIFIED, decide(changed = true))
    }

    @Test fun trustOpenPlanOrRejectedRuntimeVerificationNotReplyText() {
        assertEquals(ParallelCompletion.BLOCKED, decide(outstanding = true))
        assertEquals(ParallelCompletion.BLOCKED, decide(changed = true, rejected = true))
    }

    @Test fun transportFailureAndInterruptionRemainDistinct() {
        assertEquals(ParallelCompletion.FAILED, decide(failed = true))
        assertEquals(ParallelCompletion.INTERRUPTED, decide(outstanding = true, interrupted = true))
    }
}
