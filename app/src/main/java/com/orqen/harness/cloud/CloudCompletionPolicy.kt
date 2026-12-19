package com.orqen.harness.cloud

import java.io.File

/**
 * Pure decision helpers shared by the chat completion lifecycle and the APK build manager.
 *
 * A turn that is held back for a build must always end with the APK that was produced *by that
 * turn*. Reusing an older record because the worktree happened to be clean is what made the app
 * publish a summary with a stale APK and never rebuild: the AI often commits and pushes itself,
 * so the tree is clean at the end of the turn even though HEAD moved.
 */
object CloudCompletionPolicy {

    /** True only for an intact local APK proven to belong to the expected repository and HEAD. */
    fun canReuseApk(
        record: CloudBuildRecord?,
        pending: PendingCloudCompletion,
        localHeadSha: String? = null,
        expectedRepository: String? = null,
    ): Boolean {
        if (record == null || expectedRepository.isNullOrBlank() ||
            !wasBuiltFromCurrentCode(record, pending, localHeadSha, expectedRepository)) return false
        return hasIntactArtifact(record)
    }

    /** A timestamp is never source provenance, even on process recovery. */
    fun wasBuiltFromCurrentCode(
        record: CloudBuildRecord,
        pending: PendingCloudCompletion,
        localHeadSha: String? = null,
        expectedRepository: String? = null,
    ): Boolean = record.projectId == pending.projectId &&
        record.status == CloudBuildStatus.SUCCEEDED && !expectedRepository.isNullOrBlank() &&
        record.apkProof?.matches(record, expectedRepository, localHeadSha) == true

    internal fun hasIntactArtifact(record: CloudBuildRecord): Boolean {
        val proof = record.apkProof ?: return false
        if (!proof.matches(record, proof.repository, record.headSha)) return false
        val file = record.apkPath?.let(::File) ?: return false
        if (!file.isFile || file.length() <= 0L || file.length() != record.apkSizeBytes) return false
        return runCatching { ArtifactExtractor.sha256(file).equals(proof.sha256, true) }.getOrDefault(false)
    }

    /**
     * True when a finished agent turn must stay Running until GitHub Actions produced an APK.
     *
     * Without a repository nothing can be built, so the turn finishes normally (and the chat
     * explains why instead of waiting forever).
     */
    fun shouldHoldCompletion(
        buildOnlyEnabled: Boolean,
        androidProject: Boolean,
        hasRepository: Boolean,
    ): Boolean = buildOnlyEnabled && androidProject && hasRepository
}
