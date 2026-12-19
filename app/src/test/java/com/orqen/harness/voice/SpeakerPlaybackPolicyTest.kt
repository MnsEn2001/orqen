package com.orqen.harness.voice

import org.junit.Assert.*
import org.junit.Test

class SpeakerPlaybackPolicyTest {
    @Test fun speakerDoesNotUseEarpieceRouteOrWaitForACommunicationTrack() {
        assertFalse(CallAudioOutput.SPEAKER.usesCommunicationRoute())
        assertTrue(CallAudioOutput.EARPIECE.usesCommunicationRoute())
    }
}
