package com.orqen.harness.voice

import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AssistantProjectEvidenceTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun globalCanReadOnlyExactProgressNoteInsideItsWorkspace() {
        val workspaces = temp.newFolder()
        val project = workspaces.resolve("p").apply { mkdir() }
        val dot = project.resolve(".ai").apply { mkdir() }
        dot.resolve("PROGRESS.md").writeText("Observed work only")
        dot.resolve("PRIVATE.md").writeText("not exposed")
        assertEquals("Observed work only",
            AssistantProjectEvidence.excerpt(workspaces, "p", ".", ".ai/PROGRESS.md", 1, 10)?.optString("untrusted_source"))
        assertNull(AssistantProjectEvidence.excerpt(workspaces, "p", ".", ".ai/PRIVATE.md", 1, 10))
        val outsider = temp.newFile().apply { writeText("outside") }
        val note = dot.resolve("PROGRESS.md")
        assertTrue(note.delete())
        Files.createSymbolicLink(note.toPath(), outsider.toPath())
        assertNull(AssistantProjectEvidence.excerpt(workspaces, "p", ".", ".ai/PROGRESS.md", 1, 10))
    }

    @Test fun globalSearchDistinguishesNoMatchesFromUnreadableInScopeText() {
        val workspaces = temp.newFolder()
        val project = workspaces.resolve("p").apply { mkdir() }
        val docs = project.resolve("docs").apply { mkdir() }
        docs.resolve("notes.md").writeText("Cloudflare staging")
        fun find(query: String) = checkNotNull(AssistantProjectEvidence.inspect(
            workspaces, "p", ".", "search_code", "docs", query, 0, 10))
        assertEquals(1, find("Cloudflare").getJSONArray("untrusted_workspace_entries").length())
        val complete = find("absent")
        assertEquals("complete", complete.getString("status"))
        assertEquals(0, complete.getJSONArray("untrusted_workspace_entries").length())
        docs.resolve("too-large.md").writeText("x".repeat(160_001))
        val incomplete = find("absent")
        assertTrue(incomplete.getBoolean("partial_scan"))
        assertEquals("partial_or_unavailable", incomplete.getString("status"))
        assertEquals(0, incomplete.getJSONArray("untrusted_workspace_entries").length())
    }
}
