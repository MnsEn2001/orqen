package com.orqen.harness.cloud

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CloudCompletionPolicyTest {
    @get:Rule val folder = TemporaryFolder()
    private val repo = "demo/app"
    private val head = "a".repeat(40)
    private val pending = PendingCloudCompletion(projectId = "p1", chatId = "c1", messageId = "m1", summaryText = "done")

    private fun current(): CloudBuildRecord {
        val apk = folder.newFile().apply { writeBytes(ByteArray(64) { 7 }) }
        val digest = ArtifactExtractor.sha256(apk)
        val proof = CloudArtifactProof(repo, head, 7, 42, 1, 5, digest, "b".repeat(64))
        return CloudBuildRecord("p1", chatId = "c1", status = CloudBuildStatus.SUCCEEDED,
            repositoryFullName = repo, runId = 42, headSha = head, workflowId = 7,
            apkPath = apk.absolutePath, apkSha256 = digest, apkSizeBytes = apk.length(), apkProof = proof)
    }

    @Test fun exactCurrentAndIntactApkIsReusable() {
        assertTrue(CloudCompletionPolicy.canReuseApk(current(), pending, "  ${head.uppercase()}\n", repo))
    }

    @Test fun aWrongOrAbbreviatedCommitCannotUseEvenAVerifiedApk() {
        val record = current()
        for (other in listOf("2".repeat(40), head.take(8), "", null)) {
            assertFalse(CloudCompletionPolicy.canReuseApk(record, pending, other, repo))
        }
    }

    @Test fun missingMetadataCannotUseEvenAnApkNewerThanTheTask() {
        val fresh = current().copy(finishedAtMillis = pending.createdAtMillis + 1000)
        assertFalse(CloudCompletionPolicy.canReuseApk(fresh.copy(headSha = null), pending, head, repo))
        assertFalse(CloudCompletionPolicy.canReuseApk(fresh.copy(apkProof = null), pending, head, repo))
        assertFalse(CloudCompletionPolicy.canReuseApk(fresh.copy(apkProof = fresh.apkProof!!.copy(artifactId = 0)), pending, head, repo))
    }

    @Test fun rejectsWrongRepositoryTaskProjectRunWorkflowAndTampering() {
        val record = current()
        assertFalse(CloudCompletionPolicy.canReuseApk(record, pending, head, "other/app"))
        for (changed in listOf(record.copy(projectId = "other"), record.copy(runId = 56),
            record.copy(workflowId = 12), record.copy(status = CloudBuildStatus.FAILED), record.copy(apkPath = null))) {
            assertFalse(CloudCompletionPolicy.canReuseApk(changed, pending, head, repo))
        }
        java.io.File(record.apkPath!!).writeBytes(ByteArray(64) { 8 })
        assertFalse(CloudCompletionPolicy.canReuseApk(record, pending, head, repo))
    }

    @Test fun holdsCompletionOnlyWhenABuildIsPossible() {
        assertTrue(CloudCompletionPolicy.shouldHoldCompletion(true, true, true))
        assertFalse(CloudCompletionPolicy.shouldHoldCompletion(false, true, true))
        assertFalse(CloudCompletionPolicy.shouldHoldCompletion(true, false, true))
        assertFalse(CloudCompletionPolicy.shouldHoldCompletion(true, true, false))
    }
}
