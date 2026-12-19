package com.orqen.harness.ui

/** A follow-up must not migrate to a different chat or a changed workspace root. */
internal data class ProjectTurnScope(val projectId: String, val chatId: String, val rootPath: String)

internal object ProjectWorkQueuePolicy {
    fun <T> next(queued: Iterable<T>, selected: ProjectTurnScope, scope: (T) -> ProjectTurnScope): T? =
        queued.firstOrNull { scope(it) == selected }

    fun ownsTerminalReceipt(taskId: String?, sessionId: String?, receiptTaskId: String?, receiptSessionId: String?): Boolean =
        taskId != null && receiptTaskId == taskId && !sessionId.isNullOrBlank() && receiptSessionId == sessionId

    /**
     * A supervised retry may rotate its session while the screen misses SessionStarted.
     * Only a durable, scoped terminal receipt for the same logical task can settle that
     * mismatch, and only after the agent and any recovery owner are both gone.
     */
    fun ownsSettledLogicalTurn(taskId: String?, receiptTaskId: String?, receiptSessionId: String?,
                               receiptEventId: String?, ownerActive: Boolean): Boolean =
        !ownerActive && !taskId.isNullOrBlank() && taskId == receiptTaskId &&
            !receiptSessionId.isNullOrBlank() && !receiptEventId.isNullOrBlank()

    fun canDrain(visible: Boolean, agentRunning: Boolean, buildRunning: Boolean, otherOwner: Boolean): Boolean =
        visible && !agentRunning && !buildRunning && !otherOwner

    /** A deliberately deferred APK owns the turn, but cannot accept agent steering. */
    fun canSteer(running: Boolean, waitingForBuild: Boolean): Boolean = running && !waitingForBuild
}
