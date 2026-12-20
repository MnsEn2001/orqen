package com.orqen.harness.ui

import com.orqen.harness.cloud.CloudBuildRecord
import com.orqen.harness.cloud.CloudBuildStatus

/** Merge the active and stored copies before selecting any Android status source. */
internal fun latestAndroidBuildRecord(
    projectId: String, live: CloudBuildRecord?, persisted: List<CloudBuildRecord>,
): CloudBuildRecord? = (sequenceOf(live) + persisted.asSequence())
    .filterNotNull()
    .filter { it.projectId == projectId && it.status != CloudBuildStatus.IDLE }
    .maxWithOrNull(compareBy<CloudBuildRecord> { it.startedAtMillis ?: it.updatedAtMillis }
        .thenBy { it.updatedAtMillis }
        .thenBy { it.status.isTerminal })

/**
 * Choose one attempt, not whichever subsystem last emitted UI state. The build's
 * original start time is stable across refreshes and terminal results.
 */
internal fun preferAndroidCloudBuild(
    cloud: CloudBuildRecord?, githubOnly: Boolean,
    localStatus: CloudBuildStatus, localStartedAt: Long?,
): Boolean {
    if (cloud == null) return githubOnly && localStatus == CloudBuildStatus.IDLE
    if (localStatus == CloudBuildStatus.IDLE) return true
    if (localStartedAt == null) return githubOnly || cloud.status.isActive
    val cloudStartedAt = cloud.startedAtMillis ?: cloud.updatedAtMillis
    return cloudStartedAt >= localStartedAt
}
