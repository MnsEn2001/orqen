package com.orqen.harness.ui

import com.orqen.harness.voice.AssistantActivity
import com.orqen.harness.voice.SavedVoiceCall
import com.orqen.harness.voice.VoiceLine
import org.junit.Assert.*
import org.junit.Test

class AssistantTranscriptTest {
    @Test fun actualToolReceiptsGroupByTurnBetweenTranscriptLines() {
        val call = SavedVoiceCall("test", 1_000, listOf(
            VoiceLine(true, "one", 1_100), VoiceLine(false, "done", 1_500), VoiceLine(true, "two", 1_600),
        ), listOf(
            AssistantActivity("op1", "mcp_list", "succeeded", 1_102, "turn1"),
            AssistantActivity("op2", "mcp_test", "failed", 1_300, "turn1"),
            AssistantActivity("op3", "project_list", "running", 1_700, "turn2"),
        ))
        val projected = transcriptTimeline(call)
        assertEquals(listOf("test:line:0", "test:turn:turn1", "test:line:1", "test:line:2", "test:turn:turn2"),
            projected.map { it.key })
        val receipt = projected[1] as AssistantTranscriptRow.Activity
        assertEquals(listOf("succeeded", "failed"), receipt.items.map { it.status })
        assertEquals(projected.map { it.key }, transcriptTimeline(call.copy(activity = call.activity.map {
            it.copy(status = "succeeded")
        })).map { it.key })
    }
}
