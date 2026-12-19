package com.orqen.harness.model

import com.orqen.harness.data.TaskCheckpoint
import com.orqen.harness.voice.voiceManagedRouteIdentity
import org.junit.Assert.*
import org.junit.Test

class ProjectSelectionPrecedenceTest {
    private val engine = AgentKind.DEEPSEEK_HARNESS
    private val before = ProviderProfile(ProviderKind.DEEPSEEK, model = "old")
    private val after = ProviderProfile(ProviderKind.OPENCODE_GO, model = "new")
    private val task = TaskCheckpoint("task", "project", "chat", engine.name, "old", nativeSessionId = "old-session",
        originalPrompt = "task", startedAtMillis = 100, remainingSteps = listOf("finish"),
        managedRouteIdentity = voiceManagedRouteIdentity(before, engine),
        projectProviderRevision = ProjectProviderBinding.capture(before, engine).revision)

    @Test fun explicitSelectionAfterStartTakesPriorityButVoiceCannotChangeRecipients() {
        assertFalse(prefersLatestProjectSelection(task, 0, false))
        assertFalse(prefersLatestProjectSelection(task, 99, false))
        assertTrue(prefersLatestProjectSelection(task, 101, false))
        assertFalse(prefersLatestProjectSelection(task, 101, true))
    }

    @Test fun managedHandoffOnlyChangesDestinationAndClearsOldNativeSession() {
        val route = SavedTaskRoute(engine, after)
        assertFalse(route.matchesTaskDestination(task))
        val next = requireNotNull(route.repinnedManagedTask(task))
        assertTrue(route.matchesTaskDestination(next))
        assertEquals("task", next.taskId)
        assertEquals("project", next.projectId)
        assertEquals("chat", next.chatId)
        assertEquals(listOf("finish"), next.remainingSteps)
        assertNull(next.nativeSessionId)
        assertEquals("new", next.model)
        assertNull(route.repinnedManagedTask(task.copy(managedRouteIdentity = null)))
        assertNull(SavedTaskRoute(AgentKind.ANTIGRAVITY, antigravityProjectProfile("other")).repinnedManagedTask(task))
    }
}
