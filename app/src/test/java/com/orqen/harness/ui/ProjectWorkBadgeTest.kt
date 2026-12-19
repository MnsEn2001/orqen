package com.orqen.harness.ui

import com.orqen.harness.cloud.CloudBuildStatus
import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.Project
import com.orqen.harness.model.RunPhase
import com.orqen.harness.model.ToolRequest
import com.orqen.harness.model.RiskLevel
import com.orqen.harness.runtime.AndroidBuildPhase
import com.orqen.harness.runtime.AndroidBuildStage
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.runtime.ParallelProjectSnapshot
import com.orqen.harness.voice.GlobalQueuePhase
import org.junit.Assert.*
import org.junit.Test

class ProjectWorkBadgeTest {
    private val owner = Project(name = "Game", description = "", language = "")
    private val other = Project(name = "Unrelated", description = "", language = "")

    @Test fun leavingProjectKeepsBadgeOnRunOwnerOnly() {
        val inProject = AppUiState(activeProject = owner, workspaceVisible = true, isRunning = true)
        val home = inProject.copy(workspaceVisible = false, readOnlyProject = other)
        assertEquals(ProjectWorkBadge.WORKING, home.projectWorkBadge(owner.id))
        assertNull(home.projectWorkBadge(other.id))
        assertNull(home.copy(isRunning = false).projectWorkBadge(owner.id))
        assertNull(home.copy(runPhase = RunPhase.FAILED).projectWorkBadge(owner.id))
        assertNull(home.copy(taskFinishedAtMillis = 17L).projectWorkBadge(owner.id))
    }

    @Test fun editingRequiresAnObservedWriteToolThatIsStillExecuting() {
        val state = AppUiState(activeProject = owner, isRunning = true, runPhase = RunPhase.EXECUTING_TOOL)
        assertEquals(ProjectWorkBadge.WORKING, state.projectWorkBadge(owner.id))
        val editing = state.copy(liveProcess = listOf(ActivityItem("Running edit_file", "app.js", false)))
        assertEquals(ProjectWorkBadge.EDITING, editing.projectWorkBadge(owner.id))
        // Managed file calls emit ToolStarted even if the provider phase stays streaming.
        assertEquals(ProjectWorkBadge.EDITING, editing.copy(runPhase = RunPhase.STREAMING).projectWorkBadge(owner.id))
        val observedRead = editing.copy(liveProcess = editing.liveProcess + ActivityItem("Running read_file", "README.md", false))
        assertEquals(ProjectWorkBadge.WORKING, observedRead.projectWorkBadge(owner.id))
        val finished = editing.copy(liveProcess = editing.liveProcess.map { it.copy(isComplete = true) })
        assertEquals(ProjectWorkBadge.WORKING, finished.projectWorkBadge(owner.id))
    }

    @Test fun approvalAndPendingDeletionNeverLookLikeEditing() {
        val pending = AppUiState(activeProject = owner, isRunning = true,
            pendingApproval = ToolRequest(sessionId = "session", toolName = "delete_file",
                explanation = "Owner confirmation required", risk = RiskLevel.HIGH))
        assertEquals(ProjectWorkBadge.WAITING_APPROVAL, pending.projectWorkBadge(owner.id))
        assertNull(pending.copy(deletingProjectId = owner.id).projectWorkBadge(owner.id))
    }

    @Test fun activeBuildShowsBuildButFinishedArtifactDoesNotShowWork() {
        val build = AppUiState(activeProject = owner, isRunning = true, androidBuildRunning = true,
            androidBuildPhase = AndroidBuildPhase.BUILDING, androidBuildStage = AndroidBuildStage.COMPILING)
        assertEquals(ProjectWorkBadge.BUILDING, build.projectWorkBadge(owner.id))
        val done = build.copy(cloudBuildRunning = true, cloudBuildStatus = CloudBuildStatus.SUCCEEDED,
            androidBuildPhase = AndroidBuildPhase.SUCCEEDED, androidBuildStage = AndroidBuildStage.COMPLETE,
            androidBuildFinishedAtMillis = 12L)
        assertNull(done.projectWorkBadge(owner.id))
    }

    @Test fun twoProjectCardsTrackSeparateLiveOwners() {
        val home = AppUiState(activeProject = owner, isRunning = true)
        val run = ParallelProjectSnapshot("run-b", other.id, "chat-b", "Other",
            ProviderKind.CUSTOM, "second-model",
            toolReceipts = listOf(ActivityItem("edit_file started", "main.kt", false, toolSessionId = "run-b")))
        assertEquals(ProjectWorkBadge.WORKING, home.workspaceProjectWorkBadge(owner.id, run))
        assertEquals(ProjectWorkBadge.EDITING, home.workspaceProjectWorkBadge(other.id, run))
        val completed = home.copy(isRunning = false, runPhase = RunPhase.COMPLETED)
        assertEquals(ProjectWorkBadge.COMPLETED, completed.workspaceProjectWorkBadge(owner.id, run, completedOwner = owner.id))
        assertEquals(ProjectWorkBadge.EDITING, completed.workspaceProjectWorkBadge(other.id, run))
        assertNull(completed.workspaceProjectWorkBadge(owner.id, run))
    }

    @Test fun staleToolReceiptsAndNonliveOutcomesCannotLookLikeRunningWork() {
        val run = ParallelProjectSnapshot("run-b", other.id, "chat-b", "Other", ProviderKind.CUSTOM,
            "second-model", toolReceipts = listOf(ActivityItem("edit_file started", "", false, toolSessionId = "old-run")))
        val home = AppUiState(activeProject = owner)
        assertEquals(ProjectWorkBadge.WORKING, home.workspaceProjectWorkBadge(other.id, run))
        assertNull(home.workspaceProjectWorkBadge(other.id, run.copy(running = false, problem = "error")))
        assertEquals(ProjectWorkBadge.INTERRUPTED, home.workspaceProjectWorkBadge(other.id, run.copy(running = false, problem = "error", outstandingPlan = true)))
        assertEquals(ProjectWorkBadge.QUEUED, home.workspaceProjectWorkBadge(other.id, null, GlobalQueuePhase.QUEUED))
        assertNull(home.workspaceProjectWorkBadge(other.id, null, GlobalQueuePhase.RECOVERY_REVIEW))
        assertEquals(ProjectWorkBadge.INTERRUPTED, home.workspaceProjectWorkBadge(other.id, null, plannedWorkPending = true))
        assertNull(home.workspaceProjectWorkBadge(other.id, null, GlobalQueuePhase.CLAIMED))
        assertNull(home.copy(deletingProjectId = other.id).workspaceProjectWorkBadge(other.id, run))
    }
}
