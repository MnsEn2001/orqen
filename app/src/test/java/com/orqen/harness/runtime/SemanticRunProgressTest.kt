package com.orqen.harness.runtime

import com.orqen.harness.model.RuntimeEvent
import org.junit.Assert.*
import org.junit.Test

class SemanticRunProgressTest {
    @Test fun streamingProvidesLivenessWithoutResettingTheRetryBudget() {
        val progress = SemanticRunProgress()
        repeat(100) {
            val delta = RuntimeEvent.AssistantDelta("run", "provider is still working".repeat(400))
            assertTrue(progress.provesLiveness(delta))
            progress.observe(delta)
        }
        assertFalse(progress.hasAdvanced(0))
        assertFalse(progress.provesLiveness(RuntimeEvent.AssistantDelta("run", " ")))
    }

    @Test fun duplicateToolEvidenceAcrossSessionsIsNotNewProgress() {
        val progress = SemanticRunProgress()
        fun run(session: String) {
            progress.observe(RuntimeEvent.ToolStarted(session, "edit_file", "app/example.kt"))
            progress.observe(RuntimeEvent.ToolCompleted(session, "edit_file", "Completed successfully"))
        }
        assertEquals(0L, progress.mark())
        run("first")
        assertTrue(progress.hasAdvanced(0))
        assertTrue(progress.needsSideEffectReview())
        val checkpoint = progress.mark()
        run("retry")
        assertFalse(progress.hasAdvanced(checkpoint))
        progress.observe(SemanticRunProgress.Kind.BUILD_ERROR_RESOLVED, "verified-run-2")
        assertTrue(progress.hasAdvanced(checkpoint))
    }

    @Test fun managedConfirmedReadAndFailedToolDoNotCreateProgress() {
        val progress = SemanticRunProgress()
        progress.observe(RuntimeEvent.ToolStarted("run", "read_file", "file.kt"))
        progress.observe(RuntimeEvent.ToolCompleted("run", "read_file", "Completed successfully"))
        assertFalse(progress.needsSideEffectReview())
        progress.observe(RuntimeEvent.ToolStarted("run", "edit_file", "file.kt"))
        progress.observe(RuntimeEvent.ToolCompleted("run", "edit_file", "Tool failed"))
        assertTrue(progress.needsSideEffectReview())
        assertFalse(progress.hasAdvanced(0))
    }
}
