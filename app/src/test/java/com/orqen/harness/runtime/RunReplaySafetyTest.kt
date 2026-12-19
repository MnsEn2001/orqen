package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Test

class RunReplaySafetyTest {
    private val run = DurableRunKey("p", "c", "t", "r")

    @Test fun onlyAnObservedSameSessionCompletionClearsAnUnknownEffect() {
        fun row(seq: Long, session: String, kind: String, name: String) =
            DurableAgentEvent("e-$seq", seq, run, session, kind, "tool", name, seq)
        val write = row(1, "old", "tool_started", "Bash")
        val unrelated = row(2, "new", "tool_completed", "Bash")
        assertTrue(RunReplaySafety.hasUnresolvedNativeMutation(listOf(write, unrelated)))
        assertFalse(RunReplaySafety.hasUnresolvedNativeMutation(listOf(write, row(3, "old", "tool_completed", "Bash"))))
        assertFalse(RunReplaySafety.hasUnresolvedNativeMutation(listOf(row(1, "old", "tool_started", "Read"))))
    }
}
