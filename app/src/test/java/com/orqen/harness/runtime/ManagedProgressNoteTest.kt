package com.orqen.harness.runtime

import java.nio.file.Files
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedProgressNoteTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun exactProgressNoteCanBeWrittenAndPatchedButNotDeleted() {
        val root = temporary.newFolder()
        val tools = ManagedProjectTools(root.toPath())
        val path = ".ai/PROGRESS.md"
        tools.prepare("write_file", JSONObject().put("path", path).put("content", "# Progress\n\nPlanned\n")).perform()
        tools.prepare("edit_file", JSONObject().put("path", path)
            .put("old_text", "Planned").put("new_text", "Verified in workspace").put("reason","Record observed state")).perform()
        assertEquals("# Progress\n\nVerified in workspace\n", root.resolve(path).readText())
        assertNotEquals("missing", tools.fingerprintPath(path))
        assertFalse(runCatching { tools.prepare("delete_file", JSONObject().put("path", path).put("reason","No longer needed")) }.isSuccess)
    }

    @Test fun permissionExceptionDoesNotOpenOtherDotfilesOrExternalLinks() {
        val root = temporary.newFolder("root")
        val foreign = temporary.newFolder("foreign")
        val tools = ManagedProjectTools(root.toPath())
        for (path in listOf(".ai/private.md", ".github/workflows/action.yml", ".git/config")) {
            assertFalse(runCatching { tools.prepare("write_file", JSONObject().put("path", path).put("content","test")) }.isSuccess)
        }
        Files.createSymbolicLink(root.resolve(".ai").toPath(), foreign.toPath())
        assertFalse(runCatching { tools.prepare("write_file", JSONObject().put("path", ".ai/PROGRESS.md").put("content","test")) }.isSuccess)
        assertFalse(foreign.resolve("PROGRESS.md").exists())
    }

    @Test fun nestedWorkspaceDoesNotShadowInheritedImportArea() {
        val root = temporary.newFolder("repo")
        val nested = root.resolve("app").apply { mkdir() }
        root.resolve(".ai").mkdir()
        root.resolve(".ai/PROGRESS.md").writeText("Repo note")
        val tools = ManagedProjectTools(nested.toPath(), root.toPath())
        assertFalse(runCatching { tools.prepare("write_file", JSONObject().put("path",".ai/PROGRESS.md")
            .put("content","Nested note")) }.isSuccess)
        assertFalse(nested.resolve(".ai").exists())
        assertEquals("Repo note", root.resolve(".ai/PROGRESS.md").readText())
    }
}
