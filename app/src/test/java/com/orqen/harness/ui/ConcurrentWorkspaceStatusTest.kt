package com.orqen.harness.ui

import com.orqen.harness.data.TaskCheckpoint
import com.orqen.harness.data.TaskPhase
import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.Project
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.runtime.ParallelProjectSnapshot
import com.orqen.harness.runtime.PermissionMode
import org.junit.Assert.*
import org.junit.Test

class ConcurrentWorkspaceStatusTest {
    @Test fun activityAndHandoffAlwaysUseTheExactProjectAndChat() {
        val project = Project(id = "b", name = "B", description = "", language = "")
        val plan = ActivityItem("Plan", "Pending verification", isWorkPlan = true)
        val row = ParallelProjectSnapshot("run-b", "b", "chat-b", "B", ProviderKind.DEEPSEEK, "model", plan = plan)
        fun status(chat: String, candidate: ParallelProjectSnapshot?) =
            concurrentWorkspaceStatus(project, chat, emptyList(), candidate, PermissionMode.FULL_AUTO, "Working", "Approval")
        assertEquals(listOf(plan), status("chat-b", row).liveProcess)
        assertEquals("run-b", status("chat-b", row).activeSessionId)
        assertFalse(status("chat-other", row).isRunning)
        assertTrue(status("chat-b", row.copy(projectId = "a")).liveProcess.isEmpty())
        val tool = WorkspaceToolHandoff("b", "chat-b", WorkspaceEntryTool.TERMINAL)
        assertTrue(tool.matches("b", "chat-b"))
        assertFalse(tool.matches("a", "chat-b"))
        assertFalse(tool.matches("b", "chat-other"))
    }

    @Test fun oldFailuresAndCompletedOrCancelledPlansDoNotBecomeWorkBadges() {
        val old = TaskCheckpoint(taskId = "old", projectId = "b", chatId = "chat-b",
            providerId = "api", model = "model", originalPrompt = "Make a change",
            phase = TaskPhase.FAILED, remainingSteps = listOf("Verify"), startedAtMillis = 1L)
        val done = old.copy(taskId = "new", phase = TaskPhase.DONE, startedAtMillis = 2L)
        assertEquals(listOf(done), newestCheckpointsByChat(listOf(old, done)))
        assertFalse(hasUnfinishedPlan(done, true))
        assertFalse(hasUnfinishedPlan(old.copy(phase = TaskPhase.CANCELLED), true))
        assertTrue(hasUnfinishedPlan(old, true))
        assertFalse(hasUnfinishedPlan(old, false))
        assertFalse(hasUnfinishedPlan(old.copy(remainingSteps = emptyList()), null))
    }
}
