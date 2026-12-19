package com.orqen.harness.cloud

import com.orqen.harness.runtime.GameProjectMarkers
import com.orqen.harness.runtime.GodotAndroidStarter
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS

/** Read-only Actions view. A successful run does not certify an APK for installation. */
internal object GodotBuildMonitor {
    fun isAvailable(root: File): Boolean = GameProjectMarkers.hasGodotEntry(root) &&
        listOf(".github", ".github/workflows").all { Files.isDirectory(File(root, it).toPath(), NOFOLLOW_LINKS) } &&
        Files.isRegularFile(File(root, GodotAndroidStarter.WORKFLOW_PATH).toPath(), NOFOLLOW_LINKS)

    fun find(api: GitHubApi, token: String, repo: ProjectRepository): GodotBuildStatus {
        val workflowId = api.workflowId(token, repo.fullName, GodotAndroidStarter.WORKFLOW_PATH)
            ?.takeIf { it > 0 } ?: return GodotBuildStatus(workflowPublished = false)
        val sha = repo.lastPushedSha?.takeIf { CloudArtifactProof.exactCommit(it, it) }
        fun newest(runs: List<GitHubWorkflowRun>, expected: String?) =
            runs.asSequence().filter {
                it.workflowId == workflowId && it.id > 0 && CloudArtifactProof.exactCommit(it.headSha, it.headSha) &&
                    (expected == null || CloudArtifactProof.exactCommit(expected, it.headSha))
            }.maxWithOrNull(compareBy<GitHubWorkflowRun> { it.id }.thenBy { it.runAttempt })

        val exact = sha?.let { newest(api.workflowRuns(token, repo.fullName, workflowId, it), it) }
        val visible = exact ?: newest(api.latestWorkflowRuns(token, repo.fullName, workflowId, repo.defaultBranch), null)
        return GodotBuildStatus(workflowPublished = true, run = visible, trackedCommit = sha)
    }
}

internal data class GodotBuildStatus(
    val workflowPublished: Boolean,
    val run: GitHubWorkflowRun? = null,
    val trackedCommit: String? = null,
) {
    val showsOlderRun: Boolean get() = trackedCommit != null && run != null &&
        !CloudArtifactProof.exactCommit(run.headSha, trackedCommit)
}
