package com.orqen.harness.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.remember
import com.orqen.harness.model.ChatMessage
import java.time.Instant
import com.orqen.harness.voice.AssistantActivity
import com.orqen.harness.voice.SavedVoiceCall
import com.orqen.harness.voice.VoiceLine

internal sealed interface AssistantTranscriptRow {
    val key: String
    data class Line(override val key: String, val line: VoiceLine) : AssistantTranscriptRow
    data class Activity(override val key: String, val items: List<AssistantActivity>) : AssistantTranscriptRow
}

/** Receipts have a stable turn ID and are displayed at their first real receipt time. */
internal fun transcriptTimeline(saved: SavedVoiceCall): List<AssistantTranscriptRow> {
    val buckets = saved.activity.groupBy { it.turnId.ifBlank { "legacy" } }
        .map { (turn, rows) -> AssistantTranscriptRow.Activity("${saved.id}:turn:$turn", rows) }
        .sortedBy { it.items.first().at }
    var turn = 0
    return buildList {
        saved.lines.forEachIndexed { index, line ->
            while (line.at != null && turn < buckets.size && buckets[turn].items.first().at < line.at) add(buckets[turn++])
            add(AssistantTranscriptRow.Line("${saved.id}:line:$index", line))
        }
        while (turn < buckets.size) add(buckets[turn++])
    }
}

internal fun LazyListScope.assistantTranscriptRows(
    rows: List<AssistantTranscriptRow>, scopeKey: String, live: Boolean,
    projectChatStyle: Boolean = false,
) {
    items(rows, key = { it.key }, contentType = {
        when (it) {
            is AssistantTranscriptRow.Line -> if (it.line.user) "user" else "assistant"
            is AssistantTranscriptRow.Activity -> "activity"
        }
    }) { row ->
        when (row) {
            is AssistantTranscriptRow.Line -> if (projectChatStyle) {
                val message = remember(row) {
                    ChatMessage(id = row.key, fromUser = row.line.user, text = row.line.text,
                        createdAt = row.line.at?.let(Instant::ofEpochMilli) ?: Instant.EPOCH,
                        completedAt = row.line.at?.takeUnless { row.line.user }?.let(Instant::ofEpochMilli))
                }
                MessageBubble(message, onRunInTerminal = null, onOpenAttachment = {}, allowSaveToMemory = false)
            } else VoiceCallBubble(row.line)
            is AssistantTranscriptRow.Activity -> AssistantTranscriptActivity(scopeKey, row, live)
        }
    }
}
