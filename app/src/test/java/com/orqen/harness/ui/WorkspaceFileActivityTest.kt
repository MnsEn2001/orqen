package com.orqen.harness.ui

import com.orqen.harness.model.RuntimeEvent
import org.junit.Assert.*
import org.junit.Test

class WorkspaceFileActivityTest {
    private val roots = listOf("/workspace/game", "/data/local/game")
    private fun start(tool: String, target: String) =
        WorkspaceFileActivity.started("game-id", "chat", RuntimeEvent.ToolStarted("s", tool, target), roots)

    @Test fun `read is not edit and only exact file and ancestors match`() {
        val operation = checkNotNull(start("read_file", "src/game/Player.gd"))
        assertEquals(WorkspaceFileOperation.READ, operation.operation)
        assertEquals("Player.gd", operation.basename)
        assertTrue(operation.matches("src/game/Player.gd", false))
        assertTrue(operation.matches("src/game", true))
        assertTrue(operation.matches("src", true))
        assertFalse(operation.matches("src/ga", true))
        assertFalse(operation.matches("Player.gd", false))
        assertFalse(operation.matches("src/game2", true))
    }

    @Test fun `map absolute workspace paths and ignore commands external paths traversal and redactions`() {
        val activity = checkNotNull(start("Edit", "/workspace/game/src/Player.gd"))
        assertEquals("src/Player.gd", activity.path)
        assertEquals(WorkspaceFileOperation.EDIT, activity.operation)
        assertEquals("content/é.json", start("copy_file", "/data/local/game/content/é.json")?.path)
        assertNull(start("read_file", "/workspace/game-two/secrets.txt"))
        assertNull(start("read_file", "/workspace/game/../game-two/file"))
        assertNull(start("read_file", ".ai/[REDACTED].json"))
        assertNull(start("Bash", "cat src/Player.gd"))
    }

    @Test fun `verify ownership and only finish the matching session and tool`() {
        val activity = checkNotNull(start("Read", "src/Player.gd"))
        assertTrue(activity.isVisibleFor("game-id", "chat", "s", true))
        assertFalse(activity.isVisibleFor("other", "chat", "s", true))
        assertFalse(activity.isVisibleFor("game-id", "other", "s", true))
        assertFalse(activity.isVisibleFor("game-id", "chat", "t", true))
        assertFalse(activity.isVisibleFor("game-id", "chat", "s", false))
        assertFalse(activity.finishesWith(RuntimeEvent.ToolCompleted("t", "Read", "")))
        assertFalse(activity.finishesWith(RuntimeEvent.ToolCompleted("s", "Edit", "")))
        assertTrue(activity.finishesWith(RuntimeEvent.ToolCompleted("s", "Read", "Failed", false)))
    }
}
