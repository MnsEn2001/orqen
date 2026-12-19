package com.orqen.harness.ui

import com.orqen.harness.cloud.TaskLifecycleState
import com.orqen.harness.model.ActivityItem
import com.orqen.harness.runtime.AndroidBuildPhase
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests for the APK comparison helpers used by the Top App Bar APK Build Manager.
 *
 * The lifecycle / icon behaviour itself is covered by
 * `com.orqen.harness.cloud.TaskLifecycleTest`; this file covers the "is the installed APK the
 * newest one" decision, which must never be based on a build timestamp alone.
 */
class TopBarApkIconStateTest {

    @Test
    fun previousLocalBuildDoesNotHideNewAiWork() {
        assertEquals(TaskLifecycleState.IDLE, resolveTopBarTaskLifecycle(AppUiState(), null).state)
        val thinking = AppUiState(
            isRunning = true, liveThinking = true, liveProcess = listOf(ActivityItem("Think", "", false)),
            androidBuildPhase = AndroidBuildPhase.FAILED,
        )
        assertEquals(TaskLifecycleState.THINKING, resolveTopBarTaskLifecycle(thinking, null).state)
        assertEquals(TaskLifecycleState.CODING, resolveTopBarTaskLifecycle(thinking.copy(liveThinking = false), null).state)
        assertEquals(TaskLifecycleState.BUILDING,
            resolveTopBarTaskLifecycle(thinking.copy(androidBuildPhase = AndroidBuildPhase.BUILDING, androidBuildRunning = true), null).state)
        assertEquals(TaskLifecycleState.FAILED,
            resolveTopBarTaskLifecycle(thinking.copy(isRunning = false), null).state)
    }

    @Test
    fun filesPushShowsBuildEvenWithoutOwningTheLocalQueue() {
        val project = com.orqen.harness.model.Project(id = "stampak", name = "Stampak",
            description = "", language = "Kotlin")
        val ui = AppUiState(activeProject = project, cloudBuildRunning = false,
            androidBuildPhase = AndroidBuildPhase.FAILED)
        val running = com.orqen.harness.cloud.CloudBuildRecord(project.id,
            status = com.orqen.harness.cloud.CloudBuildStatus.BUILDING_APK, filesPushObserved = true)
        assertEquals(TaskLifecycleState.BUILDING, resolveTopBarTaskLifecycle(ui, running).state)
        assertEquals(TaskLifecycleState.FAILED, resolveTopBarTaskLifecycle(ui,
            running.copy(status = com.orqen.harness.cloud.CloudBuildStatus.FAILED)).state)
    }

    @Test
    fun staleBuildFlagWithoutProcessDoesNotSpinAfterReturningFromInstaller() {
        val ui = AppUiState(androidBuildPhase = AndroidBuildPhase.BUILDING)
        assertEquals(TaskLifecycleState.IDLE, resolveTopBarTaskLifecycle(ui, null).state)
        assertEquals(TaskLifecycleState.COMPLETED,
            resolveTopBarTaskLifecycle(ui, null, installedMatchesLatest = true).state)
        assertEquals(TaskLifecycleState.BUILDING, resolveTopBarTaskLifecycle(
            ui.copy(androidBuildRunning = true), null, installedMatchesLatest = true).state)
    }

    @Test
    fun passiveRecordCannotKeepSpinningWithoutRecentEvidenceOrInAnotherWorkspace() {
        val project = com.orqen.harness.model.Project(id = "stampak", name = "Stampak",
            description = "", language = "Kotlin")
        val ui = AppUiState(activeProject = project)
        val building = com.orqen.harness.cloud.CloudBuildRecord(project.id,
            status = com.orqen.harness.cloud.CloudBuildStatus.BUILDING_APK, filesPushObserved = true,
            updatedAtMillis = 20_000L, lastSuccessfulSyncAtMillis = 20_000L)
        assertEquals(TaskLifecycleState.BUILDING, resolveTopBarTaskLifecycle(ui, building, nowMillis = 21_000L).state)
        assertEquals(TaskLifecycleState.IDLE, resolveTopBarTaskLifecycle(ui, building, nowMillis = 120_000L).state)
        assertEquals(TaskLifecycleState.IDLE, resolveTopBarTaskLifecycle(ui,
            building.copy(syncError = "unreachable"), nowMillis = 21_000L).state)
        assertEquals(TaskLifecycleState.IDLE, resolveTopBarTaskLifecycle(ui,
            building.copy(projectId = "other"), nowMillis = 21_000L).state)
    }

    private fun compare(
        builtCode: Long? = 6L, installedCode: Long? = 5L, built: Set<String> = setOf("old"),
        installed: Set<String> = setOf("old"), lineage: Set<String> = emptySet(),
        exact: Boolean = false, available: Boolean = true, visible: Boolean = true,
    ) = resolveApkInstallSyncStatus(available, visible, exact, builtCode, installedCode, built, installed, lineage)

    @Test fun installedCompatibilityDependsOnObservedSignersAndVersionCode() {
        assertEquals(ApkInstallSyncStatus.INSTALLED_NOT_VISIBLE, compare(visible = false))
        assertEquals(ApkInstallSyncStatus.UNKNOWN, compare(available = false))
        assertEquals(ApkInstallSyncStatus.UNKNOWN, compare(built = emptySet()))
        assertEquals(ApkInstallSyncStatus.UP_TO_DATE, compare(builtCode = 5, exact = true))
        assertEquals(ApkInstallSyncStatus.UPDATE_AVAILABLE, compare())
        assertEquals(ApkInstallSyncStatus.SAME_VERSION_DIFFERENT_APK, compare(builtCode = 5))
        assertEquals(ApkInstallSyncStatus.VERSION_DOWNGRADE, compare(builtCode = 4))
    }

    @Test fun aNewKeyCannotReplaceAnOlderInstallEvenWithAHigherVersion() {
        assertEquals(ApkInstallSyncStatus.SIGNING_CONFLICT, compare(built = setOf("new")))
        assertEquals(ApkInstallSyncStatus.SIGNING_CONFLICT, compare(built = setOf("old", "extra")))
        assertEquals(ApkInstallSyncStatus.UNKNOWN, compare(built = setOf("rotated"), lineage = setOf("old", "rotated")))
    }

    @Test
    fun formatNumericVersionLabelReturnsCleanNumbersOnly() {
        assertEquals("1.0.48", formatNumericVersionLabel("1.0.48", 1048L))
        assertEquals("1.0.47", formatNumericVersionLabel("1.0.0+ci47", 1047L))
        assertEquals("2.1.3", formatNumericVersionLabel("v2.1.3-beta", 213L))
        assertEquals("1048", formatNumericVersionLabel(null, 1048L))
        assertEquals("—", formatNumericVersionLabel(null, null))
    }
}
