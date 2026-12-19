package com.orqen.harness.voice

import org.junit.Assert.*
import org.junit.Test

class SpeakerBargeEvidenceTest {
    @Test fun playedThaiAndEnglishNeverStopTheReply() {
        val gate = SpeakerBargeEvidence("ผมกำลังตรวจสอบไฟล์ในโปรเจกต์ให้ครับ. I'll check the build next.")
        assertNull(gate.inspect("กำลังตรวจสอบไฟล์", final = false))
        assertNull(gate.inspect("กำลังตรวจสอบไฟล์ในโปรเจกต์ให้ครับ", final = true))
        assertNull(gate.inspect("I'll check the build next", final = true))
        assertEquals("", gate.confirmed)
    }

    @Test fun approximateSpeakerEchoDoesNotBecomeAnInterruption() {
        val gate = SpeakerBargeEvidence("The project compiled successfully and the verification passed.")
        assertNull(gate.inspect("the project compiled succesfully and the verification passed", final = true))
    }

    @Test fun stableGrowingThaiPartialStopsAiBeforeEndOfUserSpeech() {
        val gate = SpeakerBargeEvidence("ตอนนี้กำลังรันเทสต์ APK")
        assertEquals("เดี๋ยวก่อน", gate.inspect("เดี๋ยวก่อน", final = false))
        assertEquals("", gate.confirmed)
        assertEquals("เดี๋ยวก่อน ขอถามเรื่องอื่น", gate.inspect("เดี๋ยวก่อน ขอถามเรื่องอื่น", final = false))
        assertEquals("เดี๋ยวก่อน ขอถามเรื่องอื่นก่อนนะ", gate.inspect("เดี๋ยวก่อน ขอถามเรื่องอื่นก่อนนะ", final = true))
    }

    @Test fun novelFinalAndNaturalStopNeedNoNameOrButton() {
        val gate = SpeakerBargeEvidence("The verification passed")
        assertEquals("หยุดพูด", gate.inspect("หยุดพูด", final = false))
        assertEquals("ขอเปลี่ยนหัวข้อก่อนนะ", SpeakerBargeEvidence("กำลังค้นหาไฟล์").inspect("ขอเปลี่ยนหัวข้อก่อนนะ", final = true))
    }

    @Test fun noiseAndOneUnstablePartialNeverInterrupt() {
        val gate = SpeakerBargeEvidence("กำลังบิลด์")
        assertNull(gate.inspect("…", final = true))
        assertNull(gate.inspect("คำขอลองใหม่", final = false))
        assertNull(gate.inspect("อัปเดตเมื่อวาน", final = false))
        assertNull(gate.inspect("", final = true))
        assertEquals("", gate.confirmed)
    }

    @Test fun quietOrTransientDoesNotOpenRecognition() {
        val window = SpeakerSpeechWindow()
        repeat(9) { assertFalse(window.sample(ShortArray(320) { 100 })) }
        assertFalse(window.sample(ShortArray(320) { 1500 }))
        assertFalse(window.sample(ShortArray(320) { 90 }))
        repeat(6) { assertFalse(window.sample(ShortArray(320) { 95 })) }
        assertFalse(window.sample(ShortArray(320) { 260 }))
        assertFalse(window.sample(ShortArray(320) { 95 }))
        assertFalse(window.sample(ShortArray(320) { 260 }))
        assertFalse(window.sample(ShortArray(320) { 95 }))
        assertTrue(window.sample(ShortArray(320) { 260 }))
    }

    @Test fun clearlyNovelPartialStopsPlaybackButCannotBecomeARequest() {
        val gate = SpeakerBargeEvidence("The project compiled successfully")
        val partial = "I have a different question"
        assertEquals(partial, gate.inspect(partial, final = false))
        assertEquals("", gate.confirmed)
        assertEquals(partial, gate.inspect(partial, final = true))
        assertEquals(partial, gate.confirmed)
    }

    @Test fun playbackReferenceRejectsNewlySpokenEcho() {
        val gate = SpeakerBargeEvidence("Earlier unrelated paragraph")
        gate.updatePlayback("เดี๋ยวก่อน ลองเปิดโปรเจกต์เดิม")
        assertNull(gate.inspect("เดี๋ยวก่อน", final = false))
        assertNull(gate.inspect("ลองเปิดโปรเจกต์เดิม", final = true))
    }

    @Test fun retryCooldownDoesNotRequireFiveSecondsAndBudgetRecovers() {
        val budget = SpeakerBargeAttemptBudget()
        repeat(8) { step ->
            val start = step * 900L
            assertTrue(budget.available(start))
            budget.started(start)
            budget.finished(start)
            assertFalse(budget.available(start + 649))
        }
        assertFalse(budget.available(8_000))
        assertTrue(budget.available(30_000))
    }
}
