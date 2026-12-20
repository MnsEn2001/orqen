package com.orqen.harness.runtime

import com.orqen.harness.data.CheckpointFileEffect
import java.nio.file.Files
import java.security.MessageDigest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedWorkflowDocumentsTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun searchableOpenApiRoadmapAndMigrationAreNotFakeNoMatches() {
        val root = temp.newFolder()
        val fixtures = mapOf("contracts/openapi.yaml" to "paths:\n  /checkout: {}",
            "roadmap/tasks.csv" to "id,status\ncheckout,in_progress", "migrations/0001.sql" to "-- checkout")
        val tools = ManagedProjectTools(root.toPath())
        for ((path, body) in fixtures) {
            root.resolve(path).apply { parentFile!!.mkdirs(); writeText(body) }
            val result = JSONObject(tools.prepare("search_code",
                JSONObject().put("path", path).put("query", "checkout")).perform())
            assertEquals("complete", result.getString("status"))
            assertEquals(path, result.getJSONArray("results").getJSONObject(0).getString("path"))
        }
        root.resolve(".env").writeText("checkout=private")
        assertTrue(runCatching { tools.prepare("search_code", JSONObject().put("path", ".env").put("query", "checkout")) }.isFailure)
        val missing = JSONObject(tools.prepare("search_code",
            JSONObject().put("path", "not-found.yaml").put("query", "checkout")).perform())
        assertEquals("unavailable", missing.getString("status"))
    }

    @Test fun recoveryAdmitsExactlyTheManagedProgressNoteAndRefusesLinks() {
        val root = temp.newFolder()
        val note = root.resolve(".ai/PROGRESS.md").apply { parentFile!!.mkdirs(); writeText("original progress") }
        val backup = requireNotNull(ProjectFileRecovery.forProject(temp.newFolder(), "vshop", root.toPath()))
        val action = ManagedProjectTools(root.toPath()).prepare("edit_file", JSONObject()
            .put("path", ".ai/PROGRESS.md").put("old_text", "original progress").put("new_text", "updated progress").put("reason", "Record the latest verified step"))
        val effect = requireNotNull(action.fileEffect)
        assertEquals(CheckpointFileEffect(".ai/PROGRESS.md", sha("original progress"), sha("updated progress")), effect)
        assertTrue(backup.capture(effect))
        action.perform()
        val restored = requireNotNull(backup.restore(backup.entries().single().id))
        assertEquals("updated progress", note.readText())
        assertEquals("original progress", root.resolve(restored).readText())
        for (path in listOf(".ai/private.md", ".ai/progress.md", "sub/.ai/PROGRESS.md", ".github/workflows/ci.yaml", ".git/config")) {
            assertFalse(path, ManagedEditRisk.canUseWorkspaceRecovery(path))
        }
        val outside = temp.newFile().apply { writeText("original progress") }
        assertTrue(note.delete())
        Files.createSymbolicLink(note.toPath(), outside.toPath())
        assertFalse(backup.capture(effect))
        assertEquals("original progress", outside.readText())
    }

    @Test fun yamlSanityCheckParsesStructureAndNeverRunsWorkflowSteps() {
        val root = temp.newFolder()
        val workflow = root.resolve("ci.yml")
        val tools = ManagedProjectTools(root.toPath())
        fun check(text: String): String {
            workflow.writeText(text)
            return tools.prepare("check_syntax", JSONObject().put("path", workflow.name)).perform()
        }
        assertTrue(check("steps:\n  - run: touch must-not-exist.txt\n").startsWith("Syntax check passed."))
        assertFalse(root.resolve("must-not-exist.txt").exists())
        assertTrue(check("paths: [\n").startsWith("Syntax check failed"))
        assertFalse(check("thing: ".plus("[".repeat(70)).plus("0").plus("]".repeat(70))).startsWith("Syntax check passed."))
    }

    private fun sha(value: String) = MessageDigest.getInstance("SHA-256").digest(value.encodeToByteArray())
        .joinToString("") { "%02x".format(it) }
}
