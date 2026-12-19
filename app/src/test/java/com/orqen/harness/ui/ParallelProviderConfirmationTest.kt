package com.orqen.harness.ui

import org.junit.Assert.*
import org.junit.Test

class ParallelProviderConfirmationTest {
    @Test fun consentIsForExactDestinationAndDoesNotCoverNewRuns() {
        val confirmed = MainViewModel.ParallelConflict("API", setOf("first", "second"), "project/chat/model", "profile")
        assertTrue(confirmed.covers(confirmed.copy(tokens = setOf("second"))))
        assertFalse(confirmed.covers(confirmed.copy(tokens = setOf("new"))))
        assertFalse(confirmed.covers(confirmed.copy(tokens = setOf("second", "new"))))
        assertFalse(confirmed.covers(confirmed.copy(destination = "other/chat/model")))
        assertFalse(confirmed.covers(confirmed.copy(destination = "project/chat/other-model")))
    }
}
