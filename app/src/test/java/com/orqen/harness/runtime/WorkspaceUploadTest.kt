package com.orqen.harness.runtime

import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceUploadTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun root(): Path = tmp.newFolder().toPath().toRealPath()
    private fun stage(root: Path): Path = Files.createTempDirectory(root, ".orqen-upload-").resolve("payload")
    private fun write(path: Path, text: String): Path = path.also {
        Files.createDirectories(it.parent)
        Files.write(it, text.toByteArray())
    }
    private fun at(root: Path, rel: String) = root.resolve(rel).toFile().readText()
    private suspend fun publish(root: Path, stage: Path, name: String,
        decide: suspend (WorkspaceUpload.Conflict) -> WorkspaceUpload.Choice) =
        WorkspaceUpload.publish(root, "", stage, name, {}, {}, decide)

    @Test fun sameSizeChangedContentRequiresExplicitReplace() = runBlocking<Unit> {
        val root = root()
        write(root.resolve("ฉาก.txt"), "old")
        val out = publish(root, write(stage(root), "new"), "ฉาก.txt") {
            assertFalse(it.folder)
            assertEquals(1, it.changes)
            assertTrue(it.canReplace)
            assertEquals("old", at(root, "ฉาก.txt"))
            WorkspaceUpload.Choice.REPLACE
        }
        assertEquals(WorkspaceUpload.Outcome.SAVED, out.outcome)
        assertEquals("new", at(root, "ฉาก.txt"))
    }

    @Test fun identicalDoesNotAskOrCreateNumberedDuplicate() = runBlocking<Unit> {
        val root = root()
        write(root.resolve("same.md"), "same")
        val out = publish(root, write(stage(root), "same"), "same.md") { error("unexpected dialog") }
        assertEquals(WorkspaceUpload.Outcome.IDENTICAL, out.outcome)
        assertFalse(Files.exists(root.resolve("same-2.md")))
    }

    @Test fun keepBothIncrementsSuffixAndPreservesOriginal() = runBlocking<Unit> {
        val root = root()
        write(root.resolve("map.gd"), "old")
        write(root.resolve("map-2.gd"), "also old")
        val out = publish(root, write(stage(root), "new"), "map.gd") { WorkspaceUpload.Choice.KEEP_BOTH }
        assertEquals("map-3.gd", out.name)
        assertEquals("new", at(root, "map-3.gd"))
        assertEquals("old", at(root, "map.gd"))
    }

    @Test fun recursiveMergeKeepsFilesThatAreNotInUpload() = runBlocking<Unit> {
        val root = root()
        write(root.resolve("mission/a/task.txt"), "old")
        write(root.resolve("mission/stay.txt"), "keep me")
        val folder = stage(root)
        write(folder.resolve("a/task.txt"), "new")
        write(folder.resolve("b/added.txt"), "added")
        Files.createDirectory(folder.resolve("empty"))
        publish(root, folder, "mission") {
            assertTrue(it.folder)
            assertEquals(1, it.changes)
            WorkspaceUpload.Choice.REPLACE
        }
        assertEquals("new", at(root, "mission/a/task.txt"))
        assertEquals("added", at(root, "mission/b/added.txt"))
        assertEquals("keep me", at(root, "mission/stay.txt"))
        assertTrue(Files.isDirectory(root.resolve("mission/empty")))
    }

    @Test fun typeMismatchOffersOnlyKeepBothWithoutReplacingDirectory() = runBlocking<Unit> {
        val root = root()
        write(root.resolve("mission/folder/data.txt"), "old")
        val folder = stage(root)
        write(folder.resolve("folder"), "new")
        val out = publish(root, folder, "mission") {
            assertFalse(it.canReplace)
            WorkspaceUpload.Choice.KEEP_BOTH
        }
        assertEquals("mission-2", out.name)
        assertEquals("old", at(root, "mission/folder/data.txt"))
        assertEquals("new", at(root, "mission-2/folder"))
    }

    @Test fun staleConfirmationNeverOverwritesConcurrentEdit() = runBlocking<Unit> {
        val root = root()
        val old = write(root.resolve("x.txt"), "old")
        try {
            publish(root, write(stage(root), "new"), "x.txt") {
                write(old, "external edit")
                WorkspaceUpload.Choice.REPLACE
            }
            fail("Should reject stale confirmation")
        } catch (_: IllegalArgumentException) { }
        assertEquals("external edit", at(root, "x.txt"))
    }

    @Test fun refusesProtectedPathsAndSymlinks() = runBlocking<Unit> {
        val root = root()
        val outside = write(root().resolve("outside.txt"), "external")
        Files.createSymbolicLink(root.resolve("link.txt"), outside)
        for (unsafe in listOf(".git", ".env.local", "../elsewhere", "link.txt")) {
            try {
                publish(root, write(stage(root), "new"), unsafe) { error("unexpected dialog") }
                fail("Should reject: $unsafe")
            } catch (_: IllegalArgumentException) { }
        }
        assertEquals("external", outside.toFile().readText())
    }

    @Test fun midMergeFailureRestoresPriorFiles() = runBlocking<Unit> {
        val root = root()
        write(root.resolve("project/a.txt"), "old a")
        write(root.resolve("project/b.txt"), "old b")
        val folder = stage(root)
        write(folder.resolve("a.txt"), "new a")
        write(folder.resolve("b.txt"), "new b")
        var attempts = 0
        try {
            WorkspaceUpload.publish(root, "", folder, "project", {}, {
                if (++attempts == 4) error("workspace unavailable")
            }) { WorkspaceUpload.Choice.REPLACE }
            fail("Should fail before the second write")
        } catch (failure: IllegalStateException) {
            assertEquals("workspace unavailable", failure.message)
        }
        assertEquals("old a", at(root, "project/a.txt"))
        assertEquals("old b", at(root, "project/b.txt"))
    }

    @Test fun cancelDoesNotCreateOrReplaceFiles() = runBlocking<Unit> {
        val root = root()
        write(root.resolve("x.txt"), "old")
        val out = publish(root, write(stage(root), "new"), "x.txt") { WorkspaceUpload.Choice.SKIP }
        assertEquals(WorkspaceUpload.Outcome.SKIPPED, out.outcome)
        assertEquals("old", at(root, "x.txt"))
        assertFalse(Files.exists(root.resolve("x-2.txt")))
    }
}
