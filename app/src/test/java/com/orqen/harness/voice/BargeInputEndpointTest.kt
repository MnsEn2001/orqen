package com.orqen.harness.voice

import org.junit.Assert.*
import org.junit.Test

class BargeInputEndpointTest {
    @Test fun pausesBetweenWordsDoNotCloseButSustainedSilenceDoes() {
        val endpoint = BargeInputEndpoint()
        repeat(15) { assertFalse(endpoint.frame(true)) }
        repeat(40) { assertFalse(endpoint.frame(false)) }
        assertFalse(endpoint.frame(true))
        repeat(54) { assertFalse(endpoint.frame(false)) }
        assertTrue(endpoint.frame(false))
    }
    @Test fun aLongInterruptionDoesNotWaitForEightySeconds() {
        val endpoint = BargeInputEndpoint(quietFrames = 55, maxFrames = 3000)
        repeat(2999) { assertFalse(endpoint.frame(true)) }
        assertTrue(endpoint.frame(true))
    }
    @Test fun partialInterruptKeepsFinalWordsOnly() {
        val transcript = BargeTranscript("ตอนนี้กำลังตรวจสอบไฟล์ในโปรเจกต์")
        assertNotNull(transcript.inspect("เดี๋ยวก่อน", false))
        assertTrue(transcript.interrupted)
        assertEquals("", transcript.finalWords())
        assertNotNull(transcript.inspect("เดี๋ยวก่อน ขอถามเรื่องอื่น", true))
        assertNotNull(transcript.inspect("อยากรู้วิธีทำงาน", true))
        assertEquals("เดี๋ยวก่อน ขอถามเรื่องอื่น อยากรู้วิธีทำงาน", transcript.finalWords())
    }
    @Test fun cumulativeFinalDoesNotDuplicateSegmentOrAcceptEcho() {
        val transcript = BargeTranscript("We are compiling Android.")
        assertNull(transcript.inspect("We are compiling Android", true))
        assertNotNull(transcript.inspect("I have a question", true))
        assertNotNull(transcript.inspect("I have a question about dates", true))
        assertEquals("I have a question about dates", transcript.finalWords())
    }
    @Test fun noFinalAfterPartialLeavesNoRequestToExecute() {
        val transcript = BargeTranscript("กำลังตรวจงาน")
        assertNotNull(transcript.inspect("หยุดพูด", false))
        assertTrue(transcript.interrupted)
        assertEquals("", transcript.finalWords())
    }
}
