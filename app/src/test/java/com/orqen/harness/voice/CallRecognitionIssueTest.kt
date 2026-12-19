package com.orqen.harness.voice

import android.speech.SpeechRecognizer
import org.junit.Assert.*
import org.junit.Test

class CallRecognitionIssueTest {
    @Test fun deviceErrorsAreNotMisreportedAsMissingLanguage() {
        for (code in listOf(SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED)) {
            assertEquals(CallRecognitionIssue.RECOVERABLE, callRecognitionIssue(code, false))
        }
        assertEquals(CallRecognitionIssue.UNAVAILABLE,
            callRecognitionIssue(SpeechRecognizer.ERROR_TOO_MANY_REQUESTS, true))
        assertEquals(CallRecognitionIssue.PERMISSION,
            callRecognitionIssue(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, true))
    }

    @Test fun aTransientLanguageAvailabilityErrorCanRecoverOnlyIfLocaleWorked() {
        assertEquals(CallRecognitionIssue.LANGUAGE,
            callRecognitionIssue(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, false))
        assertEquals(CallRecognitionIssue.RECOVERABLE,
            callRecognitionIssue(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, true))
        assertEquals(CallRecognitionIssue.LANGUAGE,
            callRecognitionIssue(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, true))
    }

    @Test fun standbyRecoveryDoesNotRenewTheDeadlineOrAttempts() {
        val w = StandbyCallWindow()
        w.start(1000)
        repeat(StandbyCallWindow.MAX_ATTEMPTS - 1) { assertTrue(w.open(1000L + it)) }
        assertTrue(w.tryRecoverEngine(1200))
        assertFalse(w.tryRecoverEngine(1500))
        assertTrue(w.open(1700))
        assertFalse(w.open(1800))
        w.start(2000)
        assertFalse(w.tryRecoverEngine(2000L + StandbyCallWindow.MAX_MILLIS))
        w.clear()
        assertFalse(w.canRetry(2010))
    }

    @Test fun foregroundSuspensionKeepsOnlyTheRemainingWakeWindowAndInvalidatesCallbacks() {
        val window = StandbyCallWindow()
        val gate = VoiceTurnGate()
        window.start(100)
        assertTrue(window.open(100))
        val oldRecognizer = gate.advance()
        // Suspending invalidates the old turn without clearing or restarting its window.
        gate.advance()
        assertFalse(gate.accepts(oldRecognizer))
        assertEquals(1000L, window.remaining(89_100))
        assertTrue(window.open(89_100))
        assertFalse(window.open(90_100))
    }

    @Test fun followUpAndRecoveryUseOrdinaryFinalResultsInsteadOfSegmentedSessions() {
        assertTrue(CallRecognitionTiming.segmented(33, initial = true, recovering = false))
        assertFalse(CallRecognitionTiming.segmented(35, initial = false, recovering = false))
        assertFalse(CallRecognitionTiming.segmented(35, initial = true, recovering = true))
        assertFalse(CallRecognitionTiming.segmented(31, initial = true, recovering = false))
        assertEquals(5_000L, CallRecognitionTiming.FINAL_MILLIS)
    }

    @Test fun speechLostOrMicBusyRecoversOnceButIdleSilenceDoesNotReopenTheMic() {
        fun permit(issue: CallRecognitionIssue, began: Boolean = false, retried: Boolean = false,
                   foreground: Boolean = true, wake: Boolean = false) =
            recoverActiveRecognition(wake, retried, foreground, issue, began)
        assertTrue(permit(CallRecognitionIssue.RECOVERABLE))
        assertTrue(permit(CallRecognitionIssue.BUSY))
        assertTrue(permit(CallRecognitionIssue.SILENCE, began = true))
        assertFalse(permit(CallRecognitionIssue.SILENCE))
        assertFalse(permit(CallRecognitionIssue.PERMISSION, began = true))
        assertFalse(permit(CallRecognitionIssue.LANGUAGE, began = true))
        assertFalse(permit(CallRecognitionIssue.BUSY, retried = true))
        assertFalse(permit(CallRecognitionIssue.BUSY, foreground = false))
        assertFalse(permit(CallRecognitionIssue.BUSY, wake = true))
    }
}
