package com.orqen.harness.runtime

import com.orqen.harness.model.RiskLevel
import com.orqen.harness.model.RunPhase
import com.orqen.harness.model.RuntimeEvent
import com.orqen.harness.model.ToolRequest
import org.junit.Assert.*
import org.junit.Test

class RuntimeNoticeTrackerTest {
    private fun read(session: String = "session", approval: String = "request") = ToolRequest(
        approvalId = approval, sessionId = session, toolName = "Read", explanation = "review",
        affectedPaths = listOf("/workspace/src/Main.kt"), risk = RiskLevel.REVIEW,
    )

    @Test fun claimsExactlyOneLiveScopedRequest() {
        val state = RuntimeNoticeTracker()
        state.begin(1, "project", "chat", 123L)
        state.observe(1, RuntimeEvent.SessionStarted("session"), RunPhase.STARTING_PROCESS, null)
        val request = read()
        state.observe(1, RuntimeEvent.ToolRequested("session", request), RunPhase.EXECUTING_TOOL, "Read")
        assertEquals(123L, state.changes.value!!.startedAtMillis)
        assertFalse(state.claim(2, "project", request))
        assertFalse(state.claim(1, "wrong", request))
        assertFalse(state.claim(1, "project", request.copy(explanation = "changed")))
        assertTrue(state.claim(1, "project", request))
        state.observe(1, RuntimeEvent.ToolRequested("session", request), RunPhase.EXECUTING_TOOL, "Read")
        assertNull(state.changes.value!!.approval)
        assertFalse(state.claim(1, "project", request))
    }

    @Test fun replacementAndCompletionRetireOldApprovals() {
        val state = RuntimeNoticeTracker()
        state.begin(9, "project", null, 50L)
        state.observe(9, RuntimeEvent.SessionStarted("session"), RunPhase.STARTING_PROCESS, null)
        val old = read()
        state.observe(9, RuntimeEvent.ToolRequested("session", old), RunPhase.EXECUTING_TOOL, null)
        state.observe(9, RuntimeEvent.SessionStarted("new"), RunPhase.CONNECTING_PROVIDER, null)
        state.observe(9, RuntimeEvent.ToolRequested("session", old), RunPhase.EXECUTING_TOOL, null)
        assertFalse(state.claim(9, "project", old))
        assertNull(state.changes.value!!.approval)
        val next = read("new", "next-request")
        state.observe(9, RuntimeEvent.ToolRequested("new", next), RunPhase.EXECUTING_TOOL, null)
        state.observe(9, RuntimeEvent.ToolRejected("new", "different-request"), RunPhase.EXECUTING_TOOL, null)
        assertEquals(next, state.changes.value!!.approval)
        state.observe(9, RuntimeEvent.SessionCompleted("new"), RunPhase.COMPLETED, null)
        assertFalse(state.claim(9, "project", next))
        state.clear()
        assertNull(state.changes.value)
    }

    @Test fun keepsLatestActionBetweenRepliesAndClearsItForAnotherRun() {
        val state = RuntimeNoticeTracker()
        state.begin(1, "project", "chat", 123L)
        state.observe(1, RuntimeEvent.SessionStarted("session"), RunPhase.STARTING_PROCESS, null)
        state.observe(1, RuntimeEvent.ToolStarted("session", "edit_file", "src/styles.css"),
            RunPhase.EXECUTING_TOOL, "edit_file")
        assertEquals(RuntimeNoticeAction("Edit", "styles.css"), state.changes.value!!.lastAction)
        state.observe(1, RuntimeEvent.ToolCompleted("session", "edit_file", "Completed successfully"),
            RunPhase.WAITING_FIRST_RESPONSE, null)
        assertNull(state.changes.value!!.toolName)
        assertEquals(RuntimeNoticeAction("Edit", "styles.css"), state.changes.value!!.lastAction)
        state.observe(1, RuntimeEvent.SessionStarted("next"), RunPhase.STARTING_PROCESS, null)
        assertNull(state.changes.value!!.lastAction)
        assertEquals(123L, state.changes.value!!.startedAtMillis)
    }

    @Test fun onlySourceBasenamesAreShownAndNeverShellArguments() {
        assertEquals("styles.css", RuntimeNotificationPrivacy.action("edit_file", "/workspace/site/styles.css")?.fileName)
        assertNull(RuntimeNotificationPrivacy.action("read_file", "private/src/app.js")?.fileName)
        assertNull(RuntimeNotificationPrivacy.action("write_file", "dev-api-token.css")?.fileName)
        assertNull(RuntimeNotificationPrivacy.action("read_file", "src/api-key.js")?.fileName)
        assertNull(RuntimeNotificationPrivacy.action("read_file", "src/api_key.js")?.fileName)
        assertNull(RuntimeNotificationPrivacy.action("write_file", "https://example.org/a.css")?.fileName)
        assertNull(RuntimeNotificationPrivacy.action("Bash", "ls styles.css")?.fileName)
        assertEquals("bash", RuntimeNotificationPrivacy.safeToolIdentifier("Bash"))
        assertNull(RuntimeNotificationPrivacy.safeToolIdentifier("bash --token private"))
        assertNull(RuntimeNotificationPrivacy.safeToolIdentifier("custom_untrusted_tool"))
        assertEquals("ManagedRequestContext.kt", RuntimeNotificationPrivacy.action("edit_file", "src/ManagedRequestContext.kt")?.fileName)
        assertEquals("Player.gd", RuntimeNotificationPrivacy.action("edit_file", "game/scripts/Player.gd")?.fileName)
        assertEquals("maps.json", RuntimeNotificationPrivacy.action("copy_file", "game/data/maps.json")?.fileName)
    }

    @Test fun expandedStatusUsesOneLineWithoutChangingCompactStatus() {
        assertEquals("กำลังแก้โค้ด | index.html",
            RuntimeNotificationPrivacy.expandedLine("กำลังแก้โค้ด…", "index.html"))
        assertEquals("กำลังคิด", RuntimeNotificationPrivacy.expandedLine("กำลังคิด", null))
        assertEquals("Orqen • 1:21:43", RuntimeNotificationPrivacy.cardLine("Orqen", "1:21:43"))
        assertEquals("แก้โค้ด • index.html", RuntimeNotificationPrivacy.cardLine("แก้โค้ด…", "index.html"))
        assertEquals("กำลังคิด", RuntimeNotificationPrivacy.cardLine("กำลังคิด", null))
    }

    @Test fun notificationApproveIsLimitedToAnExactlyDisplayedSingleFileAndRequest() {
        val review = read().copy(toolName = "write_file", risk = RiskLevel.HIGH, explanation = "Replace layout",
            affectedPaths = listOf("site/styles.css"))
        val details = RuntimeNotificationPrivacy.directApprovalDetails(review)!!
        assertEquals(RuntimeNotificationPrivacy.FileDecision.EDIT, details.decision)
        assertEquals("site/styles.css", details.target)
        assertEquals("Replace layout", details.reason)
        assertEquals(RuntimeNotificationPrivacy.FileDecision.DELETE,
            RuntimeNotificationPrivacy.directApprovalDetails(review.copy(toolName = "delete_file"))?.decision)
        assertNull(RuntimeNotificationPrivacy.directApprovalDetails(review.copy(affectedPaths = listOf("a.css", "b.css"))))
        assertNull(RuntimeNotificationPrivacy.directApprovalDetails(review.copy(affectedPaths = listOf("../a.css"))))
        assertNull(RuntimeNotificationPrivacy.directApprovalDetails(review.copy(affectedPaths = listOf(".git/config"))))
        assertNull(RuntimeNotificationPrivacy.directApprovalDetails(review.copy(toolName = "bash", commandPreview = "test")))
        assertNull(RuntimeNotificationPrivacy.directApprovalDetails(review.copy(explanation = "")))
        assertNull(RuntimeNotificationPrivacy.directApprovalDetails(review.copy(explanation = "x".repeat(171))))
        assertNotEquals(RuntimeNotificationPrivacy.approvalFingerprint(review),
            RuntimeNotificationPrivacy.approvalFingerprint(review.copy(affectedPaths = listOf("site/other.css"))))
    }

    @Test fun onlySimpleSingleReviewedReadCanBeApprovedFromShade() {
        val request = read()
        assertEquals("/workspace/src/Main.kt", RuntimeNotificationPrivacy.directReadTarget(request))
        assertNull(RuntimeNotificationPrivacy.directReadTarget(request.copy(risk = RiskLevel.HIGH)))
        assertNull(RuntimeNotificationPrivacy.directReadTarget(request.copy(toolName = "write_file")))
        assertNull(RuntimeNotificationPrivacy.directReadTarget(request.copy(affectedPaths = listOf("/a", "/b"))))
        assertNull(RuntimeNotificationPrivacy.directReadTarget(request.copy(affectedPaths = listOf(".env"))))
        assertNull(RuntimeNotificationPrivacy.directReadTarget(request.copy(commandPreview = "cat x")))
        assertNull(RuntimeNotificationPrivacy.toolName("untrusted text from response"))
    }
    @Test fun batchKeepsBoundedVerifiedReadAndCopyHistoryAcrossGenericProviderWait() {
        val state = RuntimeNoticeTracker()
        state.begin(1, "project", "chat", 5L)
        state.observe(1, RuntimeEvent.SessionStarted("s"), RunPhase.STARTING_PROCESS, null)
        state.observe(1, RuntimeEvent.RuntimeLog("s", ManagedWorkPlan.EVENT_TITLE, "raw plan"),
            RunPhase.WAITING_FIRST_RESPONSE, null)
        fun finished(tool: String, path: String, success: Boolean?) {
            state.observe(1, RuntimeEvent.ToolStarted("s", tool, path), RunPhase.EXECUTING_TOOL, tool)
            state.observe(1, RuntimeEvent.ToolCompleted("s", tool, "private tool result", success),
                RunPhase.WAITING_FIRST_RESPONSE, null)
        }
        finished("read_file", ".ai/kit/maps_and_monsters.json", true)
        assertEquals("maps_and_monsters.json", state.changes.value!!.recentTools.single().action.fileName)
        for (i in 0..4) finished("copy_file", "data/setup-$i.json", i != 4)
        state.observe(1, RuntimeEvent.RunStatus("s", RunPhase.WAITING_FIRST_RESPONSE, "Waiting for provider"),
            RunPhase.WAITING_FIRST_RESPONSE, null)
        val current = state.changes.value!!
        assertEquals(4, current.recentTools.size)
        assertEquals(RuntimeNoticeToolResult(RuntimeNoticeAction("Copy", "setup-4.json"), false), current.recentTools.first())
        assertTrue(current.hasPlan)
        assertFalse(current.toString().contains("private tool result"))
        assertFalse(current.toString().contains("raw plan"))
        state.observe(1, RuntimeEvent.SessionStarted("other"), RunPhase.STARTING_PROCESS, null)
        assertTrue(state.changes.value!!.recentTools.isEmpty())
        assertFalse(state.changes.value!!.hasPlan)
    }
}
