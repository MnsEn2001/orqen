package com.orqen.harness.voice

import com.orqen.harness.model.ChatAttachment
import com.orqen.harness.model.ChatMessage
import org.junit.Assert.*
import org.junit.Test

class VoiceProjectRouteTest {
    @Test fun normalThaiConversationNeverBecomesAWorkTurn() {
        listOf("สวัสดีครับ", "ช่วยอธิบายวิธีแก้โค้ดนี้หน่อย", "แก้สีแบบนี้ดีไหม",
            "เอาตามนั้นเลย", "ไม่ต้องแก้โค้ด", "อย่าแก้โค้ด", "ช่วยดูรูปที่ผมส่งให้หน่อย",
            "ถ้าเปลี่ยนสีมันจะดีกว่าไหม", "How can I fix the code?").forEach {
            assertEquals(it, VoiceIntent.CONVERSATION, voiceIntent(it))
        }
    }
    @Test fun directAssignmentsAndExplicitPostingAreSeparate() {
        listOf("ช่วยแก้ปุ่มส่งในโปรเจกต์", "ปรับหน้าเว็บให้ปุ่มชิดซ้าย", "ช่วยแก้รูปนี้ให้เป็นสีเขียว",
            "ตรวจไฟล์นี้ในโปรเจกต์", "Please fix the project layout").forEach {
            assertEquals(it, VoiceIntent.PROJECT_WORK, voiceIntent(it))
        }
        assertEquals(VoiceIntent.POST_SUMMARY, voiceIntent("ช่วยส่งสรุปลงแชทหลัก"))
        assertEquals(VoiceIntent.POST_SUMMARY, voiceIntent("สรุปที่เราคุยกันลงแชทหลัก"))
    }
    @Test fun attachmentsAreOnlyFromPublishedActiveUserMessagesAndMatchRequestedKind() {
        fun attachment(id: String, mime: String) = ChatAttachment(id, id, "attachments/chat/$id", mime, 50)
        val photo = attachment("p.jpg", "image/jpeg")
        val code = attachment("source.txt", "text/plain")
        val ignored = attachment("secret.jpg", "image/jpeg")
        val messages = listOf(
            ChatMessage(fromUser = true, text = "", attachments = listOf(photo)),
            ChatMessage(fromUser = true, text = "", attachments = listOf(code)),
            ChatMessage(fromUser = false, text = "ignored", attachments = listOf(ignored)),
            ChatMessage(fromUser = true, text = "", attachments = listOf(ignored), superseded = true))
        assertEquals(photo, lastSpokenAttachment(messages, spokenAttachment("ช่วยดูรูปที่ผมส่ง")))
        assertEquals(code, lastSpokenAttachment(messages, spokenAttachment("ช่วยตรวจไฟล์นี้")))
        assertNull(lastSpokenAttachment(messages, spokenAttachment("ช่วยอธิบายสีเขียว")))
    }
    @Test fun neverSpeaksAnotherTurnsResultEvenWhenRequestsLookIdentical() {
        val a = ChatMessage(id = "a", fromUser = true, text = "Voice assignment")
        val b = a.copy(id = "b")
        val answer = ChatMessage(id = "answer", fromUser = false, text = "Verified outcome")
        assertEquals(listOf(answer), voiceBoundReplies(listOf(a, answer), a.id))
        assertNull(voiceBoundReplies(listOf(a, answer, b, answer.copy(id = "answer2")), a.id))
        assertNull(voiceBoundReplies(listOf(a.copy(superseded = true), answer), a.id))
    }
    @Test fun spokenGistOmitsFencedCodeAndIsShort() {
        assertEquals("เสร็จแล้ว พร้อมทดสอบค่ะ", conciseCallAnswer("เสร็จแล้ว 🚀\n~~~\ncode()\n~~~\nพร้อมทดสอบค่ะ"))
        assertEquals("One. Two.", conciseCallAnswer("One. Two. Three. Four."))
        assertTrue(conciseCallAnswer("ข้อความ ".repeat(80)).length <= 301)
    }
}
