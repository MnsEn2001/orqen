package com.orqen.harness.data

/** The only writer of a successful terminal task phase. All evidence is from the app, not model prose. */
internal class TaskCompletionGate(private val store: TaskCheckpointStore) {
    fun agentFinished(taskId: String?, cloudVerification: Boolean): TaskCheckpoint? = update(taskId) {
        when (it.phase) {
            TaskPhase.PREPARING, TaskPhase.AI_RUNNING, TaskPhase.MODEL_TURN_COMPLETED, TaskPhase.RECOVERING ->
                it.copy(phase = if (cloudVerification) TaskPhase.VERIFICATION_PENDING else TaskPhase.AGENT_EXECUTION_COMPLETED)
            else -> it
        }
    }

    fun modelFinished(taskId: String?): TaskCheckpoint? = update(taskId) {
        if (it.phase == TaskPhase.AI_RUNNING) it.copy(phase = TaskPhase.MODEL_TURN_COMPLETED) else it
    }

    fun ciRunning(taskId: String?, sha: String?, runId: Long?): TaskCheckpoint? = update(taskId) {
        if (it.phase !in ciTracking || sha != null && !validSha(sha) || runId != null && runId <= 0L) {
            return@update it
        }
        val nextSha = sha ?: it.commitSha
        val newCode = it.commitSha != null && !it.commitSha.equals(nextSha, ignoreCase = true)
        // A new SHA cannot inherit an earlier run ID; a mismatched observation with
        // that same run ID is invalid, not a newly scheduled build.
        if (newCode && runId != null && runId == it.workflowRunId) return@update it
        val nextRun = if (newCode) runId else runId ?: it.workflowRunId
        // Repeated polls for the same run must not erase stronger observed evidence.
        if (it.phase in setOf(TaskPhase.TESTS_PASSED, TaskPhase.BUILD_PASSED) &&
            !newCode && nextRun == it.workflowRunId) return@update it
        it.copy(phase = TaskPhase.CI_RUNNING, commitSha = nextSha, workflowRunId = nextRun, apkReady = false)
    }

    fun testsPassed(taskId: String?, sha: String?, runId: Long?): TaskCheckpoint? = update(taskId) {
        if (it.phase == TaskPhase.CI_RUNNING && matchesExpected(it, sha, runId))
            it.copy(phase = TaskPhase.TESTS_PASSED, commitSha = sha, workflowRunId = runId) else it
    }

    fun buildPassed(taskId: String?, sha: String?, runId: Long?): TaskCheckpoint? = update(taskId) {
        if (it.phase in setOf(TaskPhase.CI_RUNNING, TaskPhase.TESTS_PASSED) && matchesExpected(it, sha, runId))
            it.copy(phase = TaskPhase.BUILD_PASSED, commitSha = sha, workflowRunId = runId) else it
    }

    /** Only after the cloud verifier confirms the exact task's APK provenance and signing. */
    fun artifactVerified(taskId: String?, sha: String?, runId: Long?, kotlinHandoff: Boolean = false): TaskCheckpoint? =
        update(taskId) {
            if (!matchesExpected(it, sha, runId)) it
            else if (it.phase in artifactEligible || kotlinHandoff && it.phase == TaskPhase.FAILED) {
                it.copy(phase = TaskPhase.ARTIFACT_VERIFIED, commitSha = sha, workflowRunId = runId, apkReady = true)
            } else it
        }

    fun block(taskId: String?): TaskCheckpoint? = update(taskId) {
        if (it.phase in artifactEligible && it.phase != TaskPhase.ARTIFACT_VERIFIED)
            it.copy(phase = TaskPhase.BLOCKED) else it
    }

    /** The transcript (or verified APK summary) must already be durably written. */
    fun summaryPersisted(taskId: String?): TaskCheckpoint? = update(taskId) {
        when (it.phase) {
            TaskPhase.AGENT_EXECUTION_COMPLETED -> it.copy(phase = TaskPhase.DONE)
            TaskPhase.ARTIFACT_VERIFIED -> if (it.apkReady && validIdentity(it.commitSha, it.workflowRunId))
                it.copy(phase = TaskPhase.DONE) else it
            else -> it
        }
    }

    private fun update(taskId: String?, reduce: (TaskCheckpoint) -> TaskCheckpoint): TaskCheckpoint? {
        return store.update(taskId ?: return null) {
            val next = reduce(it)
            if (next == it) it else next.copy(lastCheckpointAtMillis = System.currentTimeMillis())
        }
    }

    private fun matchesExpected(task: TaskCheckpoint, sha: String?, runId: Long?): Boolean =
        validIdentity(sha, runId) &&
            (task.commitSha == null || task.commitSha.equals(sha, ignoreCase = true)) &&
            (task.workflowRunId == null || task.workflowRunId == runId)

    private fun validSha(sha: String?): Boolean = sha?.matches(commitPattern) == true

    private fun validIdentity(sha: String?, runId: Long?): Boolean = validSha(sha) && runId != null && runId > 0

    companion object {
        private val commitPattern = Regex("[a-fA-F0-9]{40}")
        private val ciTracking = setOf(TaskPhase.VERIFICATION_PENDING, TaskPhase.CI_RUNNING, TaskPhase.BLOCKED,
            TaskPhase.RECOVERING, TaskPhase.TESTS_PASSED, TaskPhase.BUILD_PASSED)

        private val artifactEligible = setOf(TaskPhase.VERIFICATION_PENDING, TaskPhase.CI_RUNNING, TaskPhase.CI_SUCCEEDED,
            TaskPhase.BUILD_PASSED, TaskPhase.TESTS_PASSED, TaskPhase.APK_DOWNLOADING, TaskPhase.APK_READY,
            TaskPhase.BLOCKED, TaskPhase.ARTIFACT_VERIFIED)
    }
}
