package com.orqen.harness.cloud

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import org.json.JSONObject
import java.io.File

/** Null or incomplete build records have no artifact proof. This proof belongs to one run attempt. */
data class CloudArtifactProof(
    val repository: String,
    val commit: String,
    val workflowId: Long,
    val runId: Long,
    val runAttempt: Int,
    val artifactId: Long,
    val sha256: String,
    val signerSha256: String,
) {
    fun matches(record: CloudBuildRecord, expectedRepository: String, actualHead: String?): Boolean =
        exactCommit(commit, actualHead) && exactCommit(commit, record.headSha) &&
            repository.equals(expectedRepository, ignoreCase = true) &&
            repository.equals(record.repositoryFullName, ignoreCase = true) &&
            workflowId > 0 && workflowId == record.workflowId && runId > 0 && runId == record.runId &&
            runAttempt > 0 && artifactId > 0 && sha256.matches(digestPattern) &&
            sha256.equals(record.apkSha256, ignoreCase = true) && signerSha256.matches(digestPattern)

    internal fun toJson() = JSONObject().put("repository", repository).put("commit", commit)
        .put("workflowId", workflowId).put("runId", runId).put("runAttempt", runAttempt)
        .put("artifactId", artifactId).put("sha256", sha256).put("signerSha256", signerSha256)

    internal companion object {
        val digestPattern = Regex("[0-9a-fA-F]{64}")
        private val commitPattern = Regex("[0-9a-fA-F]{40}")
        fun exactCommit(first: String?, second: String?): Boolean =
            first?.trim()?.matches(commitPattern) == true && second?.trim()?.matches(commitPattern) == true &&
                first.trim().equals(second.trim(), ignoreCase = true)

        fun fromJson(json: JSONObject): CloudArtifactProof = CloudArtifactProof(
            json.optString("repository"), json.optString("commit"), json.optLong("workflowId"),
            json.optLong("runId"), json.optInt("runAttempt"), json.optLong("artifactId"),
            json.optString("sha256"), json.optString("signerSha256"),
        )
    }
}

data class VerifiedApkIdentity(val packageName: String, val versionName: String?)
fun interface CloudApkIdentityVerifier {
    fun verify(file: File, expectedPackageName: String, expectedSigner: String): VerifiedApkIdentity?
}

/** Verify the APK's current signer, not just the digest strings published in the ZIP. */
class AndroidCloudApkVerifier(context: Context) : CloudApkIdentityVerifier {
    private val pm = context.applicationContext.packageManager

    @Suppress("DEPRECATION")
    override fun verify(file: File, expectedPackageName: String, expectedSigner: String): VerifiedApkIdentity? {
        val flags = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: return null
        if (archive.packageName != expectedPackageName ||
            signers(archive) != setOf(expectedSigner.lowercase())) return null
        // Android package visibility can hide an existing install. The CI's pinned signing
        // check still applies. When visible, require the same current signer as the installed APK.
        val installed = try { pm.getPackageInfo(expectedPackageName, flags) }
        catch (_: PackageManager.NameNotFoundException) { null }
        if (installed != null && signers(installed) != signers(archive)) return null
        return VerifiedApkIdentity(archive.packageName, archive.versionName)
    }

    @Suppress("DEPRECATION")
    private fun signers(info: PackageInfo): Set<String> =
        (info.signingInfo?.apkContentsSigners?.takeIf { it.isNotEmpty() } ?: info.signatures)
            .orEmpty().map { ArtifactExtractor.sha256(it.toByteArray()) }.toSet()
}

internal object CloudArtifactVerification {
    fun metadata(
        text: String?, repository: ProjectRepository, run: GitHubWorkflowRun,
        artifact: GitHubArtifact, digest: String, size: Long,
    ): Pair<CloudArtifactProof, String>? {
        if (text.isNullOrBlank() || text.length > 65_536 || run.id <= 0 || run.workflowId <= 0 ||
            run.runAttempt <= 0 || artifact.id <= 0 || !run.succeeded) return null
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val pkg = json.optString("packageName").ifBlank { json.optString("applicationId") }
        val signer = json.optString("signerSha256").ifBlank { json.optString("certificateSha256") }
        if (!json.optString("project").equals(repository.fullName, true) ||
            !CloudArtifactProof.exactCommit(json.optString("commit"), run.headSha) ||
            json.optLong("runId") != run.id || json.optInt("runAttempt") != run.runAttempt ||
            !json.optString("sha256").equals(digest, true) ||
            !signer.matches(CloudArtifactProof.digestPattern) || json.optLong("apkSizeBytes") != size ||
            !pkg.matches(Regex("[A-Za-z_][A-Za-z0-9_]*(?:\\.[A-Za-z_][A-Za-z0-9_]*)+"))) return null
        return CloudArtifactProof(repository.fullName, run.headSha, run.workflowId, run.id,
            run.runAttempt, artifact.id, digest, signer.lowercase()) to pkg
    }
}
