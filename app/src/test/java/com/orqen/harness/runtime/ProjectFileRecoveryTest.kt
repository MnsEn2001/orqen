package com.orqen.harness.runtime

import com.orqen.harness.data.CheckpointFileEffect
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.RuntimeEvent
import java.nio.file.Files
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProjectFileRecoveryTest {
    @get:Rule val temp = TemporaryFolder()
    private fun digest(text: String) = MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray())
        .joinToString("") { "%02x".format(it) }

    @Test fun workspaceDeletionRunsOnceWithoutPromptAndCanBeRestoredAfterRestart() = runBlocking {
        val workspace = temp.newFolder()
        val privateFiles = temp.newFolder()
        val root = workspace.toPath()
        val target = workspace.resolve("obsolete.md")
        target.writeText("Original recoverable text.")
        val recovery = requireNotNull(ProjectFileRecovery.forProject(privateFiles, "myproject", root))
        var responses = 0
        var completed = false
        val profile = ProviderProfile(ProviderKind.DEEPSEEK)
        val agent = ManagedDshSession({ _, _, _, _, _, _ ->
            val output = if (responses++ == 0) JSONObject().put("tool_calls", JSONArray().put(
                JSONObject().put("id", "delete").put("function", JSONObject().put("name", "delete_file")
                    .put("arguments", JSONObject().put("path", "obsolete.md").put("reason", "Remove old notes").toString()))))
            else JSONObject().put("content", "Done.")
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", output)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        agent.run("myproject", "session", root, profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_ACCESS, "fixture", "Delete obsolete.md.", { false }, { _, _ -> "" },
            allowBackedUpExactEdits = true, recovery = recovery) {
            if (it is RuntimeEvent.ToolRequested) fail("No prompt for a recoverable workspace file")
            if (it is RuntimeEvent.ToolCompleted) completed = it.succeeded == true
        }
        assertTrue(completed)
        assertFalse(target.exists())
        val afterRestart = requireNotNull(ProjectFileRecovery.forProject(privateFiles, "myproject", root))
        assertEquals("obsolete.md", afterRestart.restore(afterRestart.entries().single().id))
        assertEquals("Original recoverable text.", target.readText())
        assertTrue(afterRestart.entries().isEmpty())
    }

    @Test fun restoreNeverOverwritesAChangedFileOrCrossesProjectBoundary() {
        val workspace = temp.newFolder()
        val privateFiles = temp.newFolder()
        val root = workspace.toPath()
        val file = workspace.resolve("App.kt").apply { writeText("previous source") }
        val recovery = requireNotNull(ProjectFileRecovery.forProject(privateFiles, "project-a", root))
        assertTrue(recovery.capture(CheckpointFileEffect(file.name, digest("previous source"), digest("new source"))))
        val entry = recovery.entries().single()
        assertNull(ProjectFileRecovery.forProject(privateFiles, "project-b", root)?.restore(entry.id))
        assertNull(ProjectFileRecovery.forProject(privateFiles, "project-a", temp.newFolder().toPath())?.restore(entry.id))
        file.writeText("current work")
        val restored = requireNotNull(recovery.restore(entry.id))
        assertNotEquals(file.name, restored)
        assertEquals("current work", file.readText())
        assertEquals("previous source", workspace.resolve(restored).readText())
    }

    @Test fun sqlEditAfterLayoutMoveCapturesCurrentBytesAtNewPath() = runBlocking {
        val workspace = temp.newFolder()
        val source = workspace.resolve("blueprint").apply { mkdir() }.resolve("0002_catalog.sql")
        val old = "CREATE TABLE catalog (price INT NOT NULL);"
        source.writeText(old)
        val destination = workspace.resolve("packages/database/migrations").apply { mkdirs() }.resolve(source.name)
        Files.move(source.toPath(), destination.toPath())
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val recovery = requireNotNull(ProjectFileRecovery.forProject(temp.newFolder(), "shop", workspace.toPath()))
        var requests = 0
        val path = "packages/database/migrations/0002_catalog.sql"
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            val body = if (requests++ == 0) JSONObject().put("tool_calls", JSONArray().put(
                JSONObject().put("id", "edit-sql").put("function", JSONObject().put("name", "edit_file")
                    .put("arguments", JSONObject().put("path", path).put("old_text", "price INT")
                        .put("new_text", "price BIGINT").put("reason", "Widen product price without rewriting other columns").toString()))))
            else JSONObject().put("content", "Observed the file edit.")
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", body)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        session.run("shop", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_ACCESS, "fixture", "Update the migration", { false }, { _, _ -> "" },
            allowBackedUpExactEdits = true, recovery = recovery) {
            if (it is RuntimeEvent.ToolRequested) fail("Verified ordinary SQL edits should be recoverable")
        }
        assertFalse(source.exists())
        assertEquals(old.replace("price INT", "price BIGINT"), destination.readText())
        val saved = recovery.entries().single()
        assertEquals(path, saved.path)
        val restored = requireNotNull(recovery.restore(saved.id))
        assertNotEquals(path, restored)
        assertEquals(old, workspace.resolve(restored).readText())
    }

    @Test fun unknownBackupProtectedFilesAndLinksDoNotUnlockAnAutomaticMutation() {
        val root = temp.newFolder().toPath()
        val outside = temp.newFile().apply { writeText("private") }
        Files.createSymbolicLink(root.resolve("linked.kt"), outside.toPath())
        val recovery = requireNotNull(ProjectFileRecovery.forProject(temp.newFolder(), "project", root))
        for (path in listOf("../escape.kt", "linked.kt", ".env", "build.gradle.kts", "absent.kt")) {
            assertFalse(path, recovery.capture(CheckpointFileEffect(path, digest("private"), "missing")))
        }
        val file = Files.write(root.resolve("normal.kt"), "ordinary".encodeToByteArray())
        assertFalse(recovery.capture(CheckpointFileEffect(file.fileName.toString(), digest("unexpected bytes"), "missing")))
        assertTrue(recovery.entries().isEmpty())
        assertEquals("private", outside.readText())
    }
}
