package com.orqen.harness.data

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TaskCompletionGateTest {
    @get:Rule val dir = TemporaryFolder()

    private fun store() = TaskCheckpointStore(FileCheckpointStorage(dir.root))
    private fun checkpoint(phase: TaskPhase = TaskPhase.AI_RUNNING) =
        TaskCheckpoint("task", "project", "chat", "provider", "model", originalPrompt = "Build this", phase = phase)

    @Test fun detachedModelOutcomeCannotCompleteBeforeRequiredVerification() {
        val store = store()
        store.save(checkpoint())
        val gate = TaskCompletionGate(store)
        assertEquals(TaskPhase.MODEL_TURN_COMPLETED, gate.modelFinished("task")?.phase)
        assertEquals(TaskPhase.VERIFICATION_PENDING, gate.agentFinished("task", cloudVerification = true)?.phase)
        assertEquals(TaskPhase.VERIFICATION_PENDING, gate.summaryPersisted("task")?.phase)
        val reopened = TaskCompletionGate(store())
        assertEquals(TaskPhase.VERIFICATION_PENDING, reopened.artifactVerified("task", null, null)?.phase)
        val sha = "a".repeat(40)
        assertEquals(TaskPhase.CI_RUNNING, reopened.ciRunning("task", sha, 123)?.phase)
        assertEquals(TaskPhase.TESTS_PASSED, reopened.testsPassed("task", sha, 123)?.phase)
        assertEquals(TaskPhase.BUILD_PASSED, reopened.buildPassed("task", sha, 123)?.phase)
        assertEquals(TaskPhase.BUILD_PASSED, reopened.summaryPersisted("task")?.phase)
        assertEquals(TaskPhase.ARTIFACT_VERIFIED, reopened.artifactVerified("task", sha, 123)?.phase)
        assertEquals(TaskPhase.DONE, reopened.summaryPersisted("task")?.phase)
        assertEquals(TaskPhase.DONE, reopened.block("task")?.phase)
    }

    @Test fun nonCloudWorkRequiresDurableSummaryAndCancelledNeverRevives() {
        val store = store()
        store.save(checkpoint())
        val gate = TaskCompletionGate(store)
        assertEquals(TaskPhase.AI_RUNNING, gate.summaryPersisted("task")?.phase)
        assertEquals(TaskPhase.AGENT_EXECUTION_COMPLETED, gate.agentFinished("task", cloudVerification = false)?.phase)
        assertEquals(TaskPhase.DONE, gate.summaryPersisted("task")?.phase)
        store.save(checkpoint(TaskPhase.CANCELLED))
        assertEquals(TaskPhase.CANCELLED, gate.agentFinished("task", cloudVerification = false)?.phase)
        assertEquals(TaskPhase.CANCELLED, gate.artifactVerified("task", "a".repeat(40), 123, kotlinHandoff = true)?.phase)
    }

    @Test fun staleArtifactAndTestEventsCannotCompleteADifferentBuildAfterRepair() {
        val store = store()
        store.save(checkpoint(TaskPhase.VERIFICATION_PENDING))
        val gate = TaskCompletionGate(store)
        val first = "a".repeat(40)
        val repaired = "b".repeat(40)
        gate.ciRunning("task", first, 100)
        assertEquals(TaskPhase.CI_RUNNING, gate.testsPassed("task", repaired, 100)?.phase)
        assertEquals(TaskPhase.TESTS_PASSED, gate.testsPassed("task", first.uppercase(), 100)?.phase)
        assertEquals(TaskPhase.TESTS_PASSED, gate.ciRunning("task", first, 100)?.phase)
        assertEquals(first.uppercase(), gate.ciRunning("task", repaired, 100)?.commitSha)
        assertNull(gate.ciRunning("task", repaired, null)?.workflowRunId)
        gate.ciRunning("task", repaired, 120)
        assertEquals(TaskPhase.CI_RUNNING, gate.artifactVerified("task", first, 100)?.phase)
        assertEquals(TaskPhase.CI_RUNNING, gate.buildPassed("task", repaired, 100)?.phase)
        assertEquals(TaskPhase.CI_RUNNING, gate.summaryPersisted("task")?.phase)
        assertEquals(TaskPhase.ARTIFACT_VERIFIED, gate.artifactVerified("task", repaired, 120)?.phase)
        assertEquals(TaskPhase.DONE, gate.summaryPersisted("task")?.phase)
    }

    @Test fun blockedVerificationDoesNotRestartTheModel() {
        val decision = TaskResumePlanner.decide(ResumeInput(checkpoint(TaskPhase.BLOCKED)))
        assertEquals(ResumeAction.CONTINUE_CI_TRACKING, decision.action)
        assertFalse(decision.needsRuntime)
    }
}
