package com.orqen.harness.voice

import org.junit.Assert.*
import org.junit.Test

class GlobalCallFlowPolicyTest {
    @Test fun standbyAcceptsNamedWakeButIgnoresAmbientAndPrefixCollisions() {
        assertEquals(CallAddress("", true), standbyCallAddress("Orqen"))
        assertEquals(CallAddress("คุยต่อ", true), standbyCallAddress("ออลแคน คุยต่อ"))
        assertEquals(CallAddress("continue", true), standbyCallAddress("All Can, continue"))
        assertEquals(CallAddress("", true), standbyCallAddress("ออแคน"))
        assertNull(standbyCallAddress("คุยเรื่อง Orqen"))
        assertNull(standbyCallAddress("Orqenish"))
        assertNull(standbyCallAddress("all candidates are here"))
        assertNull(standbyCallAddress("ออแคนดี้"))
    }

    @Test fun wakeOnlyHasFiniteAttemptsAndDeadline() {
        val window = StandbyCallWindow()
        assertFalse(window.open(0))
        window.start(100)
        repeat(StandbyCallWindow.MAX_ATTEMPTS) { assertTrue(window.open(100 + it.toLong())) }
        assertFalse(window.open(135))
        window.start(200)
        assertTrue(window.open(200))
        assertFalse(window.open(200 + StandbyCallWindow.MAX_MILLIS))
        window.clear()
        assertFalse(window.open(350))
    }

    @Test fun globalSpeakerDoesNotInterruptItselfFromAmplitude() {
        assertFalse(allowAutomaticBargeIn(CallAudioOutput.SPEAKER))
        assertTrue(allowAutomaticBargeIn(CallAudioOutput.EARPIECE))
    }

    @Test fun longPlaybackRetainsFinalSentenceAndUsesPerChunkWatchdog() {
        val raw = "First explanation. ".repeat(160).trim() + " End of the response."
        assertEquals(raw, preparedCallText(raw, maxChars = 5_000))
        val chunks = callPlaybackChunks(raw, 800)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 800 })
        assertEquals(raw, chunks.joinToString(" "))
        assertTrue(chunks.last().endsWith("End of the response."))
        assertTrue(callChunkWatchdogMillis(800, .6f) > callChunkWatchdogMillis(800, 1.5f))
        assertTrue(callChunkWatchdogMillis(800, .6f) > 50_000L)
        val thaiNoSpaces = "ท".repeat(799) + "👍" + "ท".repeat(6)
        val thaiChunks = callPlaybackChunks(thaiNoSpaces, 800)
        assertEquals(thaiNoSpaces, thaiChunks.joinToString(""))
        assertFalse(thaiChunks.first().last().isHighSurrogate())
    }
}
