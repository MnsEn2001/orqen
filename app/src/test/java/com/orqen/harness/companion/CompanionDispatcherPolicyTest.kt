package com.orqen.harness.companion

import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

class CompanionDispatcherPolicyTest {
    private val now = 1_800_000_000_000L
    private fun goal() = requireNotNull(CompanionGoal.new("Run", "Inspect project", GoalMode.PROJECT_WORK,
        now, 0, 900_000, 2, "p", "c", "grant", "g"))
    private class Ledger(initial: CompanionGoal) : CompanionLedger {
        override val readable = true
        override val goals = MutableStateFlow(listOf(initial))
        override fun replace(expected: CompanionGoal, next: CompanionGoal): Boolean {
            if (goals.value.single() != expected) return false
            goals.value = listOf(next)
            return true
        }
    }
    private class Host(private val ledger: Ledger) : CompanionGoalHost {
        var grant = "grant"
        var submissions = 0
        var receipt: GoalReceipt? = null
        var queue = ""
        override fun companionTarget(projectId: String, chatId: String) = CompanionTarget(projectId, chatId, "selected", grant)
        override fun companionEnqueue(goal: CompanionGoal): Boolean {
            assertEquals(GoalPhase.CLAIMING, ledger.goals.value.single().phase)
            assertEquals(goal.queueId, ledger.goals.value.single().queueId)
            submissions++
            queue = goal.queueId
            receipt = GoalReceipt.QUEUED
            return true
        }
        override fun companionReceipt(goal: CompanionGoal) = receipt.takeIf { goal.queueId == queue }
        override fun projectStatus(projectId: String) = JSONObject().put("state", "failed")
    }
    @Test fun claimingIsDurableBeforeHostSubmissionAndNoDuplicateAfterReattach() {
        val ledger = Ledger(goal())
        val host = Host(ledger)
        CompanionDispatcher(ledger, host).tick(now)
        assertEquals(GoalPhase.QUEUED, ledger.goals.value.single().phase)
        CompanionDispatcher(ledger, host).tick(now + 100)
        assertEquals(1, host.submissions)
        host.receipt = GoalReceipt.ENDED
        CompanionDispatcher(ledger, host).tick(now + 200)
        assertEquals(1, ledger.goals.value.single().runs)
        assertEquals(GoalPhase.WAITING, ledger.goals.value.single().phase)
        assertEquals(1, host.submissions)
    }
    @Test fun changedGrantRejectsBeforeSubmissionAndSignalsReview() {
        val ledger = Ledger(goal())
        val host = Host(ledger).apply { grant = "changed" }
        val events = mutableListOf<CompanionGoal>()
        CompanionDispatcher(ledger, host) { events += it }.tick(now)
        assertEquals(0, host.submissions)
        assertEquals("route_changed", ledger.goals.value.single().detail)
        assertEquals(1, events.size)
    }
    @Test fun interruptedClaimDoesNotRerunWithoutReceipt() {
        val ledger = Ledger(requireNotNull(CompanionGoalPolicy.claim(goal(), now, "old")))
        val host = Host(ledger)
        CompanionDispatcher(ledger, host).tick(now + 100)
        assertEquals(0, host.submissions)
        assertEquals(GoalPhase.REVIEW, ledger.goals.value.single().phase)
    }
    @Test fun monitorOnlySignalsChangesAndNeverSubmitsWork() {
        val ledger = Ledger(requireNotNull(CompanionGoal.new("Monitor", "Observe", GoalMode.PROJECT_MONITOR,
            now, 0, 900_000, 2, projectId = "p")))
        val host = Host(ledger)
        val events = mutableListOf<CompanionGoal>()
        val dispatcher = CompanionDispatcher(ledger, host) { events += it }
        dispatcher.tick(now)
        dispatcher.tick(now + 900_000)
        assertEquals(0, host.submissions)
        assertEquals(1, events.size)
        assertEquals(2, ledger.goals.value.single().runs)
    }
}
