package com.orqen.harness.data

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PrivateWorkFolderTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun migratesOriginalTaskAndFindsPlanOnlyInOwningChat() {
        val root = folder.root
        val legacy = TaskCheckpointStore(FileCheckpointStorage(File(root, "task-checkpoints")))
        val checkpoint = TaskCheckpoint("task-1", "sella", "thread-1", "model", "fixture",
            originalPrompt = "Implement the plan just approved in this chat:\nMake six pages.",
            completedSteps = listOf("Created cart"), remainingSteps = listOf("Review mobile layout"))
        legacy.save(checkpoint)
        val store = TaskCheckpointStore.forApp(root)
        assertEquals(checkpoint, store.load("task-1"))
        assertTrue(File(root, ".orqen/work").isDirectory)
        assertFalse(File(root, "task-checkpoints").exists())
        assertEquals("Make six pages.", store.latestAgreedPlan("sella", "thread-1"))
        assertNull(store.latestAgreedPlan("sella", "thread-2"))
        assertNull(store.latestAgreedPlan("different-project", "thread-1"))
        store.save(checkpoint.copy(agreedPlan = "New plan saved", phase = TaskPhase.DONE))
        assertEquals("New plan saved", TaskCheckpointStore.forApp(root).latestAgreedPlan("sella", "thread-1"))
    }
}
