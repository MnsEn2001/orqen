package com.orqen.harness.ui

import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.ChatMessage
import org.junit.Assert.*
import org.junit.Test

class AiStatusTimelineTest {
    @Test fun copiesCheckedRowsOrEverythingWithoutReasoningOrCredentials() {
        val history = listOf(
            ChatMessage(fromUser = true, text = "Request"),
            ChatMessage(fromUser = false, text = "Result", workItems = listOf(
                ActivityItem("Think", "private reasoning"), ActivityItem("read_file completed", "index.html"),
                ActivityItem("Task stopped", "Authorization: Bearer sk-fixture123456789012"))))
        val live = listOf(ActivityItem("Running write_file", "style.css", isComplete = false))
        val rows = AiStatusTimeline.entries(history, live, null)
        assertEquals(listOf(AiStatusKind.TOOL, AiStatusKind.PROBLEM, AiStatusKind.TOOL), rows.map { it.kind })
        assertTrue(rows.last().pending)
        val selected = AiStatusTimeline.copy(rows, setOf(rows[1].key))
        assertTrue(selected.contains("Task stopped"))
        assertFalse(selected.contains("index.html"))
        val all = AiStatusTimeline.copy(rows)
        assertTrue(all.contains("style.css"))
        assertTrue(all.contains("[REDACTED]"))
        assertFalse(all.contains("sk-fixture"))
        assertFalse(all.contains("private reasoning"))
    }

    @Test fun newestEightAndOlderPagesCoverLargeHistoryWithoutOverlap() {
        val message = ChatMessage(fromUser = false, text = "Result",
            workItems = (0..97).map { ActivityItem("read_file completed", "file-$it") })
        val chronological = AiStatusTimeline.entries(listOf(message), emptyList(), null)
        val newest = chronological.asReversed()
        val lastPage = AiStatusTimeline.olderPageCount(newest.size)
        assertEquals(5, lastPage)
        assertEquals((97 downTo 90).map { "file-$it" }, AiStatusTimeline.page(newest, 0).map { it.detail })
        val pages = (0..lastPage).map { AiStatusTimeline.page(newest, it) }
        assertEquals(listOf(8, 20, 20, 20, 20, 10), pages.map { it.size })
        assertEquals(newest, pages.flatten())
        assertEquals(pages.last(), AiStatusTimeline.page(newest, Int.MAX_VALUE))
        assertEquals(pages.first(), AiStatusTimeline.page(newest, -1))

        val chosen = setOf(pages.first().first().key, pages.last().last().key)
        assertTrue(AiStatusTimeline.copy(chronological, chosen).contains("file-0"))
        assertTrue(AiStatusTimeline.copy(chronological, chosen).contains("file-97"))
        assertFalse(AiStatusTimeline.copy(chronological, chosen).contains("file-20"))
    }

    @Test fun noOlderPageWhenEightOrFewerEventsMatchTheFilter() {
        assertEquals(0, AiStatusTimeline.olderPageCount(0))
        assertEquals(0, AiStatusTimeline.olderPageCount(8))
        assertEquals(1, AiStatusTimeline.olderPageCount(9))
        assertTrue(AiStatusTimeline.page(emptyList(), 1).isEmpty())
    }

    @Test fun managedReadersWritersChecksAndFailuresHaveDifferentKinds() {
        val rows = AiStatusTimeline.entries(emptyList(), listOf(
            ActivityItem("read_file completed", "build.gradle.kts"),
            ActivityItem("Running edit_file", "tests.js"),
            ActivityItem("check_syntax completed", "app.js"),
            ActivityItem("edit_file failed", "Could not write"),
        ), null)
        assertEquals(listOf(ActivityPhaseKind.READING, ActivityPhaseKind.WRITING, ActivityPhaseKind.CHECKING),
            rows.take(3).map { it.phase })
        assertEquals(AiStatusKind.PROBLEM, rows.last().kind)
    }

    @Test fun latestIncludesLiveToolActivityBeforeSavedHistory() {
        val message = ChatMessage(fromUser = false, text = "Result",
            workItems = (0..20).map { ActivityItem("read_file completed", "file-$it") })
        val saved = AiStatusTimeline.savedEntries(listOf(message))
        val rows = AiStatusTimeline.withLive(saved, listOf(ActivityItem("Running write_file", "working", false)), null)
        val first = AiStatusTimeline.page(rows.asReversed(), 0).first()
        assertEquals("working", first.detail)
        assertTrue(first.pending)
        assertEquals("file-20", saved.last().detail)
    }

    @Test fun activeOperationUsesRealReceiptAndStopsBeingActiveWhenRunFinishes() {
        val live = listOf(
            ActivityItem("Running edit_file", "game.gd", isComplete = false, toolStartedAtMillis = 4_000L,
                toolStartedElapsedMillis = 2_000L),
            ActivityItem("Generic status", "", isComplete = false),
        )
        val rows = AiStatusTimeline.entries(emptyList(), live, null)
        val current = AiStatusTimeline.latestOperation(rows, true)!!
        assertEquals("game.gd", current.entry.detail)
        assertTrue(current.active)
        assertEquals(1_000L, current.ageMillis(99_999L, 3_000L))
        val inactive = AiStatusTimeline.latestOperation(rows, false)!!
        assertFalse(inactive.active)
        assertEquals(2_000L, inactive.ageMillis(6_000L, 3_000L))
    }

    @Test fun latestOperationPrefersCompletionTimestampAndNeverInventsAge() {
        val live = listOf(
            ActivityItem("read_file completed", "newer", toolStartedAtMillis = 2_000L,
                toolFinishedAtMillis = 7_000L, executionSucceeded = true),
            ActivityItem("edit_file completed", "older", toolStartedAtMillis = 3_000L,
                toolFinishedAtMillis = 6_000L, executionSucceeded = true),
            ActivityItem("Summary", "Not a tool receipt"),
        )
        val rows = AiStatusTimeline.entries(emptyList(), live, null)
        assertEquals("newer", AiStatusTimeline.latestOperation(rows, true)!!.entry.detail)
        assertNull(AiStatusTimeline.latestOperation(rows.takeLast(1), true))
    }
}
