package com.orqen.harness.companion

import org.junit.Assert.*
import org.junit.Test

class CompanionGoalTest {
    private val now = 1_800_000_000_000L
    private fun goal(interval: Long = 0, max: Int = 1) = requireNotNull(CompanionGoal.new(
        "Check", "Inspect the project", GoalMode.PROJECT_WORK, now, 0L, interval, max, "project", "chat", "grant", "id"
    ))

    @Test fun validatesScheduleAndRequiresExactTarget() {
        assertNull(CompanionGoal.new("x", "y", GoalMode.PROJECT_WORK, now, 0, 0, 1))
        assertNull(CompanionGoal.new("x", "y", GoalMode.REMINDER, now, 0, 60_000, 2))
        assertNull(CompanionGoal.new("x", "y", GoalMode.REMINDER, now, 0, 0, 2))
        assertNull(CompanionGoal.new("x", "y", GoalMode.REMINDER, now, -60_000, 0, 1))
        assertNull(CompanionGoal.new("x", "y", GoalMode.REMINDER, now, 0, 900_000, 31))
        assertNotNull(goal())
    }

    @Test fun dueClaimAndExactReceiptAreDistinct() {
        val original = goal()
        assertFalse(original.due(now - 1))
        val claimed = requireNotNull(CompanionGoalPolicy.claim(original, now, "queue"))
        assertEquals(GoalPhase.CLAIMING, claimed.phase)
        assertNull(CompanionGoalPolicy.claim(claimed, now, "duplicate"))
        val queued = CompanionGoalPolicy.receipt(claimed, GoalReceipt.QUEUED, now)
        val running = CompanionGoalPolicy.receipt(queued, GoalReceipt.RUNNING, now)
        assertEquals(GoalPhase.RUNNING, running.phase)
        assertEquals("queue", running.queueId)
        val ended = CompanionGoalPolicy.receipt(running, GoalReceipt.ENDED, now)
        assertEquals(GoalPhase.FINISHED_UNVERIFIED, ended.phase)
        assertEquals(1, ended.runs)
        assertEquals(ended, CompanionGoalPolicy.receipt(ended, GoalReceipt.ENDED, now))
    }

    @Test fun missingReceiptStopsRatherThanReplaysAfterProcessDeath() {
        val claimed = requireNotNull(CompanionGoalPolicy.claim(goal(), now, "queue"))
        val recovered = CompanionGoal.read(claimed.json())
        val missing = CompanionGoalPolicy.receipt(recovered, null, now + 1000)
        assertEquals(GoalPhase.REVIEW, missing.phase)
        assertEquals("receipt_missing", missing.detail)
        assertFalse(missing.due(now + 999999))
        assertEquals(0, missing.runs)
    }

    @Test fun failedAndCancelledNeverAutomaticallyRepeat() {
        val claimed = requireNotNull(CompanionGoalPolicy.claim(goal(900_000, 3), now, "q"))
        assertEquals(GoalPhase.REVIEW, CompanionGoalPolicy.receipt(claimed, GoalReceipt.FAILED, now).phase)
        assertEquals(GoalPhase.REVIEW, CompanionGoalPolicy.receipt(claimed, GoalReceipt.REVIEW, now).phase)
        assertEquals(GoalPhase.CANCELLED, CompanionGoalPolicy.receipt(claimed, GoalReceipt.CANCELLED, now).phase)
    }

    @Test fun recurrenceDoesNotBurstAfterLongOfflinePeriod() {
        val start = goal(900_000, 2)
        val claimed = requireNotNull(CompanionGoalPolicy.claim(start, now, "q1"))
        val late = now + 10_000_000
        val next = CompanionGoalPolicy.receipt(claimed, GoalReceipt.ENDED, late)
        assertEquals(GoalPhase.WAITING, next.phase)
        assertEquals(late + 900_000, next.dueAt)
        assertEquals(1, next.runs)
        assertNotEquals(start.operationId, next.operationId)
        assertFalse(next.due(late))
        val second = requireNotNull(CompanionGoalPolicy.claim(next, next.dueAt, "q2"))
        val ended = CompanionGoalPolicy.receipt(second, GoalReceipt.ENDED, next.dueAt)
        assertEquals(2, ended.runs)
        assertTrue(ended.terminal)
    }

    @Test fun reminderCannotClaimProjectQueue() {
        val reminder = requireNotNull(CompanionGoal.new("Reminder", "Check agenda", GoalMode.REMINDER,
            now, 0, 900_000, 2))
        assertNull(CompanionGoalPolicy.claim(reminder, now, "q"))
        assertNull(CompanionGoalPolicy.remind(reminder, now - 1))
        val next = requireNotNull(CompanionGoalPolicy.remind(reminder, now))
        assertEquals("reminder_delivered", next.detail)
        assertEquals(1, next.runs)
        assertFalse(next.due(now))
    }

    @Test fun jsonPreservesApprovalTargetAndOperationIdentity() {
        val row = goal(900_000, 3).copy(phase = GoalPhase.QUEUED, queueId = "exact", notifiedOccurrence = 0)
        assertEquals(row, CompanionGoal.read(row.json()))
    }

    @Test fun monitoringIsLocalAndOnlyChecksDueProject() {
        val monitor = requireNotNull(CompanionGoal.new("watch", "Check status", GoalMode.PROJECT_MONITOR,
            now, 0, 900_000, 2, projectId = "project"))
        assertNull(CompanionGoalPolicy.claim(monitor, now, "q"))
        assertNull(CompanionGoalPolicy.monitor(monitor, "failed", now - 1))
        val changed = requireNotNull(CompanionGoalPolicy.monitor(monitor, "failed", now))
        assertEquals("monitor:failed", changed.detail)
        assertEquals(1, changed.runs)
        assertEquals(GoalPhase.WAITING, changed.phase)
        assertEquals(GoalPhase.REVIEW, CompanionGoalPolicy.monitor(monitor, null, now)?.phase)
    }

    @Test fun acceptsOnlyKnownIntegralScheduleParametersFromCompatibleModels() {
        val args = org.json.JSONObject().put("delay_minutes", 5).put("repeat_minutes", 15)
            .put("max_runs", 3).put("project_id", 123).put("instruction", true)
        val canonical = CompanionArguments.normalize("companion_schedule_project", args)
        assertEquals("5", canonical.get("delay_minutes"))
        assertEquals("15", canonical.get("repeat_minutes"))
        assertEquals("3", canonical.get("max_runs"))
        assertEquals(123, canonical.get("project_id"))
        assertEquals(true, canonical.get("instruction"))
        assertEquals(5, args.get("delay_minutes"))
        val invalid = org.json.JSONObject().put("delay_minutes", -1).put("repeat_minutes", 1.5)
        assertEquals(-1, CompanionArguments.normalize("companion_schedule_reminder", invalid).get("delay_minutes"))
        assertEquals(1.5, CompanionArguments.normalize("companion_schedule_reminder", invalid).get("repeat_minutes"))
        assertSame(args, CompanionArguments.normalize("project_start_task", args))
    }
}
