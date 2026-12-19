package com.orqen.harness.ui

import com.orqen.harness.model.ChatMessage
import com.orqen.harness.model.Project
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.runtime.ParallelProjectSnapshot
import com.orqen.harness.runtime.PermissionMode
import com.orqen.harness.voice.GlobalQueuePhase
import com.orqen.harness.voice.VoiceAgentAccess
import com.orqen.harness.voice.projectCallAccess
import org.junit.Assert.*
import org.junit.Test

class VoiceWorkspaceChatTest {
    private val project = Project(id = "p", name = "Project", description = "", language = "")
    private val prior = ChatMessage(id = "prior", fromUser = true, text = "Existing chat")
    private val request = ChatMessage(id = "assistant-task:r", fromUser = true, text = "Make the requested edit")
    private val base = AppUiState(activeProject = project, activeChatId = "c", messages = listOf(prior))
    private val run = ParallelProjectSnapshot("r", "p", "c", "Project", ProviderKind.CUSTOM, "model",
        fileOnly = true, messages = listOf(prior, request), userMessageId = request.id)

    @Test fun projectCallUsesSelectedWorkPolicyButNoScopeCannotGrantWrite() {
        assertEquals(VoiceAgentAccess.FULL, projectCallAccess(PermissionMode.FULL_ACCESS))
        assertEquals(VoiceAgentAccess.FULL, projectCallAccess(PermissionMode.FULL_AUTO))
        assertEquals(VoiceAgentAccess.ASK, projectCallAccess(PermissionMode.CONFIRM_RISKY))
        assertEquals(VoiceAgentAccess.ASK, projectCallAccess(PermissionMode.CONFIRM_ALL))
        assertEquals(VoiceAgentAccess.CONVERSATION, projectCallAccess(null))
    }

    @Test fun boundOrdinaryChatShowsRealScopedRunAndNeverOtherChats() {
        val active = workspaceVoiceChatState(base, run.copy(liveAnswer = "Working"), emptyList(), "Queued")
        assertEquals(listOf(prior, request), active.messages)
        assertEquals("Working", active.liveAnswer)
        assertEquals("r", active.activeSessionId)
        assertTrue(active.isRunning)
        val other = workspaceVoiceChatState(base.copy(activeChatId = "elsewhere"), run, emptyList(), "Queued")
        assertEquals(listOf(prior), other.messages)
        assertFalse(other.isRunning)
        assertFalse(workspaceVoiceChatState(base, run.copy(projectId = "other"), emptyList(), "Queued").isRunning)
    }

    @Test fun observedRowsDoNotDuplicateOrRestoreOldHistory() {
        val finished = run.copy(running = false, messages = listOf(prior, request,
            ChatMessage(id = "assistant-result:r", fromUser = false, text = "Result")))
        val first = mergeScopedVoiceMessages(listOf(request), finished.scopedRows())
        val again = mergeScopedVoiceMessages(first, finished.scopedRows())
        assertEquals(listOf("assistant-task:r", "assistant-result:r"), again.map { it.id })
    }

    @Test fun queuedIsNeverCompleteAndReviewStopsObservationWithAnHonestResult() {
        assertTrue(scopedQueueWatch(GlobalQueuePhase.QUEUED, "queue", "review", "ended", "failed").busy)
        assertTrue(scopedQueueWatch(GlobalQueuePhase.ADMITTED, "queue", "review", "ended", "failed").busy)
        val review = scopedQueueWatch(GlobalQueuePhase.RECOVERY_REVIEW, "queue", "review", "ended", "failed")
        assertFalse(review.busy)
        assertTrue(review.failed)
        assertEquals("review", review.answer)
    }
}
