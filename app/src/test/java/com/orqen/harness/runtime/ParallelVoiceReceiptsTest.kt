package com.orqen.harness.runtime

import com.orqen.harness.model.RuntimeEvent
import org.junit.Assert.*
import org.junit.Test

class ParallelVoiceReceiptsTest {
    @Test fun failureRetainsEvidenceAndUnknownIsNotSuccess() {
        val started = appendParallelToolReceipt(emptyList(), RuntimeEvent.ToolStarted("run", "read_file", "src/Main.kt"), 20)
        assertFalse(started.single().isComplete)
        assertNull(started.single().executionSucceeded)
        val failed = appendParallelToolReceipt(started, RuntimeEvent.ToolCompleted("run", "read_file", "Missing file", false), 32)
        assertEquals(1, failed.size)
        assertEquals(false, failed.single().executionSucceeded)
        assertTrue(failed.single().detail.contains("Missing file"))
        assertEquals(12L, failed.single().toolDurationMillis)
        val unknown = appendParallelToolReceipt(failed, RuntimeEvent.ToolCompleted("run", "other", "Returned", null))
        assertNull(unknown.last().executionSucceeded)
    }
}
