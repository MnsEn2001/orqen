package com.orqen.harness.data

import com.orqen.harness.model.ChatMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class AgentTranscriptPersistenceTest {
    @Test fun coalescedWritesKeepTheTerminalReceiptOnlyAfterPersistence() = runBlocking {
        val observed = mutableListOf<String>()
        val receipt = CompletableDeferred<Unit>()
        val writer = AgentTranscriptPersistence({ project, chat, messages ->
            observed += "$project/$chat:${messages.single().text}"
        }, debounceMillis = 10)
        val drain = launch { writer.drain() }
        try {
            writer.offer("p", "c", listOf(ChatMessage(fromUser = false, text = "first"))) {
                observed += "ack"
                receipt.complete(Unit)
            }
            writer.offer("p", "c", listOf(ChatMessage(fromUser = false, text = "final")), null)
            withTimeout(2000) { receipt.await() }
            assertEquals(listOf("p/c:final", "ack"), observed)
        } finally { drain.cancel() }
    }
    @Test fun failedTerminalWriteReportsSettlementWithoutAcknowledgingIt() = runBlocking {
        val observed = mutableListOf<String>()
        val failure = CompletableDeferred<Unit>()
        val writer = AgentTranscriptPersistence({ _, _, messages ->
            observed += "write:${messages.single().text}"
            throw java.io.IOException("disk full")
        }, debounceMillis = 10)
        val drain = launch { writer.drain() }
        try {
            writer.offer("p", "c", listOf(ChatMessage(fromUser = false, text = "old")),
                receipt = { observed += "ack" },
                onWriteFailure = {
                    observed += "failed"
                    failure.complete(Unit)
                },
            )
            writer.offer("p", "c", listOf(ChatMessage(fromUser = false, text = "terminal")), null)
            withTimeout(2000) { failure.await() }
            assertEquals(listOf("write:terminal", "failed"), observed)
        } finally { drain.cancel() }
    }
    @Test fun deletionDoesNotResurrectAQueuedProjectTranscript() = runBlocking {
        val writes = mutableListOf<String>()
        val saved = CompletableDeferred<Unit>()
        val writer = AgentTranscriptPersistence({ project, _, _ -> writes += project }, 10)
        val drain = launch { writer.drain() }
        try {
            writer.offer("gone", "thread", listOf(ChatMessage(fromUser = false, text = "old"))) {
                writes += "unexpected receipt"
            }
            writer.discardProject("gone") { writes += "deleted" }
            writer.offer("other", "thread", emptyList()) { saved.complete(Unit) }
            withTimeout(2000) { saved.await() }
            assertEquals(listOf("deleted", "other"), writes)
        } finally { drain.cancel() }
    }

}
