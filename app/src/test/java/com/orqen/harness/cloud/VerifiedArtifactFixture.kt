package com.orqen.harness.cloud

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal val testApkIdentityVerifier = CloudApkIdentityVerifier { _, pkg, signer ->
    if (pkg == "demo.app" && signer == "a".repeat(64)) VerifiedApkIdentity(pkg, "1.0") else null
}

internal fun verifiedArtifactFixture(archive: ByteArray, repository: String, run: GitHubWorkflowRun): ByteArray {
    val extracted = ArtifactExtractor.extractApk(archive) ?: error("test fixture missing apk")
    val metadata = JSONObject(extracted.metadataJson ?: "{}")
        .put("project", repository).put("commit", run.headSha)
        .put("runId", run.id).put("runAttempt", run.runAttempt)
        .put("apkSizeBytes", extracted.apkBytes.size)
        .put("signerSha256", "a".repeat(64)).put("packageName", "demo.app")
    if (!metadata.has("sha256")) metadata.put("sha256", ArtifactExtractor.sha256(extracted.apkBytes))
    return ByteArrayOutputStream().use { out ->
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("app-debug.apk"))
            zip.write(extracted.apkBytes)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(AndroidWorkflowTemplate.METADATA_FILE))
            zip.write(metadata.toString().toByteArray())
            zip.closeEntry()
        }
        out.toByteArray()
    }
}
