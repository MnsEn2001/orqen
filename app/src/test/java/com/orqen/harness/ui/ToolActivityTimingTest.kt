package com.orqen.harness.ui

import com.orqen.harness.model.ActivityItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ToolActivityTimingTest {
    private fun reading(session: String) =
        ActivityItem("Running read_file", "src/Main.kt", isComplete = false,
            toolStartedAtMillis = 100L, toolStartedElapsedMillis = 10L, toolSessionId = session)

    @Test fun matchingIgnoresOtherSessionAndSupportsInterleavedStatus() {
        assertEquals(1, matchingToolActivity(listOf(reading("old"), reading("new").copy(isComplete = true),
            ActivityItem("Planning", "next")), "new", "read_file"))
        assertEquals(-1, matchingToolActivity(listOf(reading("old")), "new", "read_file"))
        assertEquals(-1, matchingToolActivity(listOf(reading("new")), "new", "write_file"))
    }

    @Test fun matchingDoesNotGuessForOverlappingSameName() {
        assertEquals(-1, matchingToolActivity(listOf(reading("same"), reading("same")), "same", "read_file"))
    }

    @Test fun elapsedTimeIgnoresMissingAndResetClock() {
        assertEquals(0L, elapsedToolMillis(10L, 10L))
        assertEquals(25L, elapsedToolMillis(10L, 35L))
        assertNull(elapsedToolMillis(20L, 5L))
        assertNull(elapsedToolMillis(null, 20L))
    }

    @Test fun timingRemainsAccessibleForNonstandardToolAndDoesNotShowFakeLiveHistory() {
        val item = reading("s").copy(title = "Unrecognized tool", toolFinishedAtMillis = 110L, toolDurationMillis = 25L)
        val entry = AiStatusTimeline.savedEntries(listOf(com.orqen.harness.model.ChatMessage(
            id = "message", fromUser = false, text = "", workItems = listOf(item),
        ))).single()
        assertEquals(AiStatusKind.TOOL, entry.kind)
        assertEquals(true, entry.hasToolTiming)
        assertEquals(25L, entry.toolDurationMillis)
        assertNull(entry.liveToolElapsedStartMillis)
    }
}
