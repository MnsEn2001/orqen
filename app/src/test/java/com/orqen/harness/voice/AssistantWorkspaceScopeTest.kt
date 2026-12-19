package com.orqen.harness.voice

import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.ChatMessage
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import org.junit.Assert.*
import org.junit.Test

class AssistantWorkspaceScopeTest {
    @Test fun discoveryPaginatesAndDoesNotFollowLinksOrExposeSecretPaths() {
        val base = Files.createTempDirectory("voice-scope").toRealPath().toFile()
        try {
            val root = base.resolve("project/src").apply { mkdirs() }
            base.resolve("other").mkdir()
            val external = base.resolve("other/Other.kt").apply { writeText("class External") }
            Files.createSymbolicLink(root.resolve("External.kt").toPath(), external.toPath())
            Files.createSymbolicLink(root.resolve("other-src").toPath(), external.parentFile.toPath())
            root.resolve("A.kt").writeText("class A")
            root.resolve("B.kt").writeText("class B")
            root.resolve(".env").writeText("SECRET=never-visible")
            root.resolve("backup.pem").writeText("never-visible")
            root.resolve("Z.png").writeBytes(byteArrayOf(0, 1, 2))
            fun inspect(mode: String, path: String, offset: Int = 0, limit: Int = 1, query: String = "") =
                AssistantProjectEvidence.inspect(base, "project", "src", mode, path, query, offset, limit)
            val first = requireNotNull(inspect("list", "."))
            assertEquals(1, first.getInt("next_offset"))
            assertEquals("A.kt", first.getJSONArray("untrusted_workspace_entries").getJSONObject(0).getString("path"))
            val more = requireNotNull(inspect("list", ".", offset = 1, limit = 40))
            val entries = more.getJSONArray("untrusted_workspace_entries")
            assertEquals(2, entries.length())
            assertEquals(3L, entries.getJSONObject(1).getLong("bytes"))
            assertEquals("file", entries.getJSONObject(1).getString("kind"))
            assertNull(inspect("metadata", "External.kt"))
            assertNull(inspect("list", "other-src"))
            assertNull(inspect("metadata", "../other/Other.kt"))
            assertNull(AssistantProjectEvidence.excerpt(base, "project", "src", "Z.png", 1, 10))
            val found = requireNotNull(inspect("find_symbol", ".", query = "B"))
            assertEquals("B.kt", found.getJSONArray("untrusted_workspace_entries").getJSONObject(0).getString("path"))
            assertEquals(0, requireNotNull(inspect("find_symbol", ".", query = "External")).getInt("scan_count"))
        } finally { base.deleteRecursively() }
    }

    @Test fun revisionHashesExactFileContentsNotOnlyTimestampAndSize() {
        val base = Files.createTempDirectory("voice-revision").toRealPath().toFile()
        try {
            val root = base.resolve("p").apply { mkdir() }
            val file = root.resolve("Settings.json")
            file.writeText("""{"region":"US"}""")
            val timestamp = FileTime.fromMillis(123_456)
            Files.setLastModifiedTime(file.toPath(), timestamp)
            fun excerpt() = AssistantProjectEvidence.excerpt(base, "p", "", "Settings.json", 1, 4)
            val initial = requireNotNull(excerpt())
            assertEquals("matching_double_read_not_workspace_snapshot", initial.getString("consistency"))
            assertEquals(64, initial.getString("revision_sha256").length)
            file.writeText("""{"region":"TH"}""")
            Files.setLastModifiedTime(file.toPath(), timestamp)
            assertNotEquals(initial.getString("revision_sha256"), requireNotNull(excerpt()).getString("revision_sha256"))
            file.writeText("""{"password":"leave-this-private"}""")
            assertNull(excerpt())
        } finally { base.deleteRecursively() }
    }

    @Test fun exactSessionOrCategoryCanFindOlderFailureWithoutClaimingMissingId() {
        val old = ChatMessage(id = "work:session-old:100:0", fromUser = false, text = "",
            workItems = listOf(
                ActivityItem("check_syntax completed", "Program timed out", executionSucceeded = false, toolFinishedAtMillis = 100),
                ActivityItem("read_file completed", "HTTP 429 https://private.example/?token=redacted", executionSucceeded = false,
                    toolFinishedAtMillis = 200),
            ))
        val user = ChatMessage(fromUser = true, text = "current")
        val latest = ChatMessage(fromUser = false, text = "",
            workItems = listOf(ActivityItem("list_files completed", "", executionSucceeded = true, toolFinishedAtMillis = 300)))
        val all = listOf(old, user, latest)
        val selected = AssistantRunEvidence.snapshot(all, emptyList(), 1, "interrupted", "current only",
            AssistantRunEvidence.Filter(runId = "session-old"))
        assertEquals(2, selected.getInt("receipt_count"))
        assertEquals(1, selected.getInt("next_offset"))
        assertFalse(selected.has("untrusted_terminal_failure"))
        val http = selected.getJSONArray("untrusted_latest_tool_receipts").getJSONObject(0)
        assertEquals(429, http.getInt("http_code_in_receipt_text"))
        assertFalse(http.toString().contains("private.example"))
        val next = AssistantRunEvidence.snapshot(all, emptyList(), 1, null, null,
            AssistantRunEvidence.Filter(runId = "session-old", offset = 1))
        assertEquals("timeout", next.getJSONArray("untrusted_latest_tool_receipts").getJSONObject(0).getString("error_category_hint"))
        val missing = AssistantRunEvidence.snapshot(all, emptyList(), 4, null, null,
            AssistantRunEvidence.Filter(runId = "nonexistent"))
        assertEquals(0, missing.getInt("receipt_count"))
    }
}
