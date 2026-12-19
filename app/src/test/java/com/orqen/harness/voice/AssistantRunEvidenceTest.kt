package com.orqen.harness.voice

import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.ChatMessage
import org.junit.Assert.*
import org.junit.Test

class AssistantRunEvidenceTest {
    @Test fun onlyCurrentWorkReceiptsAreSentAndFailuresRemainUntrusted() {
        val old = ChatMessage(fromUser = false, text = "", workItems = listOf(
            ActivityItem("obsolete completed", "old data", executionSucceeded = false)))
        val user = ChatMessage(fromUser = true, text = "latest")
        val done = ChatMessage(fromUser = false, text = "", workItems = listOf(
            ActivityItem("read_file completed", "private source", executionSucceeded = true),
            ActivityItem("check_syntax completed", "Line 17: invalid token sk-example12345678901234", executionSucceeded = false),
            ActivityItem("private trace", "hidden reasoning"),
            ActivityItem("build completed", "old bridge without verdict", toolFinishedAtMillis = 44)))
        val snapshot = AssistantRunEvidence.snapshot(listOf(old, user, done), emptyList(), 12, "interrupted", null)
        assertEquals(1, snapshot.getInt("failed_receipts"))
        assertEquals("unconfirmed", snapshot.getJSONArray("untrusted_latest_tool_receipts").getJSONObject(2).getString("outcome"))
        assertTrue(snapshot.toString().contains("Line 17"))
        listOf("obsolete", "private source", "sk-example", "hidden reasoning").forEach { assertFalse(snapshot.toString().contains(it)) }
    }

    @Test fun liveFailureAndRuntimeStopAreKeptSeparate() {
        val snapshot = AssistantRunEvidence.snapshot(emptyList(), listOf(
            ActivityItem("verify_godot started", "", isComplete = false, toolStartedAtMillis = 33)),
            1, "running", "ORQEN_MANAGED_BUDGET")
        assertEquals("running", snapshot.getJSONArray("untrusted_latest_tool_receipts").getJSONObject(0).getString("outcome"))
        assertEquals("ORQEN_MANAGED_BUDGET", snapshot.getString("untrusted_terminal_failure"))
    }
}
