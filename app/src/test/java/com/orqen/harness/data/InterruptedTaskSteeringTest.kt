package com.orqen.harness.data

import org.junit.Assert.*
import org.junit.Test

class InterruptedTaskSteeringTest {
    private val checkpoint = TaskCheckpoint(
        "saved-task", "project", "chat", "CLAUDE_CODE", "model",
        originalPrompt = "Original request", phase = TaskPhase.BLOCKED,
        completedSteps = listOf("A completed step"),
        pendingToolCalls = listOf("An uncertain operation"),
        workflowRunId = 123, workflowRunAttempt = 2, retryCount = 3,
        attempts = 2, startedAtMillis = 42,
    )

    @Test fun extraInstructionsSurviveRecoveryUnderTheSameTaskId() {
        val first = InterruptedTaskSteering.append(checkpoint, "Attach more details", "chosen-skill",
            "old-build", "last draft summary", now = 80)
        val restored = TaskCheckpoint.fromJson(first.toJson())!!
        val second = InterruptedTaskSteering.append(restored, "Use the second option instead", null, now = 90)
        val resumed = InterruptedTaskSteering.resume(second, 100)
        assertEquals(checkpoint.taskId, resumed.taskId)
        assertEquals(checkpoint.retryCount, resumed.retryCount)
        assertEquals(checkpoint.startedAtMillis, resumed.startedAtMillis)
        assertEquals(checkpoint.attempts + 1, resumed.attempts)
        assertEquals("chosen-skill", resumed.resumeSelectedSkill)
        assertNull(resumed.workflowRunId)
        assertNull(resumed.workflowRunAttempt)
        val prompt = InterruptedTaskSteering.prompt(resumed)
        listOf(checkpoint.originalPrompt, "last draft summary", "A completed step", "An uncertain operation").forEach {
            assertTrue(prompt.contains(it))
        }
        assertTrue(prompt.indexOf("Attach more details") < prompt.indexOf("Use the second option instead"))
    }

    @Test fun onlyExactUnfinishedChatMayReceiveAContinuation() {
        assertTrue(InterruptedTaskSteering.owns(checkpoint, "project", "chat"))
        assertFalse(InterruptedTaskSteering.owns(checkpoint, "other", "chat"))
        assertFalse(InterruptedTaskSteering.owns(checkpoint, "project", "other"))
        listOf(TaskPhase.DONE, TaskPhase.CANCELLED, TaskPhase.ARTIFACT_VERIFIED).forEach {
            assertFalse(InterruptedTaskSteering.owns(checkpoint.copy(phase = it), "project", "chat"))
        }
        assertFalse(InterruptedTaskSteering.owns(checkpoint.copy(apkReady = true), "project", "chat"))
    }
}
