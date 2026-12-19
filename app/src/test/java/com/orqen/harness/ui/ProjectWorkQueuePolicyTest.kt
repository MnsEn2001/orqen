package com.orqen.harness.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectWorkQueuePolicyTest {
    private data class Item(val scope: ProjectTurnScope, val label: String)
    private val chat = ProjectTurnScope("android", "main", "mobile")

    @Test fun drainsOnlyTheSelectedProjectChatAndRootInOrder() {
        val otherProject = Item(chat.copy(projectId = "website"), "other project")
        val otherChat = Item(chat.copy(chatId = "review"), "other chat")
        val oldRoot = Item(chat.copy(rootPath = "outdated"), "old root")
        val first = Item(chat, "first")
        val second = Item(chat, "second")
        val queue = listOf(otherProject, oldRoot, otherChat, first, second)
        assertEquals(first, ProjectWorkQueuePolicy.next(queue, chat, Item::scope))
        assertEquals(second, ProjectWorkQueuePolicy.next(queue - first, chat, Item::scope))
        assertNull(ProjectWorkQueuePolicy.next(queue - first - second, chat, Item::scope))
        assertEquals(otherProject, ProjectWorkQueuePolicy.next(queue, otherProject.scope, Item::scope))
    }

    @Test fun waitingForAnApkCannotAcceptAgentSteering() {
        assertTrue(ProjectWorkQueuePolicy.canSteer(running = true, waitingForBuild = false))
        assertFalse(ProjectWorkQueuePolicy.canSteer(running = true, waitingForBuild = true))
        assertFalse(ProjectWorkQueuePolicy.canSteer(running = false, waitingForBuild = false))
    }

    @Test fun queueWaitsForRealBuildAndReleasesOnceItsOwnerFinishes() {
        assertFalse(ProjectWorkQueuePolicy.canDrain(true, false, true, false))
        assertTrue(ProjectWorkQueuePolicy.canDrain(true, false, false, false))
        assertFalse(ProjectWorkQueuePolicy.canDrain(false, false, false, false))
        assertFalse(ProjectWorkQueuePolicy.canDrain(true, true, false, false))
        assertFalse(ProjectWorkQueuePolicy.canDrain(true, false, false, true))
    }

    @Test fun durableTerminalReceiptSettlesReconnectOnlyAfterItsOwnerReleased() {
        assertTrue(ProjectWorkQueuePolicy.ownsSettledLogicalTurn("task", "task", "retry-leg", "db-event", false))
        assertFalse(ProjectWorkQueuePolicy.ownsSettledLogicalTurn("task", "task", "retry-leg", "db-event", true))
        assertFalse(ProjectWorkQueuePolicy.ownsSettledLogicalTurn("new", "task", "retry-leg", "db-event", false))
        assertFalse(ProjectWorkQueuePolicy.ownsSettledLogicalTurn("task", "task", "retry-leg", null, false))
    }

    @Test fun missingOrRetiredReceiptsCannotFinishDifferentWork() {
        assertFalse(ProjectWorkQueuePolicy.ownsTerminalReceipt("new", null, "old", "session"))
        assertFalse(ProjectWorkQueuePolicy.ownsTerminalReceipt("task", "new-session", "task", "old-session"))
        assertFalse(ProjectWorkQueuePolicy.ownsTerminalReceipt(null, null, null, "session"))
        assertFalse(ProjectWorkQueuePolicy.ownsTerminalReceipt("task", null, "task", null))
        assertFalse(ProjectWorkQueuePolicy.ownsTerminalReceipt("task", null, "task", "session"))
        assertTrue(ProjectWorkQueuePolicy.ownsTerminalReceipt("task", "session", "task", "session"))
    }
}
