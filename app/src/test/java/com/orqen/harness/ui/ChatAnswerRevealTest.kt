package com.orqen.harness.ui

import org.junit.Assert.*
import org.junit.Test

class ChatAnswerRevealTest {
    @Test fun onlyNewlyAppendedAnswerIsEligibleEvenWithWorkReportAfterIt() {
        assertTrue(ChatAnswerReveal.shouldStart(
            listOf("user"), listOf("user", "answer", "work-report"), "answer", null, true,
        ))
        assertFalse(ChatAnswerReveal.shouldStart(
            listOf("user", "answer"), listOf("user", "answer", "work-report"), "answer", null, true,
        ))
    }

    @Test fun historyChatReplacementAndCommittedLiveAnswersDoNotReplay() {
        assertFalse(ChatAnswerReveal.shouldStart(null, listOf("user", "answer"), "answer", null, true))
        assertFalse(ChatAnswerReveal.shouldStart(emptyList(), listOf("user", "answer"), "answer", null, true))
        assertFalse(ChatAnswerReveal.shouldStart(listOf("old"), listOf("user", "answer"), "answer", null, true))
        assertFalse(ChatAnswerReveal.shouldStart(listOf("user"), listOf("user", "answer"), "answer", "answer", true))
        assertFalse(ChatAnswerReveal.shouldStart(listOf("user"), listOf("user", "answer"), "answer", null, false))
    }

    @Test fun firstLineIsImmediateAndRevealIsBounded() {
        assertEquals(1, ChatAnswerReveal.visibleLines(0L))
        assertEquals(2, ChatAnswerReveal.visibleLines(ChatAnswerReveal.STEP_MILLIS))
        assertEquals(Int.MAX_VALUE, ChatAnswerReveal.visibleLines(ChatAnswerReveal.MAX_MILLIS))
    }
}
