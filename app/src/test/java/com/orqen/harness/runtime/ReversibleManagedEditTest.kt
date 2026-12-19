package com.orqen.harness.runtime

import com.orqen.harness.data.CheckpointFileEffect
import org.junit.Assert.*
import org.junit.Test

class ReversibleManagedEditTest {
    @Test fun scopedDeletionRequiresExplicitMaximumAndVerifiedPrivateRecovery() {
        val directory = java.nio.file.Files.createTempDirectory("scoped-delete").toFile()
        try {
            val workspace = directory.resolve("workspace").apply { mkdir() }
            val file = workspace.resolve("draft.txt").apply { writeText("keep a copy") }
            val action = ManagedProjectTools(workspace.toPath()).prepare("delete_file",
                org.json.JSONObject().put("path", "draft.txt").put("reason", "Remove local draft"))
            val recovery = ProjectFileRecovery(directory.resolve("recovery").toPath(), workspace.toPath())
            assertFalse(verifyManagedRecovery(PermissionMode.FULL_ACCESS, action, true, { true }, null, scopedFileOnly = true))
            assertFalse(verifyManagedRecovery(PermissionMode.FULL_AUTO, action, false, { true }, recovery, scopedFileOnly = true))
            assertFalse(verifyManagedRecovery(PermissionMode.FULL_ACCESS, action, false, { true }, recovery, scopedFileOnly = true))
            assertTrue(verifyManagedRecovery(PermissionMode.FULL_ACCESS, action, true, { false }, recovery, scopedFileOnly = true))
            action.perform()
            assertFalse(file.exists())
            assertEquals("draft.txt", recovery.restore(recovery.entries().single().id))
            assertEquals("keep a copy", file.readText())
        } finally { directory.deleteRecursively() }
    }

    @Test fun maximumOnlySkipsPromptForEligibleExactEditWithVerifiedBackup() {
        val exact = ManagedProjectTools.Action("edit_file", "src/App.kt", PermissionCategory.FILE_WRITE, "exact", true) { "" }
        exact.rememberProjectEdit = true
        exact.fileEffect = CheckpointFileEffect(exact.path, "a".repeat(64), "b".repeat(64))
        assertTrue(canUseReversibleManagedEdit(PermissionMode.FULL_ACCESS, exact, true) { it.path == exact.path })
        assertFalse(canUseReversibleManagedEdit(PermissionMode.FULL_ACCESS, exact, false) { true })
        assertFalse(canUseReversibleManagedEdit(PermissionMode.FULL_ACCESS, exact, true) { false })
        assertFalse(canUseReversibleManagedEdit(PermissionMode.CONFIRM_ALL, exact, true) { true })
        val full = exact.copy(tool = "write_file").apply { fileEffect = exact.fileEffect }
        assertFalse(canUseReversibleManagedEdit(PermissionMode.FULL_ACCESS, full, true) { true })
        exact.fileEffect = null
        assertFalse(canUseReversibleManagedEdit(PermissionMode.FULL_ACCESS, exact, true) { true })
    }
}
