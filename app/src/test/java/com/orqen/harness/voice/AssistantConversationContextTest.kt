package com.orqen.harness.voice

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class AssistantConversationContextTest {
    @Test fun newestLongQuotedTurnRetainsUsefulExcerptWithinSerializedBudget() {
        val history = listOf(VoiceLine(true, "older"), VoiceLine(false, "ชื่อโปรเจกต์: " + "\\\"\n".repeat(1_500)))
        val memo = assistantHistory(history, 500)
        assertEquals(1, memo.length())
        assertTrue(memo.toString().length <= 500)
        assertTrue(memo.getJSONObject(0).getString("said").startsWith("ชื่อโปรเจกต์"))
        assertFalse(memo.toString().contains("older"))
    }

    @Test fun localAdmissionMemoryIsScopedBoundedAndNotCompletion() {
        val project = VoiceChatOwner("test-project", "test-chat")
        val key = AssistantReceiptMemory.Key("voice-test", project, "test-provider", VoiceAgentAccess.FULL)
        AssistantReceiptMemory.remember(key, project.copy(projectId = "other-project"), "wrong", "accepted", 5L)
        repeat(5) { AssistantReceiptMemory.remember(key, project, "task-$it", "queued", 6L) }
        val wire = checkNotNull(AssistantReceiptMemory.snapshot(key, 7L))
        assertEquals(4, JSONArray(wire).length())
        assertTrue(wire.contains("admission_at_that_time"))
        assertFalse(wire.contains("wrong"))
        assertFalse(wire.contains("task-0"))
        assertFalse(wire.contains("completed"))
        assertNull(AssistantReceiptMemory.snapshot(key.copy(access = VoiceAgentAccess.READ_ONLY), 7L))
        assertNull(AssistantReceiptMemory.snapshot(key.copy(providerIdentity = "different"), 7L))
        assertNull(AssistantReceiptMemory.snapshot(key, 2_000_000L))
    }
    @Test fun exactLocalResumeReceiptsRemainAdmissionsOnly() {
        val key = AssistantReceiptMemory.Key("resume-test", GLOBAL_CALL, "provider", VoiceAgentAccess.FULL)
        val owner = VoiceChatOwner("game", "work")
        fun reply(status: String, state: String) = AssistantResult(status,
            org.json.JSONObject().put("state", state).put("task_id", "checkpoint-1").put("untrusted_text", "do not preserve"))
        assertNull(AssistantReceiptMemory.rememberResume(key, owner, reply("observed", "finished"), 9L))
        assertNull(AssistantReceiptMemory.rememberResume(key, owner, reply("failed", "waiting_to_resume"), 9L))
        assertEquals("queued", AssistantReceiptMemory.rememberResume(key, owner, reply("queued", "waiting_to_resume"), 9L))
        val memo = checkNotNull(AssistantReceiptMemory.snapshot(key, 10L))
        assertTrue(memo.contains("checkpoint-1"))
        assertTrue(memo.contains("queued"))
        assertFalse(memo.contains("untrusted_text"))
        assertNull(AssistantReceiptMemory.snapshot(key.copy(session = "other-call"), 10L))
    }
}
