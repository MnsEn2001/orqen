package com.orqen.harness.data

import com.orqen.harness.model.ChatMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

/**
 * Serializes transcript commits independently of UI state updates. Terminal receipts
 * are carried forward when intermediate snapshots are coalesced, and only run after
 * the final write for that chat succeeds. The event store retains unacknowledged
 * outcomes if this writer is absent or a write fails.
 */
internal class AgentTranscriptPersistence(
    private val write: (String, String, List<ChatMessage>) -> Unit,
    private val debounceMillis: Long,
) {
    private data class Snapshot(
        val projectId: String, val chatId: String, val messages: List<ChatMessage>,
        val receipts: List<() -> Unit>,
        val failures: List<() -> Unit>,
    )
    private val queue = Channel<Snapshot>(Channel.UNLIMITED)
    private val writeLock = Any()
    private val deletedProjects = mutableSetOf<String>()

    /** Serialize project deletion with writes; queued snapshots must not recreate its chats. */
    fun discardProject(projectId: String, delete: () -> Unit) = synchronized(writeLock) {
        delete()
        deletedProjects.add(projectId)
        Unit
    }

    fun offer(projectId: String, chatId: String, messages: List<ChatMessage>, receipt: (() -> Unit)?) =
        offer(projectId, chatId, messages, receipt, null)

    fun offer(
        projectId: String, chatId: String, messages: List<ChatMessage>,
        receipt: (() -> Unit)?, onWriteFailure: (() -> Unit)?,
    ) {
        if (queue.trySend(Snapshot(projectId, chatId, messages, listOfNotNull(receipt), listOfNotNull(onWriteFailure))).isFailure) {
            onWriteFailure?.invoke()
        }
    }

    suspend fun drain() {
        for (pending in queue) {
            delay(debounceMillis)
            val latest = linkedMapOf((pending.projectId to pending.chatId) to pending)
            while (true) {
                val next = queue.tryReceive().getOrNull() ?: break
                val key = next.projectId to next.chatId
                val previous = latest[key]
                latest[key] = if (previous == null) next else next.copy(
                    receipts = previous.receipts + next.receipts, failures = previous.failures + next.failures,
                )
            }
            latest.values.forEach { snapshot ->
                val result = synchronized(writeLock) {
                    if (snapshot.projectId in deletedProjects) null
                    else runCatching { write(snapshot.projectId, snapshot.chatId, snapshot.messages) }
                }
                result?.onSuccess { snapshot.receipts.forEach { receipt -> runCatching { receipt() } } }
                    ?.onFailure { snapshot.failures.forEach { failure -> runCatching { failure() } } }
            }
        }
    }
}
