package com.orqen.harness.data

/** A new message belongs to the exact stopped task, never a completed/cancelled or different chat. */
internal object InterruptedTaskSteering {
    fun owns(checkpoint: TaskCheckpoint, projectId: String, chatId: String): Boolean =
        checkpoint.projectId == projectId && checkpoint.chatId == chatId &&
            checkpoint.phase !in setOf(TaskPhase.DONE, TaskPhase.CANCELLED, TaskPhase.ARTIFACT_VERIFIED) &&
            !checkpoint.apkReady && checkpoint.originalPrompt.isNotBlank()

    fun append(
        task: TaskCheckpoint,
        instruction: String,
        skill: String?,
        heldBuildMessageId: String? = null,
        heldBuildSummary: String? = null,
        now: Long,
    ): TaskCheckpoint = task.copy(
        resumeAddenda = task.resumeAddenda + instruction,
        resumeSelectedSkill = skill ?: task.resumeSelectedSkill,
        reopenedBuildMessageId = heldBuildMessageId ?: task.reopenedBuildMessageId,
        reopenedBuildSummary = heldBuildSummary ?: task.reopenedBuildSummary,
        lastCheckpointAtMillis = now,
    )

    fun resume(task: TaskCheckpoint, now: Long): TaskCheckpoint = task.copy(
        attempts = task.attempts + 1,
        phase = TaskPhase.RECOVERING,
        pausedByOwner = false,
        // A previous CI attempt cannot certify changes asked for after it started.
        workflowRunId = task.workflowRunId.takeIf { task.reopenedBuildMessageId == null },
        workflowRunAttempt = task.workflowRunAttempt.takeIf { task.reopenedBuildMessageId == null },
        lastCheckpointAtMillis = now,
    )

    fun prompt(task: TaskCheckpoint): String = buildString {
        append(ResumeContext.build(task))
        append("\n\n## Original request (already in progress)\n")
        append(task.originalPrompt)
        if (task.reopenedBuildSummary.isNotBlank()) {
            append("\n\n## Earlier draft summary (not a verified build result)\n")
            append(task.reopenedBuildSummary)
        }
        if (task.resumeAddenda.isNotEmpty()) {
            append("\n\n## New instructions from the user, in send order\n")
            appendLine("Continue the same task and preserve finished work. Apply these additions; where they conflict, the newer user instruction takes precedence. Verify results before declaring success.")
            task.resumeAddenda.forEachIndexed { index, text -> appendLine("\n${index + 1}. $text") }
        }
    }
}
