package com.orqen.harness.cloud

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class InterruptedTurnPolicyTest {
    @get:Rule val dir = TemporaryFolder()

    private val pending = PendingCloudCompletion("project", "chat", "message", "task", "done")
    private val completed = CloudBuildRecord(
        projectId = "project", chatId = "chat", taskId = "task", messageId = "message",
        status = CloudBuildStatus.SUCCEEDED,
    )

    @Test fun completedAndPublishedAreNeverOfferedForResume() {
        val apk = dir.newFile().apply { writeText("already on disk") }
        val repo = "demo/app"
        val sha = "a".repeat(40)
        val digest = ArtifactExtractor.sha256(apk)
        val verified = completed.copy(repositoryFullName = repo, headSha = sha, runId = 10, workflowId = 9,
            apkPath = apk.path, apkSha256 = digest, apkSizeBytes = apk.length(),
            apkProof = CloudArtifactProof(repo, sha, 9, 10, 1, 20, digest, "b".repeat(64)))
        assertEquals(InterruptedTurnAction.SHOW_RESULT, InterruptedTurnPolicy.pendingAction(pending, verified))
        assertEquals(InterruptedTurnAction.ASK_RESUME,
            InterruptedTurnPolicy.pendingAction(pending, verified.copy(apkProof = null)))
        assertEquals(InterruptedTurnAction.CLEAR,
            InterruptedTurnPolicy.pendingAction(pending.copy(published = true), null))
        assertEquals(InterruptedTurnAction.NONE, InterruptedTurnPolicy.pendingAction(null, completed))
    }

    @Test fun interruptedBuildAndForeignApkOnlyOfferManualContinuation() {
        val apk = dir.newFile().apply { writeText("unrelated") }
        for (record in listOf(null, completed, completed.copy(taskId = "old", messageId = "old", apkPath = apk.path),
            completed.copy(chatId = "other", apkPath = apk.path),
            completed.copy(status = CloudBuildStatus.WAITING_FOR_ACTIONS, apkPath = apk.path))) {
            assertEquals(InterruptedTurnAction.ASK_RESUME, InterruptedTurnPolicy.pendingAction(pending, record))
        }
    }
}
