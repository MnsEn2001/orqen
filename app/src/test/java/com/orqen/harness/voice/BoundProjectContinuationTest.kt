package com.orqen.harness.voice

import com.orqen.harness.data.TaskCheckpoint
import com.orqen.harness.data.TaskPhase
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class BoundProjectContinuationTest {
    private val owner = VoiceChatOwner("workspace", "chat-one")
    private val workspace = AssistantWorkspaceBinding(File("workspace").toPath(), "bound")
    private val scope = AssistantExecutionScope(AssistantScope.PROJECT_ASSISTANT, "call", owner, "provider", workspace)
    private fun args(chat: String = owner.chatId) =
        JSONObject().put("project_id", owner.projectId).put("chat_id", chat).put("limit", "8")
    private val diagnostics = requireNotNull(AssistantCatalog.find("project_tool_diagnostics"))

    @Test fun diagnosticsUsesOnlyExactFullProjectConsent() {
        assertFalse(assistantToolNeedsApproval(VoiceAgentAccess.FULL, diagnostics, args(), false, scope))
        assertFalse(assistantToolNeedsApproval(VoiceAgentAccess.FULL, diagnostics, args(), true, scope))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, diagnostics, args("chat-two"), false, scope))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, diagnostics, args(), false, scope.copy(workspace = null)))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, diagnostics, args(), false, scope.copy(scope = AssistantScope.GLOBAL_ASSISTANT)))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.ASK, diagnostics, args(), false, scope))
    }

    @Test fun diagnosticResultsAreNotAuthorizationForModelWrites() {
        val start = requireNotNull(AssistantCatalog.find("project_start_task"))
        val requested = args().apply { remove("limit"); put("instruction", "Change a file") }
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, start, requested, true, scope))
    }

    @Test fun recognizesExplicitContinuationWithAndWithoutDetails() {
        for (phrase in listOf("ช่วยทำต่อจากที่ค้างไว้ครับ", "ทำงานต่อจากที่ค้างไว้เรื่องแถบนำทางของเว็บ แล้วรัน lint",
            "งั้น ช่วยแก้ต่อเรื่องแท็บ “รายงาน” แล้วทดสอบ", "Please resume the previous task",
            "Continue from where we left off; run the existing build")) {
            assertEquals(phrase, phrase, spokenContinuationText(phrase, VoiceAgentAccess.FULL))
            assertEquals(phrase, phrase, spokenContinuationText(phrase, VoiceAgentAccess.ASK))
        }
    }

    @Test fun doesNotTreatConversationOrOtherProjectsAsResume() {
        for (phrase in listOf("ทำต่อยังไง", "ถ้าเราทำงานต่อจากที่ค้างไว้", "ไม่ต้องทำงานต่อ",
            "ช่วยทำงานต่อในโปรเจกต์อื่น", "Continue the task in another chat",
            "ทำงานต่อจากภาพที่แนบ", "ช่วยทำงานต่อและส่งประวัติสาย", "ช่วย ‘ทำต่อ’")) {
            assertNull(phrase, spokenContinuationText(phrase, VoiceAgentAccess.FULL))
        }
    }

    @Test fun checkpointsCannotSwitchChatPhaseProviderOrModel() {
        val task = TaskCheckpoint("task-1", owner.projectId, owner.chatId, "managed", "model",
            originalPrompt = "Verify saved edits", phase = TaskPhase.FAILED, resumeOnRequest = true,
            managedRouteIdentity = "endpoint", projectProviderRevision = "rev")
        fun admitted(t: TaskCheckpoint, route: String? = "endpoint", revision: String = "rev") =
            canResumeBoundVoiceCheckpoint(t, owner, route, revision, "managed", "model")
        assertTrue(admitted(task))
        assertFalse(admitted(task, null))
        assertFalse(admitted(task, "other"))
        assertFalse(admitted(task, revision = "rev-new"))
        assertFalse(admitted(task.copy(chatId = "chat-two")))
        assertFalse(admitted(task.copy(projectId = "other")))
        assertFalse(admitted(task.copy(model = "other")))
        assertFalse(admitted(task.copy(providerId = "other")))
        assertFalse(admitted(task.copy(phase = TaskPhase.DONE)))
        assertFalse(admitted(task.copy(phase = TaskPhase.CANCELLED)))
    }
}
