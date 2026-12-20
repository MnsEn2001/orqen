package com.orqen.harness.cloud

internal object AndroidRebuildEvidence {
    fun matches(run: GitHubWorkflowRun, workflowId: Long, branch: String, sha: String, runId: Long? = null): Boolean =
        run.id > 0 && (runId == null || run.id == runId) && run.workflowId == workflowId &&
            run.headBranch == branch && CloudArtifactProof.exactCommit(sha, run.headSha)

    fun repairMayPublish(path: String): Boolean {
        if (path.isBlank() || path.contains('\\') || path.any(Char::isISOControl)) return false
        val parts = path.split('/')
        if (parts.any { it.isBlank() || it.startsWith('.') }) return false
        if (parts.last() in setOf("build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts")) return true
        if (parts.takeLast(2) == listOf("gradle", "libs.versions.toml")) return true
        return "src" in parts && parts.last().substringAfterLast('.') in setOf(
            "kt", "kts", "java", "xml", "aidl", "pro", "properties", "json", "txt",
        )
    }

    fun isNewAttempt(before: GitHubWorkflowRun?, after: GitHubWorkflowRun): Boolean =
        before != null && before.id == after.id && after.runAttempt > before.runAttempt
}
