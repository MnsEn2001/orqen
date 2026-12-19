package com.orqen.harness.voice

import android.media.AudioManager
import org.junit.Assert.*
import org.junit.Test

class VoiceAudioGuardTest {
    @Test fun idleAndRecognizerErrorsDoNotOpenAnotherRecognitionSession() {
        assertFalse(voiceListeningCanOpen(VoiceListeningBoundary.IDLE))
        assertFalse(voiceListeningCanOpen(VoiceListeningBoundary.ENGINE_ERROR))
        assertTrue(voiceListeningCanOpen(VoiceListeningBoundary.USER_TAP))
        assertTrue(voiceListeningCanOpen(VoiceListeningBoundary.REPLY_FINISHED))
        assertTrue(voiceListeningCanOpen(VoiceListeningBoundary.BARGE_IN))
    }

    @Test fun phoneAndExternalCommunicationModesPauseOrqenEvenWithPriorEarpieceRoute() {
        assertTrue(voiceAudioModePermitsCapture(AudioManager.MODE_NORMAL, false))
        assertFalse(voiceAudioModePermitsCapture(AudioManager.MODE_RINGTONE, true))
        assertFalse(voiceAudioModePermitsCapture(AudioManager.MODE_IN_CALL, true))
        assertFalse(voiceAudioModePermitsCapture(AudioManager.MODE_CALL_SCREENING, false))
        assertFalse(voiceAudioModePermitsCapture(AudioManager.MODE_IN_COMMUNICATION, false))
        assertTrue(voiceAudioModePermitsCapture(AudioManager.MODE_IN_COMMUNICATION, true))
        assertFalse(voiceAudioModePermitsCapture(-1, false))
    }
}
