package com.orqen.harness.ui

import com.orqen.harness.model.ChatMessage
import com.orqen.harness.model.Project
import com.orqen.harness.model.RunPhase
import com.orqen.harness.runtime.ParallelProjectSnapshot
import com.orqen.harness.runtime.PermissionMode

internal enum class WorkspaceEntryTool { TERMINAL, SWARMS, APK, GODOT, GITHUB }
internal data class WorkspaceToolHandoff(
    val projectId: String, val chatId: String, val tool: WorkspaceEntryTool,
    val binding: com.orqen.harness.workflow.WorkspaceWorkflowBinding? = null,
) {
    fun matches(project: String?, chat: String?) = projectId == project && chatId == chat
}

/** Project B's status cannot inherit project A's primary approvals, plans or history. */
internal fun concurrentWorkspaceStatus(
    project: Project, chatId: String?, messages: List<ChatMessage>, candidate: ParallelProjectSnapshot?,
    permissions: PermissionMode, workingLabel: String, waitingLabel: String,
): AppUiState {
    val exact = candidate?.takeIf { it.projectId == project.id && it.chatId == chatId && chatId != null }
    val live = exact?.takeIf { it.running }
    return AppUiState(
        activeProject = project, activeChatId = chatId, messages = messages,
        isRunning = live != null, activeSessionId = live?.id,
        taskStartedAtMillis = exact?.startedAtMillis, taskFinishedAtMillis = exact?.finishedAtMillis,
        pendingApproval = live?.approval, liveProcess = live?.let { listOfNotNull(it.plan) + it.recoveryPlans + it.toolReceipts }.orEmpty(),
        workspaceFileActivity = live?.liveFile,
        projectPermissionMode = permissions,
        statusRowTitle = when {
            live?.approval != null -> waitingLabel
            live != null -> workingLabel
            else -> ""
        },
        runPhase = when {
            live?.toolReceipts?.any { !it.isComplete } == true -> RunPhase.EXECUTING_TOOL
            !live?.liveAnswer.isNullOrBlank() -> RunPhase.STREAMING
            live != null -> RunPhase.PREPARING_RUNTIME
            exact?.problem != null -> RunPhase.FAILED
            exact?.finishedAtMillis != null -> RunPhase.COMPLETED
            else -> RunPhase.PREPARING_RUNTIME
        },
    )
}
