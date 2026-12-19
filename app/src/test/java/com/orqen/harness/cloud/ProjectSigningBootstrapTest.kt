package com.orqen.harness.cloud

import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom
import org.json.JSONArray
import org.json.JSONObject

class ProjectSigningBootstrapTest {
    @Test fun sealedBoxMatchesIndependentLibsodiumVector() {
        val recipient = hex("c15d2265459455c9ff156e6c1da6bfb7910bb8af50f2b2f9f853ea9325259d4d")
        val expected = hex("07a37cbc142093c8b755dc1b10e86cb426374ad16aa853ed0bdfc0b2b86d1c7caf1be812afc0a2a445ec8e100487b7503f0046268ea3126630669dbd718f64eb7b")
        val fixtureRandom = object : SecureRandom() {
            override fun nextBytes(bytes: ByteArray) { bytes.indices.forEach { bytes[it] = (it + 1).toByte() } }
        }
        assertArrayEquals(expected, GitHubSealedBox.seal(recipient, "Orqen first build".encodeToByteArray(), fixtureRandom))
    }

    @Test fun loadedKeyMustMatchExistingPins() {
        val pin = "A".repeat(64)
        val state = GitHubSigningState("dev.orqen.kyzer_pixel", pin, setOf("PROJECT_APK_KEYSTORE_B64",
            "PROJECT_APK_STORE_PASSWORD", "PROJECT_APK_KEY_ALIAS"))
        assertTrue(state.complete("dev.orqen.kyzer_pixel"))
        assertTrue(state.compatibleWithSaved("dev.orqen.kyzer_pixel", pin.lowercase()))
        assertFalse(state.compatibleWithSaved("dev.orqen.kyzer_pixel", "b".repeat(64)))
        assertFalse(state.compatibleWithSaved("other.apk", pin))
        assertFalse(state.copy(secrets = state.secrets + "PROJECT_APK_KEY_PASSWORD")
            .compatibleWithSaved("dev.orqen.kyzer_pixel", pin))
    }

    @Test fun signingFailureDoesNotAllowRetryWhenCompilerFailedOrArtifactPublished() {
        val compile = GitHubWorkflowJob(1,"Build APK","completed","success")
        val sign = GitHubWorkflowJob(2,"Sign APK with the original project key","completed","failure", steps = listOf(
            GitHubJobStep(AndroidWorkflowTemplate.VERIFY_SIGNING_STEP,"completed","failure"),
            GitHubJobStep("Upload APK artifact","completed","skipped"),
        ))
        assertEquals(2L, failedSigningJob(listOf(compile,sign)))
        assertNull(failedSigningJob(listOf(compile.copy(conclusion = "failure"),sign)))
        assertNull(failedSigningJob(listOf(compile,sign.copy(steps = listOf(sign.steps.first(),
            GitHubJobStep("Upload APK artifact","completed","success"))))))
    }

    @Test fun anotherFailedBuildSigningInputIsNotAPreviousRelease() {
        val queried = mutableListOf<Pair<Long, String>>()
        val data = artifacts(candidate(20, shaA, expired = true), candidate(21, shaB))
        assertTrue(signingInputsOnly(data, currentRun) { id, sha ->
            queried += id to sha
            id == 20L && sha == shaA
        })
        assertEquals(listOf(20L to shaA), queried)
        assertFalse(signingInputsOnly(data, currentRun) { _, _ -> false })
    }

    @Test fun publishedOrUnprovenSigningHistoryNeverAuthorizesNewKey() {
        val current = candidate(21, shaB)
        assertFalse(signingInputsOnly(artifacts(
            candidate(20, shaA).put("name", AndroidWorkflowTemplate.APK_ARTIFACT_NAME), current,
        ), currentRun) { _, _ -> true })
        assertFalse(signingInputsOnly(artifacts(current).put("total_count", 3), currentRun) { _, _ -> true })
        assertFalse(signingInputsOnly(artifacts(current, current), currentRun) { _, _ -> true })
        assertFalse(signingInputsOnly(artifacts(candidate(21, shaA)), currentRun) { _, _ -> true })
        assertFalse(signingInputsOnly(artifacts(candidate(21, shaB, expired = true)), currentRun) { _, _ -> true })
        assertFalse(signingInputsOnly(artifacts(candidate(20, shaA)), currentRun) { _, _ -> true })
    }

    @Test fun normalizingLineEndingsDoesNotTrustModifiedWorkflowCode() {
        assertTrue(managedSigningWorkflowMatches("jobs:\r\n  sign:\r\n", "jobs:\n  sign:\n"))
        assertFalse(managedSigningWorkflowMatches("jobs:\n  sign:\n    x: 1\n", "jobs:\n  sign:\n"))
    }

    private val shaA = "a".repeat(40)
    private val shaB = "b".repeat(40)
    private val currentRun = GitHubWorkflowRun(21, 2, 2, shaB, "completed", "failure", "https://github.com")
    private fun candidate(id: Long, sha: String, expired: Boolean = false) =
        JSONObject().put("name", "signing-input-$id").put("expired", expired)
            .put("workflow_run", JSONObject().put("id", id).put("head_sha", sha))

    private fun artifacts(vararg items: JSONObject) = JSONObject().put("total_count", items.size)
        .put("artifacts", JSONArray(items.toList()))

    private fun hex(value: String) = value.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
