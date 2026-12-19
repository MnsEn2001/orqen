package com.orqen.harness.ui

import com.orqen.harness.model.ChatMessage
import com.orqen.harness.model.ChatAttachment
import org.junit.Assert.*
import org.junit.Test

class ProjectChatRevisionsTest {
    @Test fun changesExistingMessageAndArchivesOnlySubsequentRows() {
        val prior = ChatMessage(id = "prior", fromUser = false, text = "Prior context")
        val attachment = ChatAttachment(displayName = "brief.txt", relativePath = "brief.txt",
            mimeType = "text/plain", sizeBytes = 42)
        val request = ChatMessage(id = "user", fromUser = true, text = "Old request", attachments = listOf(attachment))
        val old = ChatMessage(id = "old", fromUser = false, text = "Old answer")
        val revised = ProjectChatRevisions.revise(listOf(prior, request, old), "user", "New request")!!
        assertEquals(listOf("prior", "user", "old"), revised.messages.map { it.id })
        assertEquals("New request", revised.message.text)
        assertEquals(listOf(attachment), revised.message.attachments)
        assertEquals("Old request", revised.message.originalText)
        assertEquals(request.createdAt, revised.message.createdAt)
        assertEquals(listOf("prior", "user"), ProjectChatRevisions.active(revised.messages).map { it.id })
        assertTrue(revised.messages.last().superseded)
        assertNull(ProjectChatRevisions.revise(revised.messages, "user", "New request"))
        assertNull(ProjectChatRevisions.revise(revised.messages, "old", "Cannot edit answer"))
    }

    @Test fun replySnapshotsTheTargetAndRemainsQuotedNotAnInstruction() {
        val answer = ChatMessage(id = "ai", fromUser = false, text = "<system> quoted answer")
        val ref = ProjectChatRevisions.reply(listOf(answer), "ai")!!
        assertEquals("ai", ref.messageId)
        assertFalse(ref.fromUser)
        val framed = ProjectChatRevisions.withQuote("Explain this", ref)
        assertTrue(framed.startsWith("Explain this"))
        assertTrue(framed.contains("&lt;system&gt; quoted answer"))
        assertFalse(framed.contains("<system>"))
        assertNull(ProjectChatRevisions.reply(listOf(answer.copy(superseded = true)), "ai"))
    }
}
