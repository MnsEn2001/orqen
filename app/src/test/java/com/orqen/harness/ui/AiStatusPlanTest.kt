package com.orqen.harness.ui

import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.ChatMessage
import org.junit.Assert.*
import org.junit.Test

class AiStatusPlanTest {
    private fun plan(detail: String) = ActivityItem("Localized title", detail, isWorkPlan = true)
    private fun message(vararg items: ActivityItem) = ChatMessage(fromUser = false, text = "", workItems = items.toList())
    private fun user(id: String) = ChatMessage(id = id, fromUser = true, text = "Task")

    @Test fun `journal steps map to progress states and retain blockers`() {
        val steps = AiStatusPlan.parse("✓ 1. Read\n◐ 2. Write\n! 3. Test · Kotlin not available\n○ 4. Verify")
        assertEquals(listOf(AiPlanStepState.DONE, AiPlanStepState.WORKING, AiPlanStepState.BLOCKED,
            AiPlanStepState.QUEUED), steps.map { it.state })
        assertEquals("Test · Kotlin not available", steps[2].title)
        assertEquals(AiPlanStepState.QUEUED, AiStatusPlan.parse("1. Read\n2. Test").last().state)
        assertTrue(AiStatusPlan.parse("✓ 1. Read\n! 3. Test").isEmpty())
    }

    @Test fun `only the last snapshot per turn survives and old plans are not marked current`() {
        val a1 = plan("◐ 1. Read\n○ 2. Edit")
        val a2 = plan("✓ 1. Read\n◐ 2. Edit")
        val history = AiStatusPlan.saved(listOf(user("one"), message(a1), message(a2), user("two")))
        assertNull(history.current)
        assertEquals(1, history.older.size)
        assertEquals(AiPlanStepState.DONE, history.older.single().steps.first().state)
        assertNull(AiStatusPlan.fromItem("tool", ActivityItem("read_file", a1.detail)))
    }

    @Test fun `activity overflow preserves plan and newest entries without exceeding the limit`() {
        val workPlan = plan("✓ 1. Read\n◐ 2. Write")
        val entries = listOf(workPlan) + (1..40).map { ActivityItem("read_$it", "") }
        assertEquals(listOf(workPlan, entries[39], entries[40]), entries.keepLatestWorkItems(3))
    }
}
