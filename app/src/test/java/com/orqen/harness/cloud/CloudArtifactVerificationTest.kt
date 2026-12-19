package com.orqen.harness.cloud

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CloudArtifactVerificationTest {
    private val repository = ProjectRepository("a", "org/project", "", "")
    private val commit = "1".repeat(40)
    private val digest = "d".repeat(64)
    private val run = GitHubWorkflowRun(120, 10, 4, commit, "completed", "success", "", runAttempt = 2)
    private val artifact = GitHubArtifact(81, "orqen-apk-4", 150, "")
    private fun metadata() = JSONObject().put("project", repository.fullName).put("commit", commit)
        .put("runId", 120).put("runAttempt", 2).put("sha256", digest).put("apkSizeBytes", 123)
        .put("packageName", "demo.app").put("signerSha256", "a".repeat(64))

    @Test fun exactIdentityProducesProof() {
        val (proof, pkg) = CloudArtifactVerification.metadata(metadata().toString(), repository, run, artifact, digest, 123)!!
        assertEquals(81L, proof.artifactId)
        assertEquals(2, proof.runAttempt)
        assertEquals("demo.app", pkg)
    }

    @Test fun refusesMissingStaleOrTamperedArtifactMetadata() {
        val alternatives = listOf(null, "{}", metadata().put("project", "other/project").toString(),
            metadata().put("runId", 119).toString(), metadata().put("runAttempt", 1).toString(),
            metadata().put("commit", "2".repeat(40)).toString(), metadata().put("sha256", "c".repeat(64)).toString(),
            metadata().put("signerSha256", "broken").toString())
        for (candidate in alternatives) {
            assertNull(CloudArtifactVerification.metadata(candidate, repository, run, artifact, digest, 123))
        }
    }
}
