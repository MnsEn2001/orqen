package com.orqen.harness.ui

import com.orqen.harness.browser.BrowserTabState
import com.orqen.harness.cloud.LocalBuildPhase

internal fun normalizeLocalApkPhase(phase: LocalBuildPhase, operationRunning: Boolean): LocalBuildPhase =
    if (!operationRunning && (phase == LocalBuildPhase.PREPARING || phase == LocalBuildPhase.BUILDING ||
            phase == LocalBuildPhase.CANCELLING)) LocalBuildPhase.IDLE else phase

/** An old run record is not evidence that a build is still running. */
internal fun apkCloudProgressConfirmed(
    managed: Boolean, lastObserved: Long, now: Long, observationFailed: Boolean,
): Boolean = !observationFailed && lastObserved > 0L &&
    now - lastObserved in 0..(if (managed) 180_000L else 90_000L)

internal enum class WorkspaceToolStatus { IDLE, WORKING, LOADING, READY, FAILED }

internal fun webToolbarStatus(
    projectId: String, currentTab: BrowserTabState?, agentProjects: Set<String>,
): WorkspaceToolStatus {
    val tab = currentTab?.takeIf { it.projectId == projectId }
    return when {
        projectId in agentProjects -> WorkspaceToolStatus.WORKING
        tab?.isLoading == true -> WorkspaceToolStatus.LOADING
        tab?.lastError != null -> WorkspaceToolStatus.FAILED
        tab != null && tab.progress == 100 && tab.url.isNotBlank() && tab.url != "about:blank" -> WorkspaceToolStatus.READY
        else -> WorkspaceToolStatus.IDLE
    }
}
