package com.orqen.harness.runtime

import com.orqen.harness.data.CheckpointFileEffect
import com.orqen.harness.data.CheckpointOperation
import com.orqen.harness.data.CheckpointStatus
import com.orqen.harness.data.ResumeCheckpoint
import com.orqen.harness.data.ResumeCheckpointStore

/** Runs only inside the single owner's managed file session. Never gives a provider shell rights. */
internal class ManagedMutationLedger(
    private val checkpoints: ResumeCheckpointStore,
    private val taskKey: String,
    private val ownerRunId: String,
) {
    /**
     * The runtime serializes file actions. If a previous process died, compare the actual
     * current bytes against both states before any retry on this path can proceed.
     */
    fun reconcile(path: String, actual: () -> String): Boolean {
        val pending = checkpoints.loadForRecovery(taskKey) { it.ownerRunId != ownerRunId }
            .filter { it.status == CheckpointStatus.UNCERTAIN || it.status == CheckpointStatus.RUNNING }
            .filter { it.fileEffect?.path == path }
        for (entry in pending) {
            val expected = entry.fileEffect ?: continue
            if (entry.status == CheckpointStatus.RUNNING) return false
            val observed = actual()
            when (observed) {
                expected.after -> check(checkpoints.resolveUncertain(taskKey, entry.callId, true, "Verified current file state."))
                expected.before -> check(checkpoints.resolveUncertain(taskKey, entry.callId, false, "Verified previous file state."))
                else -> return false
            }
        }
        return true
    }

    /** This only requires fresh verification; it never replays or acknowledges a file mutation. */
    fun completedPaths(): List<String> = checkpoints.load(taskKey)
        .filter { it.operation == CheckpointOperation.FILE_EDIT && it.status == CheckpointStatus.COMPLETED }
        .mapNotNull { it.fileEffect?.path }.distinct()

    fun reserve(callId: String, tool: String, effect: CheckpointFileEffect): String? {
        val operationId = "$ownerRunId/$callId"
        return operationId.takeIf {
            checkpoints.record(taskKey, ResumeCheckpoint(
                callId = operationId,
                operation = CheckpointOperation.FILE_EDIT,
                status = CheckpointStatus.RUNNING,
                summary = "$tool: ${effect.path}",
                ownerRunId = ownerRunId,
                fileEffect = effect,
            ))
        }
    }

    fun finish(operationId: String, applied: Boolean) {
        check(checkpoints.complete(taskKey, operationId, if (applied) CheckpointStatus.COMPLETED
            else CheckpointStatus.UNCERTAIN, ownerRunId = ownerRunId))
    }
}
