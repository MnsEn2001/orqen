package com.orqen.harness.voice

import android.app.Application
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [34])
class VoiceCallHistoryTest {
    @Test fun retainsTextAfterTheCallAndSeparatesProjectChats() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val call = VoiceCallStart(UUID.randomUUID().toString(), VoiceChatOwner("project", "chat"), "th-TH")
        val revision = VoiceCallHistory.revision.value
        VoiceCallHistory.record(context, call, true, "ข้อความในสาย")
        VoiceCallHistory.record(context, call, false, "คำตอบในสาย")
        withTimeout(4000) { VoiceCallHistory.revision.first { it >= revision + 2 } }
        val saved = VoiceCallHistory.read(context, call.owner).single()
        assertEquals(call.id, saved.id)
        assertEquals(listOf(VoiceLine(true, "ข้อความในสาย"), VoiceLine(false, "คำตอบในสาย")),
            saved.lines.map { it.copy(at = null) })
        assertTrue(saved.lines.all { (it.at ?: 0L) > 0L })
        assertTrue(VoiceCallHistory.read(context, VoiceChatOwner("project", "different-chat")).isEmpty())
        assertTrue(VoiceCallHistory.read(context, VoiceChatOwner("different-project", "chat")).isEmpty())
        assertTrue(context.noBackupFilesDir.resolve("voice-calls").isDirectory)
        VoiceCallHistory.delete(context, call.owner)
        withTimeout(4000) { VoiceCallHistory.revision.first { it >= revision + 3 } }
        assertTrue(VoiceCallHistory.read(context, call.owner).isEmpty())
    }

    @Test fun activityUpdatesOneReceiptAndStaysWithItsCall() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val owner = VoiceChatOwner("audit", UUID.randomUUID().toString())
        val call = VoiceCallStart(UUID.randomUUID().toString(), owner, "th-TH")
        val before = VoiceCallHistory.revision.value
        VoiceCallHistory.recordActivity(context, call, "operation-1", "project_list", "running", "turn-1")
        VoiceCallHistory.recordActivity(context, call, "operation-1", "project_list", "succeeded", "turn-1")
        withTimeout(4000) { VoiceCallHistory.revision.first { it >= before + 2 } }
        val item = VoiceCallHistory.read(context, owner).single().activity.single()
        assertEquals("succeeded", item.status)
        assertEquals("turn-1", item.turnId)
        assertTrue(VoiceCallHistory.read(context, VoiceChatOwner("other", owner.chatId)).isEmpty())
    }

    @Test fun deletesSelectedCompletedCallsWithoutTouchingSiblingOrTypedChat() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val owner = VoiceChatOwner("project-fixture", UUID.randomUUID().toString())
        val a = VoiceCallStart(UUID.randomUUID().toString(), owner, "th-TH")
        val b = VoiceCallStart(UUID.randomUUID().toString(), owner, "th-TH")
        val typed = VoiceCallStart("typed", GLOBAL_TEXT, "th-TH")
        val revision = VoiceCallHistory.revision.value
        VoiceCallHistory.record(context, a, true, "first call")
        VoiceCallHistory.record(context, b, false, "second call")
        VoiceCallHistory.record(context, typed, true, "assistant text")
        withTimeout(4000) { VoiceCallHistory.revision.first { it >= revision + 3 } }
        VoiceCallHistory.deleteSaved(context, owner, setOf(a.id, "../wrong"))
        VoiceCallHistory.deleteSaved(context, GLOBAL_TEXT, setOf("typed"))
        withTimeout(4000) { VoiceCallHistory.revision.first { it >= revision + 4 } }
        assertEquals(listOf(b.id), VoiceCallHistory.read(context, owner).map { it.id })
        assertTrue(VoiceCallHistory.read(context, GLOBAL_TEXT).any { it.id == "typed" })
    }
}
