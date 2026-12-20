package com.orqen.harness.runtime

import java.nio.file.Files
import java.nio.file.Path
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.RuntimeEvent
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedWorkspaceMovesTest {
    @get:Rule val temporary = TemporaryFolder()

    private val fixtureMutation = ManagedWorkspaceMutation { root, source, destination, _, _ ->
        val target = root.resolve(destination)
        if (Files.exists(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) 1 else {
            if (source == null) Files.createDirectory(target)
            else Files.move(root.resolve(source), target)
            0
        }
    }
    private fun layout(root: Path, mutation: ManagedWorkspaceMutation = fixtureMutation) =
        ManagedProjectTools(root, workspaceMutation = mutation)
    private fun args(path: String, source: String? = null): JSONObject =
        JSONObject().put("path", path).put("reason", "Reorganize local files").also {
            if (source != null) it.put("source", source)
        }

    @Test fun catalogueScopePlansAndRealActionsAgreeForDirectoryMove() {
        assertTrue(MANAGED_LAYOUT_TOOLS.all { it in SCOPED_FILE_TOOLS })
        val first = ManagedPlanFirst(enabled = true)
        assertNotNull(first.beforeTool(MANAGED_MOVE_PATH, false, true, false))
        assertNull(first.beforeTool(MANAGED_MOVE_PATH, true, true, true))
        val root = temporary.newFolder().toPath()
        Files.createDirectories(root.resolve("apps/admin"))
        Files.write(root.resolve("apps/admin/readme.md"), byteArrayOf(1, 2, 3))
        val tools = layout(root)
        val mkdir = tools.prepare(MANAGED_CREATE_DIRECTORY, args("workspace"))
        assertFalse(mkdir.alwaysAsk)
        assertEquals("verified", JSONObject(mkdir.guardedPerform!!.invoke { true }).getString("status"))
        val move = tools.prepare(MANAGED_MOVE_PATH, args("workspace/clients", "apps"))
        assertTrue(move.alwaysAsk)
        assertEquals("apps", move.sourcePath)
        assertEquals("workspace/clients", move.path)
        assertTrue(Files.exists(root.resolve("apps")))
        val output = JSONObject(move.guardedPerform!!.invoke { true })
        assertEquals("verified", output.getString("status"))
        assertTrue(output.getBoolean("source_absent"))
        assertEquals(3, output.getInt("verified_entries"))
        assertArrayEquals(byteArrayOf(1, 2, 3), Files.readAllBytes(root.resolve("workspace/clients/admin/readme.md")))
        assertTrue(tools.matchesLayoutReceipt(move.layoutReceipt!!))
        assertEquals(move.fileEffect!!.after, tools.layoutFingerprint("workspace/clients"))
        Files.write(root.resolve("workspace/clients/admin/readme.md"), byteArrayOf(3))
        assertFalse(tools.matchesLayoutReceipt(move.layoutReceipt!!))
    }

    @Test fun changedSourceDestinationOrPermissionNeverPublishes() {
        val root = temporary.newFolder().toPath()
        val original = Files.write(root.resolve("file.txt"), byteArrayOf(1))
        var called = false
        val tools = layout(root, ManagedWorkspaceMutation { _, _, _, _, _ -> called = true; 1 })
        val first = tools.prepare(MANAGED_MOVE_PATH, args("first.txt", "file.txt"))
        assertTrue(runCatching { first.guardedPerform!!.invoke { false } }.isFailure)
        val second = tools.prepare(MANAGED_MOVE_PATH, args("second.txt", "file.txt"))
        Files.write(original, byteArrayOf(2, 3))
        assertTrue(runCatching { second.guardedPerform!!.invoke { true } }.isFailure)
        val third = tools.prepare(MANAGED_MOVE_PATH, args("third.txt", "file.txt"))
        val target = Files.write(root.resolve("third.txt"), byteArrayOf(9))
        assertTrue(runCatching { third.guardedPerform!!.invoke { true } }.isFailure)
        assertFalse(called)
        assertArrayEquals(byteArrayOf(2, 3), Files.readAllBytes(original))
        assertArrayEquals(byteArrayOf(9), Files.readAllBytes(target))
    }

    @Test fun protectedSymlinkAndTraversalTargetsNeverEnterNativePath() {
        val root = temporary.newFolder().toPath()
        val outside = temporary.newFolder().toPath()
        Files.createDirectories(root.resolve("apps"))
        Files.createSymbolicLink(root.resolve("apps/foreign"), outside)
        val tools = layout(root, ManagedWorkspaceMutation { _, _, _, _, _ -> error("must not be called") })
        assertTrue(runCatching { tools.prepare(MANAGED_MOVE_PATH, args("clients", "apps")) }.isFailure)
        Files.delete(root.resolve("apps/foreign"))
        Files.write(root.resolve("apps/.env"), byteArrayOf(0, 1))
        assertTrue(runCatching { tools.prepare(MANAGED_MOVE_PATH, args("clients", "apps")) }.isFailure)
        assertTrue(runCatching { tools.prepare(MANAGED_MOVE_PATH, args(".github/workflows/job.yml", "apps/.env")) }.isFailure)
        assertTrue(runCatching { tools.prepare(MANAGED_CREATE_DIRECTORY, args("../escape")) }.isFailure)
        assertTrue(Files.exists(root.resolve("apps/.env")))
    }

    @Test fun duplicateReviewIsSkippedOnlyForVerifiedMoveAtLiveExplicitMaximum() = runBlocking {
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        for ((name, explicit, revoked) in listOf(
            Triple("full", true, false), Triple("not-explicit", false, false), Triple("revoked", true, true),
        )) {
            val root = temporary.newFolder().toPath()
            Files.write(root.resolve("source.txt"), "keep these bytes".toByteArray(Charsets.UTF_8))
            val route = requireNotNull(ManagedDshRoute.from(profile))
            val mode = if (explicit) PermissionMode.FULL_ACCESS else PermissionMode.FULL_AUTO
            var approval = false
            var activeMode = mode
            var turn = 0
            val agent = ManagedDshSession({ _, _, _, _, _, _ ->
                val content = if (turn++ == 0) JSONObject().put("tool_calls", JSONArray().put(
                    JSONObject().put("id", "relocate").put("function", JSONObject().put("name", MANAGED_MOVE_PATH)
                        .put("arguments", args("target.txt", "source.txt").toString()))))
                else JSONObject().put("content", "Report only the observed outcome.")
                JSONObject().put("choices", JSONArray().put(JSONObject().put("message", content)))
            }, { m, _ -> PermissionPolicy(m) }, { _, _, _ -> }, maximumStillAllowed = { explicit },
                liveFilePermission = { activeMode }, workspaceMutation = fixtureMutation)
            agent.run("fixture", name, root, profile, route, mode, "fixture", "Move source to target",
                { false }, { _, _ -> "" }, allowBackedUpExactEdits = explicit) {
                if (it is RuntimeEvent.ToolRequested) {
                    approval = true
                    agent.respond(it.request, false)
                }
                if (it is RuntimeEvent.ToolStarted && revoked) activeMode = PermissionMode.FULL_AUTO
            }
            assertEquals(name, !explicit, approval)
            assertEquals(name, explicit && !revoked, Files.exists(root.resolve("target.txt")))
            assertEquals(name, !explicit || revoked, Files.exists(root.resolve("source.txt")))
        }
    }

    @Test fun plannedMovesNeedVerifiedReceiptsAndMustBeCurrent() {
        val journalFolder = temporary.newFolder()
        val steps = listOf("ย้าย 2 โฟลเดอร์ไปที่รากโปรเจกต์", "Summarize changes")
        val journal = ManagedWorkJournal(journalFolder, "project", "chat", "task", "Move local folders")
        assertTrue(journal.recordPlan(steps, emptySet()))
        assertTrue(journal.update(1, "start", ""))
        journal.observe("write_file", "restructure.sh", true, true, "Saved")
        assertFalse(journal.update(1, "done", ""))
        val a = ManagedLayoutReceipt("apps", "workspace/apps", "a".repeat(64))
        val b = ManagedLayoutReceipt("packages", "workspace/packages", "b".repeat(64))
        journal.observeVerifiedLayout(a)
        journal.observeVerifiedLayout(a)
        assertFalse(journal.update(1, "done", ""))
        journal.observeVerifiedLayout(b)
        val reloaded = ManagedWorkJournal(journalFolder, "project", "chat", "task", "Move local folders")
        reloaded.revalidateActiveLayouts { it == a }
        assertFalse(reloaded.update(1, "done", ""))
        reloaded.observeVerifiedLayout(b)
        assertTrue(reloaded.update(1, "done", ""))
        val english = ManagedWorkJournal(journalFolder, "project", "chat", "task-en", "Move local folders")
        assertTrue(english.recordPlan(listOf("Move apps into the project layout", "Summarize changes"), emptySet()))
        assertTrue(english.update(1, "start", ""))
        english.observe("write_file", "restructure.sh", true, true, "Saved")
        assertFalse(english.update(1, "done", ""))
    }

    @Test fun renameOfASourceIdentifierStillUsesExactEditEvidence() {
        for ((index, title) in listOf("Rename the Kotlin function", "เปลี่ยนชื่อตัวแปรในโค้ด").withIndex()) {
            val journal = ManagedWorkJournal(temporary.newFolder(), "project", "chat", "rename$index", title)
            assertTrue(journal.recordPlan(listOf(title, "Summarize changes"), emptySet()))
            assertTrue(journal.update(1, "start", ""))
            journal.observe("edit_file", "App.kt", true, true, "Applied one exact edit.")
            assertTrue(journal.update(1, "done", ""))
        }
    }
}
