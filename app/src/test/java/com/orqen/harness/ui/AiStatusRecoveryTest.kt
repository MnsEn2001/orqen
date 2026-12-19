package com.orqen.harness.ui

import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.ChatMessage
import org.junit.Assert.*
import org.junit.Test

class AiStatusRecoveryTest {
    private fun event(id: String = "repair-1", status: String = "fixing") = """
        {"id":"$id","issue":"Repair game scene","status":"$status",
        "steps":[{"title":"Inspect parse error","state":"done"},{"title":"Run verifier","state":"working"}],
        "detail":"Authorization: Bearer sk-fixture123456789012"}
    """.trimIndent()

    @Test fun progressUpdatesReplaceOnlySamePlanInSameSession() {
        val a = AiStatusRecovery.record("run-A", event())!!
        val b = AiStatusRecovery.record("run-B", event())!!
        val resolved = AiStatusRecovery.record("run-A", event(status = "resolved"))!!
        val live = AiStatusRecovery.append(listOf(a, b), resolved)
        assertEquals(2, live.size)
        val plans = AiStatusRecovery.collect(emptyList(), live)
        assertEquals(listOf("run-A", "run-B"), plans.map { it.sessionId })
        assertEquals(listOf(RecoveryStatus.RESOLVED, RecoveryStatus.FIXING), plans.map { it.status })
        assertEquals(listOf(RecoveryStepState.DONE, RecoveryStepState.WORKING), plans.first().steps.map { it.state })
    }

    @Test fun recoverySnapshotsNeverBecomeUnstructuredActivity() {
        val snapshot = AiStatusRecovery.record("run-A", event())!!
        val history = listOf(ChatMessage(fromUser = false, text = "", workItems = listOf(snapshot)))
        val stored = AiStatusRecovery.collect(history).single()
        assertEquals("Repair game scene", stored.issue)
        assertTrue(stored.detail.contains("[REDACTED]"))
        assertFalse(snapshot.recoveryPlanPayload.orEmpty().contains("sk-fixture"))
        assertTrue(snapshot.detail.isEmpty())
        assertTrue(AiStatusTimeline.entries(history, emptyList(), null).isEmpty())
    }

    @Test fun recoveryAndNormalPlanSurviveActivityWindowPruning() {
        val snapshot = AiStatusRecovery.record("run-A", event())!!
        val plan = ActivityItem("Work plan", "1. Test", isWorkPlan = true)
        val tool = ActivityItem("edit_file", "game.gd")
        val list = listOf(snapshot, plan) + List(60) { tool }
        assertEquals(listOf(snapshot, plan, tool), list.keepLatestWorkItems(3))
    }

    @Test fun invalidOrUnknownPayloadIsNeverShown() {
        assertNull(AiStatusRecovery.record("run-A", event(status = "invented")))
        assertNull(AiStatusRecovery.record("run-A", event(id = "")))
        assertNull(AiStatusRecovery.record("run-A", "not JSON"))
    }
}
