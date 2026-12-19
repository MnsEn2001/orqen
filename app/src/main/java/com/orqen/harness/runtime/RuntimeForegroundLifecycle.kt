package com.orqen.harness.runtime

/** Provider completions are for a session, not necessarily the enclosing task. */
internal object RuntimeForegroundLifecycle {
    fun acceptsLifecycle(owned: Boolean, coordinator: Boolean, running: Boolean, terminal: Boolean): Boolean =
        coordinator || !owned && (!terminal || running)

    enum class AgentEnd { KEEP, STOP_FAILED, FINALIZE_SUMMARY }

    fun agentEnd(
        ownsTerminalEvent: Boolean,
        failed: Boolean,
        liveOwner: Boolean,
        newBuildHandoff: Boolean,
    ): AgentEnd = when {
        !ownsTerminalEvent || liveOwner || newBuildHandoff -> AgentEnd.KEEP
        // A paused checkpoint or a cached Actions status does not own a foreground service.
        // Do not leave a failed turn's timer running while the user must choose to continue.
        failed -> AgentEnd.STOP_FAILED
        else -> AgentEnd.FINALIZE_SUMMARY
    }

    // A receipt means the host settled, not that a required build or transcript succeeded.
    fun shouldRetireAgentNotice(
        running: Boolean, coordinator: Boolean, agentStage: Boolean,
        noticeEpoch: Long, receiptEpoch: Long, currentEpoch: Long, hostLive: Boolean,
    ): Boolean = running && coordinator && agentStage && !hostLive &&
        receiptEpoch > 0 && noticeEpoch == receiptEpoch && receiptEpoch == currentEpoch

    fun startWall(previous: Long, now: Long, running: Boolean, owned: Boolean): Long =
        if (previous > 0L && (running || owned)) previous else now
}
