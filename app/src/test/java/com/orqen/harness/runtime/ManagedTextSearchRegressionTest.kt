package com.orqen.harness.runtime

import com.orqen.harness.voice.AssistantProjectEvidence
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedTextSearchRegressionTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun preciseEditDoesNotTruncateLargeExistingDocumentation() {
        val root = temp.newFolder()
        val doc = File(root, "PROJECT.md")
        val before = "Existing requirements.\n" + "x".repeat(15_070 - "Existing requirements.\n".length)
        doc.writeText(before)
        ManagedProjectTools(root.toPath()).prepare("edit_file", JSONObject()
            .put("path", "PROJECT.md").put("old_text", "Existing requirements")
            .put("new_text", "Revised requirements")).perform()
        assertEquals(before.replace("Existing requirements", "Revised requirements"), doc.readText())
        assertEquals(15_069L, doc.length())
    }

    @Test fun distinguishesUnavailableAndPartialFromVerifiedEmptySearch() {
        val root = temp.newFolder()
        File(root, "short.md").writeText("No relevant text")
        File(root, "large.md").writeText("x".repeat(100_000))
        File(root, "fixture.json").writeText("""{"path":"a","kind":"binary","description":"real evidence"}""")
        val files = ManagedProjectTools(root.toPath())
        fun search(path: String, query: String = "missing needle") = JSONObject(files.prepare("search_code",
            JSONObject().put("path", path).put("query", query)).perform())
        assertEquals("complete", search("short.md").getString("status"))
        assertEquals(0, search("short.md").getJSONArray("results").length())
        assertEquals("unavailable", search("missing.md").getString("status"))
        assertEquals("unavailable", search("large.md").getString("status"))
        assertEquals("partial", search(".").getString("status"))
        assertEquals(1, search("fixture.json", "real evidence").getJSONArray("results").length())
    }

    @Test fun exposesOnlyExplicitNoteAsReadOnlyEvidence() {
        assertTrue(AssistantProjectEvidence.allowed(".ai/PROGRESS.md"))
        assertFalse(AssistantProjectEvidence.allowed(".ai/AGENT.md"))
        assertFalse(AssistantProjectEvidence.allowed(".git/config"))
        assertFalse(AssistantProjectEvidence.allowed(".github/workflows/ci.yml"))
        val root = temp.newFolder()
        File(root, ".ai").mkdir()
        File(root, ".ai/PROGRESS.md").writeText("Verified milestone only.")
        val args = JSONObject().put("path", ".ai/PROGRESS.md")
        val files = ManagedProjectTools(root.toPath())
        assertEquals("Verified milestone only.", files.prepare("read_file", args).perform())
        assertThrows(IllegalArgumentException::class.java) { files.prepare("delete_file", args) }
    }
}
