package com.orqen.harness.ui

import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.ChatMessage
import com.orqen.harness.runtime.ManagedPublicProgress
import org.junit.Assert.*
import org.junit.Test

class AiStatusPresentationTest {
    private fun plan(value: String) = ActivityItem("Plan", value, isWorkPlan = true)

    @Test fun stepDurationsCarryAcrossSegmentsAndStopAtTransition() {
        val (first, start) = AiStatusPlan.record(plan("◐ 1. Edit\n○ 2. Test"), null, "run", 1_000)
        assertEquals(1, start?.number)
        val flushed = AiStatusPlan.freeze(first, 5_000)
        val saved = ChatMessage(fromUser = false, text = "", workItems = listOf(flushed))
        assertNull(AiStatusPlan.lastForSession(emptyList(), listOf(saved), "other"))
        val previous = AiStatusPlan.lastForSession(emptyList(), listOf(saved), "run")
        val (sameStep, repeated) = AiStatusPlan.record(plan(first.detail), previous, "run", 7_000)
        assertNull(repeated)
        assertEquals(6_000L, sameStep.planElapsedMillis[1])
        val (testing, next) = AiStatusPlan.record(plan("✓ 1. Edit\n◐ 2. Test"), sameStep, "run", 9_000)
        assertEquals(2, next?.number)
        assertEquals(8_000L, testing.planElapsedMillis[1])
        assertEquals(mapOf(1 to 8_000L, 2 to 2_500L),
            AiStatusPlan.freeze(testing, 11_500).planElapsedMillis)
    }

    @Test fun typedToolFailureStaysProblemEvenWhenExistingTitleSaysCompleted() {
        val rows = AiStatusTimeline.entries(emptyList(), listOf(
            ActivityItem("verify_godot completed", "project.godot", executionSucceeded = false),
            ActivityItem("read_file completed", "known_error.txt", executionSucceeded = true, toolFinishedAtMillis = 99)
        ), null)
        assertEquals(listOf(AiStatusKind.PROBLEM, AiStatusKind.TOOL), rows.map { it.kind })
        assertEquals(listOf(false, true), rows.map { it.succeeded })
    }

    @Test fun onlyShortPublicProgressIsShownAndDuplicatesStayCollapsed() {
        val progress = ManagedPublicProgress()
        val prose = "กำลังตรวจฉากหลักก่อนรันทดสอบ"
        assertEquals(prose, progress.take(prose))
        assertNull(progress.take(prose))
        assertNull(progress.take("Thinking: private notes"))
        assertNull(progress.take("```kt\nval secret = 5\n```"))
        assertNull(progress.take(null))
    }
}
