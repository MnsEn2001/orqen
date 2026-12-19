package com.orqen.harness.cloud

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Native, explicitly requested fallback. Never commits, pushes, or dispatches on polling. */
internal class RemoteWorkflowStart(private val api: GitHubApi, private val store: CloudBuildStore) {
    data class Result(val runId: Long? = null, val blocker: RemoteExecutionBlocker? = null)
    suspend fun start(
        token: String,
        repository: ProjectRepository,
        workflowId: Long,
        verifiedLocalSha: suspend () -> String?,
    ): Result = mutex.withLock {
        val sha = repository.lastPushedSha
            ?: return@withLock Result(blocker = RemoteExecutionBlocker.REQUEST_REJECTED)
        if (!CloudArtifactProof.exactCommit(verifiedLocalSha(), sha) ||
            !CloudArtifactProof.exactCommit(api.branchHead(token, repository.fullName, repository.defaultBranch), sha))
            return@withLock Result(blocker = RemoteExecutionBlocker.REQUEST_REJECTED)
        api.workflowRuns(token, repository.fullName, workflowId, sha)
            .filter { it.id > 0 && it.workflowId == workflowId && CloudArtifactProof.exactCommit(it.headSha, sha) }
            .maxByOrNull { it.id }?.let { return@withLock Result(it.id) }
        if (!store.reserveRemoteDispatch(repository.fullName, workflowId, sha))
            return@withLock Result(blocker = RemoteExecutionBlocker.CHECK_STATUS)
        try {
            Result(api.dispatchTrackedWorkflow(token, repository.fullName, workflowId, repository.defaultBranch))
        } catch (denied: GitHubApiException) {
            // Only definite request rejection can allow a future manual attempt.
            if (denied.statusCode in setOf(401, 403, 404, 422, 429))
                store.releaseRemoteDispatch(repository.fullName, workflowId, sha)
            Result(blocker = RemoteExecutionBlocker.from(denied))
        }
        // IO failure or process death may occur after the server accepted dispatch. Keep receipt.
    }
    private companion object { val mutex = Mutex() }
}
