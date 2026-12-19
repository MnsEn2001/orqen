package com.orqen.harness.voice

import com.orqen.harness.runtime.PermissionMode
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class BoundProjectCallWorkflowTest {
    private val owner = VoiceChatOwner("project-one", "chat-one")
    private val projectScope = AssistantExecutionScope(AssistantScope.PROJECT_ASSISTANT, "call-1",
        owner, "pinned-profile", AssistantWorkspaceBinding(File("project-one").toPath(), "owned"))
    private val history = requireNotNull(AssistantCatalog.find("project_read_history"))
    private fun args(project: String = owner.projectId, chat: String = owner.chatId) =
        JSONObject().put("project_id", project).put("chat_id", chat).put("limit", "4")

    @Test fun exactOriginHistoryUsesExistingFullProjectGrant() {
        assertFalse(assistantToolNeedsApproval(VoiceAgentAccess.FULL, history, args(), false, projectScope))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.ASK, history, args(), false, projectScope))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.READ_ONLY, history, args(), false, projectScope))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, history, args(), false))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, history, args(), false,
            projectScope.copy(scope = AssistantScope.GLOBAL_ASSISTANT)))
    }

    @Test fun changedMissingOrForgedChatNeverInheritsGrant() {
        for (other in listOf(args(chat = "chat-two"), args(project = "project-two"), args(chat = GLOBAL_CALL.chatId),
            JSONObject().put("project_id", owner.projectId), args().put("send_full_history", "true"))) {
            assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, history, other, false, projectScope))
        }
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, history, args(), false, projectScope.copy(workspace = null)))
        assertFalse(projectScope.authorizes(history.name, args(chat = "chat-two")))
    }

    @Test fun historyExceptionDoesNotRemoveOtherReviewsOrGrantFollowupWrites() {
        val source = requireNotNull(AssistantCatalog.find("project_read_source"))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, source,
            JSONObject().put("project_id", owner.projectId).put("path", "src/main.kt"), false, projectScope))
        val task = requireNotNull(AssistantCatalog.find("project_start_task"))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, task,
            args().apply { remove("limit"); put("instruction", "Routine edit") }, true, projectScope))
        val stop = requireNotNull(AssistantCatalog.find("project_request_stop"))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, stop,
            args().apply { remove("limit"); put("run_id", "run-1") }, false, projectScope))
    }

    @Test fun explicitWorkUsesCurrentUtteranceAndProjectPermission() {
        val thai = "ช่วยแก้ชื่อหัวข้อในหน้า Settings ให้หน่อย"
        val english = "Fix the save button in settings"
        assertEquals(thai, boundSpokenWorkText(thai, projectCallAccess(PermissionMode.FULL_ACCESS)))
        assertEquals(english, boundSpokenWorkText("  $english  ", projectCallAccess(PermissionMode.FULL_AUTO)))
        assertEquals(english, boundSpokenWorkText(english, projectCallAccess(PermissionMode.CONFIRM_RISKY)))
        assertEquals(english, boundSpokenWorkText(english, projectCallAccess(PermissionMode.CONFIRM_ALL)))
        assertNull(boundSpokenWorkText(thai, projectCallAccess(null)))
    }

    @Test fun conversationPlansAttachmentsAndCredentialsAreNotCopiedIntoComposer() {
        val privateSpeech = listOf("hello", "ปุ่มนี้ทำงานยังไง", "ทำตามนี้เลย",
            "แก้ตามที่เราคุยกันเมื่อกี้", "Fix what we discussed in this call",
            "ช่วยแก้จากภาพที่แนบ", "ช่วยส่งสรุปลงแชทหลัก", "/delete all", "fix sk-abcdefghijklmnopqrst")
        privateSpeech.forEach { assertNull(it, boundSpokenWorkText(it, VoiceAgentAccess.FULL)) }
    }

    @Test fun directBrowserWorkRequiresActualChatBrowserIntentAndExplicitUserWords() {
        val words = "ช่วยดูหน้าเว็บที่เปิด"
        assertEquals(words, boundSpokenWorkText(words, VoiceAgentAccess.ASK, explicitBrowserRequest = true))
        assertNull(boundSpokenWorkText(words, VoiceAgentAccess.ASK))
        assertNull(boundSpokenWorkText("อย่าทดสอบปุ่มในหน้าเว็บ", VoiceAgentAccess.FULL, explicitBrowserRequest = true))
        assertNull(boundSpokenWorkText("ดูหน้าเว็บที่เปิดได้ไหม?", VoiceAgentAccess.FULL, explicitBrowserRequest = true))
        assertNull(boundSpokenWorkText(words, VoiceAgentAccess.READ_ONLY, explicitBrowserRequest = true))
    }

    @Test fun publishedAttachmentCanGoThroughTheTypedWorkRouteButPrivateSpeechCannot() {
        val words = "แก้ปุ่มตามภาพที่แนบ"
        assertEquals(words, boundSpokenWorkText(words, VoiceAgentAccess.ASK, hasPublishedAttachment = true))
        assertNull(boundSpokenWorkText(words, VoiceAgentAccess.FULL))
        assertNull(boundSpokenWorkText("แก้ตามที่คุยกันเมื่อกี้จากภาพที่แนบ",
            VoiceAgentAccess.FULL, hasPublishedAttachment = true))
    }

    @Test fun confirmingModesCanRequestCheckpointContinuationWithoutTreatingItAsFreshWork() {
        val words = "ช่วยทำงานต่อจากที่ค้างไว้"
        assertEquals(words, spokenContinuationText(words, VoiceAgentAccess.ASK))
        assertNull(boundSpokenWorkText(words, VoiceAgentAccess.ASK))
        assertNull(spokenContinuationText(words, VoiceAgentAccess.READ_ONLY))
    }
}
