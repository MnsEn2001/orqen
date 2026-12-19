package com.orqen.harness.data

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OwnerPausedTaskTest {
    @get:Rule val tmp = TemporaryFolder()
    private val initial = TaskCheckpoint("task", "project", "chat", "DEEPSEEK_HARNESS", "model",
        originalPrompt = "Apply the known fix", phase = TaskPhase.AI_RUNNING, attempts = 9,
        completedSteps = listOf("schema"), remainingSteps = listOf("tests"),
        modifiedFiles = listOf("app.kt"), projectRootPath = "")

    @Test fun pauseRoundTripsAndPreservesIdentityAndProgress() {
        val saved = initial.pauseBeforeStop("Partial summary", 400)
        val dir = tmp.newFolder()
        TaskCheckpointStore(FileCheckpointStorage(dir)).save(initial)
        TaskCheckpointStore(FileCheckpointStorage(dir)).save(saved)
        val restored = requireNotNull(TaskCheckpointStore(FileCheckpointStorage(dir)).activeForChat("project", "chat"))
        assertEquals(saved, restored)
        assertTrue(restored.pausedByOwner)
        assertEquals(initial.taskId, restored.taskId)
        assertEquals(initial.completedSteps, restored.completedSteps)
        assertEquals(initial.remainingSteps, restored.remainingSteps)
        assertEquals(initial.modifiedFiles, restored.modifiedFiles)
        assertEquals("Partial summary", restored.partialAssistantResponse)
    }

    @Test fun resumeIsAnExplicitActionEvenWithAutomaticRetryBudgetExhausted() {
        val paused = initial.pauseBeforeStop("", 400)
        assertEquals(ResumeAction.BLOCKED, TaskResumePlanner.decide(ResumeInput(paused)).action)
        assertEquals(ResumeAction.BLOCKED,
            TaskResumePlanner.decide(ResumeInput(initial, maxAttempts = 0)).action)
        assertEquals(ResumeAction.NEW_ATTEMPT_SAME_TASK,
            TaskResumePlanner.decide(ResumeInput(paused, explicitResume = true, maxAttempts = 0)).action)
        val resumed = InterruptedTaskSteering.resume(paused, 401)
        assertFalse(resumed.pausedByOwner)
        assertEquals(initial.taskId, resumed.taskId)
        assertEquals(initial.remainingSteps, resumed.remainingSteps)
    }

    @Test fun explicitResumeDoesNotRepeatLiveCancelledOrPipelineWork() {
        assertEquals(ResumeAction.REATTACH_LIVE,
            TaskResumePlanner.decide(ResumeInput(initial, runtimeLive = true, explicitResume = true)).action)
        for (phase in listOf(TaskPhase.DONE, TaskPhase.CANCELLED, TaskPhase.CI_RUNNING, TaskPhase.APK_READY)) {
            val saved = initial.copy(phase = phase)
            assertFalse(saved.pauseBeforeStop("partial", 100).pausedByOwner)
            assertFalse(TaskResumePlanner.decide(ResumeInput(saved, explicitResume = true)).needsRuntime)
        }
    }
}
