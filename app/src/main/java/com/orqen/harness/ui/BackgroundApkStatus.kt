package com.orqen.harness.ui

import com.orqen.harness.cloud.CloudBuildStatus
import com.orqen.harness.runtime.AndroidBuildPhase
import com.orqen.harness.runtime.AndroidBuildStage

internal enum class BackgroundApkStatus {
    IDLE, BUILDING, INSTALLING,
}

/** Artifact availability and install freshness are deliberately not running-work signals. */
internal fun backgroundApkStatus(
    localBusy: Boolean,
    localPhase: AndroidBuildPhase,
    localStage: AndroidBuildStage,
    localFinished: Boolean,
    installerPending: Boolean = false,
    cloudBusy: Boolean = false,
    cloudStatus: CloudBuildStatus? = null,
    cloudRecordStatus: CloudBuildStatus? = null,
): BackgroundApkStatus {
    if (localBusy && localStage in setOf(AndroidBuildStage.INSTALLING, AndroidBuildStage.LAUNCHING) &&
        (installerPending || !localFinished)
    ) return BackgroundApkStatus.INSTALLING
    if (localBusy && !localFinished &&
        localPhase in setOf(AndroidBuildPhase.PREPARING, AndroidBuildPhase.BUILDING, AndroidBuildPhase.CANCELLING) &&
        localStage !in setOf(AndroidBuildStage.IDLE, AndroidBuildStage.COMPLETE, AndroidBuildStage.FAILED,
            AndroidBuildStage.CANCELLED, AndroidBuildStage.INSTALLING, AndroidBuildStage.LAUNCHING)
    ) return BackgroundApkStatus.BUILDING
    if (cloudBusy && cloudStatus?.isActive == true && (cloudRecordStatus == null || cloudRecordStatus.isActive)) {
        return BackgroundApkStatus.BUILDING
    }
    return BackgroundApkStatus.IDLE
}

internal fun AppUiState.backgroundApkStatusFor(projectId: String, cloudObserved: Boolean = cloudBuildRunning,
    installerPending: Boolean = false,
): BackgroundApkStatus {
    if (activeProject?.id != projectId) return BackgroundApkStatus.IDLE
    val record = cloudBuild?.takeIf { it.projectId == projectId }
    return backgroundApkStatus(
        localBusy = androidBuildRunning,
        localPhase = androidBuildPhase,
        localStage = androidBuildStage,
        localFinished = androidBuildFinishedAtMillis != null,
        installerPending = installerPending,
        cloudBusy = cloudObserved && cloudBuildRunning && record != null,
        cloudStatus = cloudBuildStatus,
        cloudRecordStatus = record?.status,
    )
}
