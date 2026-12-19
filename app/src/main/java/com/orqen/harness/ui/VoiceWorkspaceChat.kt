package com.orqen.harness.ui

import com.orqen.harness.model.ChatMessage
import com.orqen.harness.model.RunPhase
import com.orqen.harness.runtime.ParallelProjectSnapshot
import com.orqen.harness.voice.GlobalQueuePhase
import com.orqen.harness.voice.GlobalVoiceWork
import com.orqen.harness.voice.VoiceWorkStatus
import java.time.Instant

internal fun mergeScopedVoiceMessages(
    current: List<ChatMessage>, observed: List<ChatMessage>,
): List<ChatMessage> {
    val known = current.mapTo(hashSetOf()) { it.id }
    val additions = observed.filter { known.add(it.id) }
    return if (additions.isEmpty()) current else current + additions
}

internal fun ParallelProjectSnapshot?.scopedChat(project: String?, chat: String?) =
    this?.takeIf { it.fileOnly && it.projectId == project && it.chatId == chat }

internal fun ParallelProjectSnapshot.scopedRows(): List<ChatMessage> =
    messages.orEmpty().filter {
        it.id == userMessageId || it.id == "assistant-result:$id" ||
            it.id == "work:$id:$startedAtMillis:0"
    }

internal fun queuedVoiceChatRows(
    project: String?, chat: String?, tasks: List<GlobalVoiceWork>, text: String,
): List<ChatMessage> = tasks.filter {
    it.projectId == project && it.chatId == chat && it.resumedTaskId == null &&
        it.phase in setOf(GlobalQueuePhase.QUEUED, GlobalQueuePhase.CLAIMED)
}.map {
    ChatMessage(id = "assistant-queued:${it.id}", fromUser = false,
        text = "$text\n${it.intent}", createdAt = Instant.ofEpochMilli(it.queuedAt))
}

internal fun scopedQueueWatch(
    phase: GlobalQueuePhase, queued: String, review: String, ended: String, failed: String,
): VoiceWorkStatus = when (phase) {
    GlobalQueuePhase.QUEUED, GlobalQueuePhase.CLAIMED -> VoiceWorkStatus(busy = true, update = queued)
    GlobalQueuePhase.ADMITTED -> VoiceWorkStatus(busy = true)
    GlobalQueuePhase.ENDED -> VoiceWorkStatus(busy = false, answer = ended)
    GlobalQueuePhase.FAILED, GlobalQueuePhase.CANCELLED -> VoiceWorkStatus(busy = false, answer = failed, failed = true)
    GlobalQueuePhase.REVIEW, GlobalQueuePhase.RECOVERY_REVIEW -> VoiceWorkStatus(busy = false, answer = review, failed = true)
}

internal fun workspaceVoiceChatState(
    base: AppUiState, run: ParallelProjectSnapshot?, tasks: List<GlobalVoiceWork>, queuedLabel: String,
): AppUiState {
    val exact = run.scopedChat(base.activeProject?.id, base.activeChatId)
    val persisted = mergeScopedVoiceMessages(base.messages, exact?.scopedRows().orEmpty())
    val rows = persisted + queuedVoiceChatRows(base.activeProject?.id, base.activeChatId, tasks, queuedLabel)
    return if (exact?.running == true && !base.isRunning) base.copy(
        messages = rows, isRunning = true, activeSessionId = exact.id,
        runPhase = when {
            exact.toolReceipts.isNotEmpty() -> RunPhase.EXECUTING_TOOL
            exact.liveAnswer.isNotBlank() -> RunPhase.STREAMING
            else -> RunPhase.WAITING_FIRST_RESPONSE
        },
        liveThinking = true, taskStartedAtMillis = exact.startedAtMillis,
        workSegmentStartedAtMillis = exact.startedAtMillis, taskFinishedAtMillis = null,
        liveProcess = exact.toolReceipts, liveAnswer = exact.liveAnswer, liveAnswerId = "voice-live:${exact.id}",
        pendingApproval = exact.approval,
    ) else base.copy(messages = rows)
}
