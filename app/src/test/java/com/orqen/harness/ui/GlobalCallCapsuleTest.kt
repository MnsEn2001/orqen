package com.orqen.harness.ui

import com.orqen.harness.R
import com.orqen.harness.voice.GLOBAL_CALL
import com.orqen.harness.voice.GLOBAL_TEXT
import com.orqen.harness.voice.VoiceCallView
import com.orqen.harness.voice.VoiceChatOwner
import com.orqen.harness.voice.VoicePhase
import org.junit.Assert.*
import org.junit.Test

class GlobalCallCapsuleTest {
    @Test fun onlyLiveGlobalVoiceSessionEnablesWorkspaceIndicators() {
        val call = VoiceCallView("call", GLOBAL_CALL, "Orqen", "Voice", 1L, VoicePhase.LISTENING)
        assertSame(call, call.globalCallOnly())
        assertNull(call.copy(owner = GLOBAL_TEXT).globalCallOnly())
        assertNull(call.copy(owner = VoiceChatOwner("project", "chat")).globalCallOnly())
        assertNull((null as VoiceCallView?).globalCallOnly())
        assertEquals(R.string.voice_listening, callStatusLabel(call))
        assertEquals(R.string.call_capsule_muted, callStatusLabel(call.copy(phase = VoicePhase.PAUSED, micMuted = true)))
        assertEquals(R.string.call_paused, callStatusLabel(call.copy(phase = VoicePhase.PAUSED)))
    }
    @Test fun dragClampsBothOverlayAxesAndHandlesInsetChanges() {
        assertEquals(.5f, callCapsulePosition(.25f, 25f, 100f), .001f)
        assertEquals(1f, callCapsulePosition(.25f, 200f, 100f), .001f)
        assertEquals(0f, callCapsulePosition(.25f, -200f, 100f), .001f)
        assertEquals(.25f, callCapsulePosition(.25f, 200f, 0f), .001f)
        assertEquals(.25f, callCapsulePosition(.25f, 200f, Float.NaN), .001f)
        assertEquals(.25f, callCapsulePosition(.25f, Float.POSITIVE_INFINITY, 100f), .001f)
        assertEquals(.5f, callCapsulePosition(.25f, 80f, 320f), .001f)
        assertEquals(1f, callCapsulePosition(.8f, 100f, 320f), .001f)
    }
}
