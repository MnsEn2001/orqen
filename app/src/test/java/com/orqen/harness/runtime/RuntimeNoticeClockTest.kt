package com.orqen.harness.runtime

import com.orqen.harness.model.RunPhase
import com.orqen.harness.model.RuntimeEvent
import org.junit.Assert.*
import org.junit.Test

class RuntimeNoticeClockTest {
    @Test fun compactChipKeepsTimeFirstAndAllowsTimerOnlyFallback() {
        assertEquals("1:25:24 กำลังคิด", RuntimeNoticeClock.compactChipLabel("1:25:24", "กำลังคิด", true))
        assertEquals("1:25:24", RuntimeNoticeClock.compactChipLabel("1:25:24", "กำลังคิด", false))
        assertEquals("1:25:24", RuntimeNoticeClock.compactChipLabel("1:25:24", "", true))
    }

    @Test fun approvalLabelTakesPrecedenceOverTheClockAndStatus() {
        assertEquals("ยืนยัน", RuntimeNoticeClock.compactChipLabel("1:25:24", "กำลังคิด", true, "ยืนยัน"))
    }

    @Test fun clockKeepsTheOriginalBaseAcrossStatusUpdatesAndHours() {
        val start = 10000L
        assertEquals(4000L, RuntimeNoticeClock.chronometerBase(17000L, 11000L, start))
        assertEquals(4000L, RuntimeNoticeClock.chronometerBase(7210000L, 7204000L, start))
        assertEquals(1000L, RuntimeNoticeClock.chronometerBase(9000L, 1000L, start))
    }

    @Test fun shortChipElapsedTextFitsAndTicksAtTheOriginalSecondBoundary() {
        assertEquals("0:00", RuntimeNoticeClock.compactElapsed(-200L))
        assertEquals("1:05", RuntimeNoticeClock.compactElapsed(65_500L))
        assertEquals("1:20:55", RuntimeNoticeClock.compactElapsed(4_855_400L))
        assertEquals("10h20m", RuntimeNoticeClock.compactElapsed(37_200_000L))
        assertEquals(600L, RuntimeNoticeClock.untilNextSecond(4_855_400L))
    }

    @Test fun reasoningLabelRequiresRealProviderEventAndClearsOnTool() {
        val tracker = RuntimeNoticeTracker()
        tracker.begin(1, "example", null, 10000L)
        tracker.observe(1, RuntimeEvent.SessionStarted("run"), RunPhase.WAITING_FIRST_RESPONSE, null)
        assertFalse(tracker.changes.value!!.reasoningVisible)
        tracker.observe(1, RuntimeEvent.ReasoningProgress("run", 1), RunPhase.STREAMING, null)
        assertTrue(tracker.changes.value!!.reasoningVisible)
        tracker.observe(1, RuntimeEvent.ToolStarted("run", "write_file", "non-public-fixture"), RunPhase.EXECUTING_TOOL, "write_file")
        assertFalse(tracker.changes.value!!.reasoningVisible)
        assertEquals("Write", RuntimeNotificationPrivacy.toolName(tracker.changes.value!!.toolName!!))
    }
}
