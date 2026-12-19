package com.orqen.harness.ui

import com.orqen.harness.browser.BrowserTabState
import com.orqen.harness.cloud.*
import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectToolbarStatusTest {
    @Test fun idleAndUnconfirmedCloudRecordsAreNotBuilds() {
        assertEquals(LocalBuildPhase.IDLE, normalizeLocalApkPhase(LocalBuildPhase.BUILDING, false))
        assertEquals(LocalBuildPhase.BUILDING, normalizeLocalApkPhase(LocalBuildPhase.BUILDING, true))
        assertEquals(false, apkCloudProgressConfirmed(false, 10, 95_000, false))
        assertEquals(false, apkCloudProgressConfirmed(false, 10, 12, true))
        assertEquals(true, apkCloudProgressConfirmed(false, 10, 12, false))
        assertEquals(false, apkCloudProgressConfirmed(true, 10, 190_000, false))
    }

    @Test fun installedProofDoesNotHideANewConfirmedBuildOrTreatMissingArtifactAsBuilding() {
        assertEquals(TopBarApkPopupContent.APK_UP_TO_DATE,
            resolveTopBarApkPopupContent(TaskLifecycleState.COMPLETED, true, true, true))
        assertEquals(TopBarApkPopupContent.BUILDING,
            resolveTopBarApkPopupContent(TaskLifecycleState.BUILDING, true, true, true))
        assertEquals(TopBarApkPopupContent.EMPTY,
            resolveTopBarApkPopupContent(TaskLifecycleState.IDLE, true, false, false))
    }

    @Test fun webAndWebGameUseRealSelectedTabAndScopedAgentActivity() {
        val page = BrowserTabState(projectId = "site", url = "https://example.com")
        assertEquals(WorkspaceToolStatus.IDLE, webToolbarStatus("site", page, setOf("game")))
        assertEquals(WorkspaceToolStatus.WORKING, webToolbarStatus("game", page, setOf("game")))
        assertEquals(WorkspaceToolStatus.LOADING, webToolbarStatus("site", page.copy(isLoading = true), emptySet()))
        assertEquals(WorkspaceToolStatus.READY, webToolbarStatus("site", page.copy(progress = 100), emptySet()))
        assertEquals(WorkspaceToolStatus.FAILED,
            webToolbarStatus("site", page.copy(progress = 100, lastError = "failed"), emptySet()))
        assertEquals(WorkspaceToolStatus.IDLE, webToolbarStatus("game", page.copy(progress = 100), emptySet()))
    }
}
