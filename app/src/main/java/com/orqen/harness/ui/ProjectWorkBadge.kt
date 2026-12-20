package com.orqen.harness.ui

import com.orqen.harness.R
import com.orqen.harness.model.RunPhase
import com.orqen.harness.runtime.AndroidBuildStage
import com.orqen.harness.data.TaskCheckpoint
import com.orqen.harness.data.TaskPhase

internal fun newestCheckpointsByChat(checkpoints: List<TaskCheckpoint>): List<TaskCheckpoint> =
    checkpoints.groupBy { it.projectId to it.chatId }.values.mapNotNull { rows ->
        rows.maxWithOrNull(compareBy<TaskCheckpoint> { it.startedAtMillis }.thenBy { it.lastCheckpointAtMillis })
    }

internal fun hasUnfinishedPlan(checkpoint: TaskCheckpoint, journalOutstanding: Boolean?): Boolean {
    if (checkpoint.phase in setOf(TaskPhase.DONE, TaskPhase.CANCELLED)) return false
    return journalOutstanding ?: checkpoint.remainingSteps.any { it.isNotBlank() }
}


internal enum class ProjectWorkBadge {
    WORKING, EDITING, BUILDING, TERMINAL, WAITING_APPROVAL,
    VERIFYING, QUEUED, INTERRUPTED, NEEDS_REVIEW, FAILED, COMPLETED,
}

/** The owner of the run stays selected even when its screen is not visible. */
internal fun AppUiState.projectWorkBadge(projectId: String): ProjectWorkBadge? {
    if (activeProject?.id != projectId || deletingProjectId == projectId) return null
    val aiRunning = isRunning && !runPhase.isTerminal && taskFinishedAtMillis == null
    if (aiRunning && (pendingApproval != null || pendingPermission != null)) return ProjectWorkBadge.WAITING_APPROVAL
    if (backgroundApkStatusFor(projectId) == BackgroundApkStatus.BUILDING) return ProjectWorkBadge.BUILDING
    if (aiRunning && !cloudBuildRunning) {
        val actualTool = liveProcess.lastOrNull { !it.isComplete && it.title.startsWith("Running ") }
            ?.title?.removePrefix("Running ")?.lowercase(java.util.Locale.ROOT)
        return activeWorkToolBadge(actualTool)
    }
    return ProjectWorkBadge.TERMINAL.takeIf { projectTerminalRunning }
}

/** A card renders live project-owned evidence first. A historical outcome is not a live run. */
internal fun AppUiState.workspaceProjectWorkBadge(
    projectId: String,
    parallel: com.orqen.harness.runtime.ParallelProjectSnapshot?,
    queuePhase: com.orqen.harness.voice.GlobalQueuePhase? = null,
    completedOwner: String? = null,
    plannedWorkPending: Boolean = false,
): ProjectWorkBadge? {
    if (deletingProjectId == projectId) return null
    val secondary = parallel?.takeIf { it.projectId == projectId }
    if (secondary?.running == true) {
        if (secondary.approval != null) return ProjectWorkBadge.WAITING_APPROVAL
        val currentTool = secondary.toolReceipts.lastOrNull {
            !it.isComplete && it.toolSessionId == secondary.id && it.title.endsWith(" started")
        }?.title?.removeSuffix(" started")
        return activeWorkToolBadge(currentTool)
    }
    projectWorkBadge(projectId)?.let { return it }
    val project = projects.firstOrNull { it.id == projectId }
    if (project != null && scopedTerminals[projectId]?.let {
            it.rootPath == project.rootPath && it.command != null
        } == true) return ProjectWorkBadge.TERMINAL
    if (queuePhase == com.orqen.harness.voice.GlobalQueuePhase.QUEUED) return ProjectWorkBadge.QUEUED
    // Failure/stop and old build rows remain in their own detail views. A project-list
    // continuation badge requires unfinished steps, not merely a historical error.
    if (plannedWorkPending || secondary?.outstandingPlan == true) return ProjectWorkBadge.INTERRUPTED
    return ProjectWorkBadge.COMPLETED.takeIf { completedOwner == projectId }
}

private fun activeWorkToolBadge(tool: String?): ProjectWorkBadge =
    when (tool?.lowercase(java.util.Locale.ROOT)) {
        "write_file", "edit_file", "edit", "write", "multiedit", "apply_patch", "copy_file", "delete_file" -> ProjectWorkBadge.EDITING
        "verify_godot", "check_syntax", "run_tests" -> ProjectWorkBadge.VERIFYING
        "build_apk", "build_android", "assemble_debug" -> ProjectWorkBadge.BUILDING
        else -> ProjectWorkBadge.WORKING
    }

internal data class ProjectLiveStatus(
    val startedAtMillis: Long?,
    val file: WorkspaceFileActivity?,
    val detailLabel: Int? = null,
    val localBuildStage: AndroidBuildStage? = null,
)

private fun workDetailLabel(phase: RunPhase, tool: String?): Int? {
    if (tool != null) return when (tool.lowercase(java.util.Locale.ROOT)) {
        "search_code", "find_symbol", "grep", "glob" -> R.string.project_live_searching
        "list_files", "get_file_outline", "inspect_project" -> R.string.project_live_inspecting
        "verify_godot" -> R.string.project_live_verifying_godot
        "run_tests" -> R.string.cloud_status_running_tests
        else -> null
    }
    return when (phase) {
        RunPhase.PREPARING_RUNTIME -> R.string.run_phase_preparing
        RunPhase.STARTING_PROCESS -> R.string.run_phase_starting
        RunPhase.CONNECTING_PROVIDER -> R.string.run_phase_connecting
        RunPhase.WAITING_FIRST_RESPONSE -> R.string.run_phase_first_response
        RunPhase.STREAMING -> R.string.run_phase_streaming
        RunPhase.RECOVERING -> R.string.run_phase_recovering
        // No success or active-tool claim from a terminal/phase receipt alone.
        else -> null
    }
}

internal fun ProjectWorkBadge?.spinning(): Boolean = this in setOf(
    ProjectWorkBadge.WORKING, ProjectWorkBadge.EDITING, ProjectWorkBadge.BUILDING,
    ProjectWorkBadge.TERMINAL, ProjectWorkBadge.VERIFYING,
)

internal fun AppUiState.workspaceProjectLiveStatus(
    projectId: String, parallel: com.orqen.harness.runtime.ParallelProjectSnapshot?,
    badge: ProjectWorkBadge?,
): ProjectLiveStatus? {
    if (deletingProjectId == projectId || (!badge.spinning() && badge != ProjectWorkBadge.WAITING_APPROVAL)) return null
    val other = parallel?.takeIf { it.projectId == projectId && it.running }
    if (other != null) {
        if (badge == ProjectWorkBadge.WAITING_APPROVAL) return ProjectLiveStatus(other.startedAtMillis, null)
        val tool = other.toolReceipts.lastOrNull {
            !it.isComplete && it.toolSessionId == other.id && it.title.endsWith(" started")
        }?.title?.removeSuffix(" started")
        val file = other.liveFile?.takeIf { it.isVisibleFor(projectId, other.chatId, other.id, running = true) }
        return ProjectLiveStatus(other.startedAtMillis, file, if (file == null) workDetailLabel(other.phase, tool) else null)
    }
    if (activeProject?.id != projectId) return null
    val started = taskStartedAtMillis.takeIf { isRunning && !runPhase.isTerminal && taskFinishedAtMillis == null }
    if (badge == ProjectWorkBadge.WAITING_APPROVAL) return ProjectLiveStatus(started, null)
    if (badge == ProjectWorkBadge.BUILDING && backgroundApkStatusFor(projectId) == BackgroundApkStatus.BUILDING) {
        val localBuild = androidBuildRunning && androidBuildFinishedAtMillis == null &&
            androidBuildStage !in setOf(AndroidBuildStage.IDLE, AndroidBuildStage.COMPLETE, AndroidBuildStage.FAILED,
                AndroidBuildStage.CANCELLED, AndroidBuildStage.INSTALLING, AndroidBuildStage.LAUNCHING)
        if (localBuild) return ProjectLiveStatus(androidBuildStartedAtMillis, null, localBuildStage = androidBuildStage)
        val cloud = cloudBuild?.takeIf { it.projectId == projectId && cloudBuildRunning && cloudBuildStatus.isActive }
        if (cloud != null) return ProjectLiveStatus(cloud.startedAtMillis, null,
            if (cloud.syncIsStale) R.string.project_live_sync_delayed else cloudStatusLabel(cloudBuildStatus))
    }
    val liveAgent = isRunning && !runPhase.isTerminal && taskFinishedAtMillis == null && badge != ProjectWorkBadge.TERMINAL
    val tool = liveProcess.lastOrNull { !it.isComplete && it.title.startsWith("Running ") }
        ?.title?.removePrefix("Running ")
    return ProjectLiveStatus(
        started.takeIf { liveAgent },
        workspaceFileActivity?.takeIf { it.isVisibleFor(projectId, activeChatId, activeSessionId, liveAgent) },
        if (liveAgent) workDetailLabel(runPhase, tool) else null,
    )
}
