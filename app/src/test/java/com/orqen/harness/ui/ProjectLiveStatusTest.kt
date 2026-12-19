package com.orqen.harness.ui

import com.orqen.harness.model.ProviderKind
import com.orqen.harness.runtime.ParallelProjectSnapshot
import org.junit.Assert.*
import org.junit.Test

class ProjectLiveStatusTest {
    @Test fun cardsShowOnlyLiveEvidenceFromTheirOwnRun() {
        val file = WorkspaceFileActivity("p2", "chat", "run", "edit_file", "src/main.ts", WorkspaceFileOperation.EDIT)
        val run = ParallelProjectSnapshot("run", "p2", "chat", "B", ProviderKind.DEEPSEEK, "model",
            startedAtMillis = 100L, liveFile = file)
        val state = AppUiState()
        assertEquals(ProjectLiveStatus(100L, file), state.workspaceProjectLiveStatus("p2", run, ProjectWorkBadge.EDITING))
        assertNull(state.workspaceProjectLiveStatus("p1", run, ProjectWorkBadge.EDITING))
        assertNull(state.workspaceProjectLiveStatus("p2", run.copy(running = false), ProjectWorkBadge.COMPLETED))
        assertNull(state.workspaceProjectLiveStatus("p2", run.copy(liveFile = file.copy(sessionId = "earlier")), ProjectWorkBadge.EDITING)?.file)
        assertNull(state.workspaceProjectLiveStatus("p2", run, ProjectWorkBadge.WAITING_APPROVAL)?.file)
        assertFalse(ProjectWorkBadge.WAITING_APPROVAL.spinning())
        assertTrue(ProjectWorkBadge.EDITING.spinning())
    }

    @Test fun parallelCardUsesLiveProviderPhaseAndDoesNotKeepCompletedToolLabel() {
        val run = ParallelProjectSnapshot("run", "p2", "chat", "Project 2", ProviderKind.CUSTOM, "model",
            phase = com.orqen.harness.model.RunPhase.WAITING_FIRST_RESPONSE)
        val state = AppUiState()
        val search = com.orqen.harness.model.ActivityItem("search_code started", "", false, toolSessionId = "run")
        fun status(row: ParallelProjectSnapshot) =
            state.workspaceProjectLiveStatus("p2", row, ProjectWorkBadge.WORKING)?.detailLabel
        assertEquals(com.orqen.harness.R.string.run_phase_first_response, status(run))
        assertEquals(com.orqen.harness.R.string.project_live_searching, status(run.copy(toolReceipts = listOf(search))))
        assertEquals(com.orqen.harness.R.string.run_phase_first_response,
            status(run.copy(toolReceipts = listOf(search.copy(isComplete = true)))))
        assertNull(state.workspaceProjectLiveStatus("other", run, ProjectWorkBadge.WORKING))
        assertNull(state.workspaceProjectLiveStatus("p2", run, ProjectWorkBadge.WAITING_APPROVAL)?.detailLabel)
    }

    @Test fun buildUsesItsOwnStartAndStepWithoutLeakingAgentFile() {
        val project = com.orqen.harness.model.Project(name = "Android", description = "", language = "Kotlin")
        val file = WorkspaceFileActivity(project.id, "chat", "run", "edit_file", "src/main.kt", WorkspaceFileOperation.EDIT)
        val state = AppUiState(activeProject = project, activeChatId = "chat", activeSessionId = "run",
            isRunning = true, taskStartedAtMillis = 10L, workspaceFileActivity = file,
            androidBuildRunning = true, androidBuildStartedAtMillis = 35L,
            androidBuildPhase = com.orqen.harness.runtime.AndroidBuildPhase.BUILDING,
            androidBuildStage = com.orqen.harness.runtime.AndroidBuildStage.PACKAGING)
        assertEquals(ProjectLiveStatus(35L, null, localBuildStage = com.orqen.harness.runtime.AndroidBuildStage.PACKAGING),
            state.workspaceProjectLiveStatus(project.id, null, ProjectWorkBadge.BUILDING))
        assertEquals(file, state.copy(androidBuildRunning = false)
            .workspaceProjectLiveStatus(project.id, null, ProjectWorkBadge.EDITING)?.file)
    }

    @Test fun cloudBuildDetailBelongsToCurrentActiveRecordAndMarksFailedSync() {
        val project = com.orqen.harness.model.Project(name = "Cloud", description = "", language = "Kotlin")
        val phase = com.orqen.harness.cloud.CloudBuildStatus.DOWNLOADING_APK
        val record = com.orqen.harness.cloud.CloudBuildRecord(project.id, startedAtMillis = 12L, status = phase)
        val state = AppUiState(activeProject = project, cloudBuildRunning = true, cloudBuild = record, cloudBuildStatus = phase)
        assertEquals(ProjectLiveStatus(12L, null, com.orqen.harness.R.string.cloud_status_downloading_apk),
            state.workspaceProjectLiveStatus(project.id, null, ProjectWorkBadge.BUILDING))
        assertEquals(com.orqen.harness.R.string.project_live_sync_delayed,
            state.copy(cloudBuild = record.copy(syncError = "offline"))
                .workspaceProjectLiveStatus(project.id, null, ProjectWorkBadge.BUILDING)?.detailLabel)
        assertNull(state.copy(activeProject = project.copy(id = "other"))
            .workspaceProjectLiveStatus(project.id, null, ProjectWorkBadge.BUILDING))
    }
}
