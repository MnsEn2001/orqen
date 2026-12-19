package com.orqen.harness.ui

import com.orqen.harness.model.ChatMessage
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class ChatVoiceDeliveryTest {
    @Test fun finalCanBeConsumedOnlyOnce() {
        val gate = VoiceCaptureGate()
        val ticket = gate.begin()
        assertTrue(gate.finish(ticket))
        assertFalse(gate.finish(ticket))
    }

    @Test fun ignoresLateResultsAfterCancelOrNewUtterance() {
        val gate = VoiceCaptureGate()
        val old = gate.begin()
        gate.cancel()
        val current = gate.begin()
        assertFalse(gate.finish(old))
        assertTrue(gate.finish(current))
    }

    @Test fun defaultsToDraftAndDoesNotSendWithoutWords() {
        assertEquals(VoiceComposerResult("แก้แผนที่", false), prepareVoiceComposerResult("  แก้แผนที่ ", "", false, false))
        assertNull(prepareVoiceComposerResult(" ", "", true, false))
        assertNull(prepareVoiceComposerResult("/", "", true, false))
        assertNull(prepareVoiceComposerResult("X".repeat(8001), "", true, false))
    }

    @Test fun autoSendDoesNotSilentlyDispatchExistingDraftOrPendingAttachments() {
        assertEquals(VoiceComposerResult("ทดสอบเกม", true), prepareVoiceComposerResult("ทดสอบเกม", "", true, false))
        assertEquals(VoiceComposerResult("ข้อความเดิม\nทดสอบเกม", false), prepareVoiceComposerResult("ทดสอบเกม", "ข้อความเดิม", true, false))
        assertEquals(VoiceComposerResult("ทดสอบเกม", false), prepareVoiceComposerResult("ทดสอบเกม", "", true, true))
    }

    @Test fun automaticSpeechBelongsToTheNewVoiceRequestAndOnlyReadsCompletedReplies() {
        val old = ChatMessage(id = "old", fromUser = false, text = "ตอบเก่า", completedAt = Instant.EPOCH)
        val watch = VoiceReplyWatch("ทดสอบเกม", setOf(old.id), "th-TH")
        val voice = ChatMessage(id = "voice", fromUser = true, text = "ทดสอบเกม")
        val progress = ChatMessage(id = "progress", fromUser = false, text = "กำลังทดสอบ")
        val complete = ChatMessage(fromUser = false, text = "ทดสอบเกมแล้ว", completedAt = Instant.EPOCH)
        assertNull(watch.reply(listOf(old, voice, progress)))
        assertEquals(complete, watch.reply(listOf(old, voice, progress, complete)))
        assertNull(watch.reply(listOf(old, voice, ChatMessage(fromUser = true, text = "งานใหม่"), complete)))
    }

    @Test fun spokenTextOmitsFencedCodeAndLinkDestinations() {
        val text = "# สรุป\nทดสอบ [คู่มือ](https://example.com/token) แล้ว\n```kotlin\nprintln(42)\n```\nเรียบร้อย"
        assertEquals("สรุป ทดสอบ คู่มือ แล้ว เรียบร้อย", voiceReplyPlainText(text))
    }
}
