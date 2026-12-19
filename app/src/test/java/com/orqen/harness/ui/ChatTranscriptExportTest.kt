package com.orqen.harness.ui

import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.ChatMessage
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class ChatTranscriptExportTest {
    @Test fun exportIsChronologicalLocalizedAndKeepsVisibleContentWithoutSecrets() {
        val labels = ChatTranscriptExport.Labels("คุณ", "AI", "สวัสดี", "ว่าง", "กิจกรรม", "เสร็จแล้ว")
        val welcome = ChatMessage(fromUser = false, text = ChatTranscriptExport.LEGACY_WELCOME, createdAt = Instant.ofEpochSecond(1))
        val user = ChatMessage(fromUser = true, text = "Check :app:assembleDebug", createdAt = Instant.ofEpochSecond(2))
        val result = ChatMessage(fromUser = false, text = "HTTP 404\nAuthorization: Bearer testing-credential", createdAt = Instant.ofEpochSecond(3),
            completedAt = Instant.ofEpochSecond(4), originalText = "PRIVATE_EDIT_HISTORY",
            workItems = listOf(ActivityItem("Read", "settings.gradle"), ActivityItem("Think", "PRIVATE_REASONING")))
        val export = ChatTranscriptExport.format(listOf(result, user, welcome), labels)
        assertTrue(export.startsWith("AI (1970-01-01T00:00:01Z):\nสวัสดี"))
        assertTrue(export.indexOf("คุณ (") < export.indexOf("HTTP 404"))
        assertTrue(export.contains("Check :app:assembleDebug"))
        assertTrue(export.contains("Read: settings.gradle"))
        assertTrue(export.contains("เสร็จแล้ว: 1970-01-01T00:00:04Z"))
        assertFalse(export.contains("testing-credential"))
        assertFalse(export.contains("PRIVATE_"))
    }

    @Test fun observedShortNarrationIsProgressButStructuredAnswersRemainIntact() {
        assertEquals("I will inspect the project.", ToolProgressText.fromPreToolNarration("I will inspect the project."))
        assertNull(ToolProgressText.fromPreToolNarration("## Results\nHere is your report"))
        assertNull(ToolProgressText.fromPreToolNarration("Output ".repeat(200)))
    }
}
