package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceFolderImportTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun retainsSubfoldersAndBinaryBytesButDoesNotReadProtectedFiles() {
        val dir = tmp.newFolder()
        val output = dir.resolve("cave fang")
        val rows = mapOf("root" to listOf(
            WorkspaceFolderImport.Row("idle", "01_idle", true),
            WorkspaceFolderImport.Row("empty", "02_movement", true),
            WorkspaceFolderImport.Row("secret", ".env", false),
        ), "idle" to listOf(WorkspaceFolderImport.Row("png", "ภาพ.png", false)))
        val content = byteArrayOf(0, 11, -1)
        val result = WorkspaceFolderImport.copyTree("root", output.toPath(),
            children = { id, visit -> rows[id].orEmpty().forEach(visit) },
            open = { id -> assertEquals("png", id); content.inputStream() })
        assertEquals(1, result.files)
        assertEquals(3L, result.bytes)
        assertArrayEquals(content, output.resolve("01_idle/ภาพ.png").readBytes())
        assertTrue(output.resolve("02_movement").isDirectory)
        assertFalse(output.resolve(".env").exists())
    }

    @Test fun refusesRepeatedDocumentAndCleansPartialFolder() {
        val dir = tmp.newFolder()
        val output = dir.resolve("copy")
        assertThrows(IllegalArgumentException::class.java) {
            WorkspaceFolderImport.copyTree("root", output.toPath(),
                children = { _, visit -> visit(WorkspaceFolderImport.Row("root", "cycle", true)) },
                open = { error("Must not open any file") })
        }
        assertFalse(output.exists())
        assertTrue(dir.listFiles()!!.isEmpty())
    }
    @Test fun selectedDirectoryReceivesItsOwnFolderWithoutReplacingExistingAssets() {
        val project = tmp.newFolder("project")
        val parent = project.resolve("assets/monsters").apply { mkdirs() }
        val existing = parent.resolve("เขี้ยวถ้ำ").apply { mkdir() }
        existing.resolve("old.png").writeText("keep")
        val destination = WorkspaceFolderImport.workspaceDestination(project.toPath(), "assets/monsters", "เขี้ยวถ้ำ")
        WorkspaceFolderImport.copyTree("root", destination,
            children = { _, visit -> visit(WorkspaceFolderImport.Row("new", "new.png", false)) },
            open = { byteArrayOf(1, 2, 3).inputStream() })
        assertEquals(parent.resolve("เขี้ยวถ้ำ-2").toPath(), destination)
        assertArrayEquals(byteArrayOf(1, 2, 3), destination.resolve("new.png").toFile().readBytes())
        assertEquals("keep", existing.resolve("old.png").readText())
        assertFalse(project.resolve("เขี้ยวถ้ำ-2").exists())
        assertFalse(project.resolve("attachments").exists())
    }

    @Test fun rejectsInvalidDestinationAndReservedSourceName() {
        val project = tmp.newFolder("project")
        val other = tmp.newFolder("other")
        java.nio.file.Files.createSymbolicLink(project.resolve("shortcut").toPath(), other.toPath())
        project.resolve(".git").mkdir()
        for (parent in listOf("../other", ".git", "/absolute")) {
            assertThrows(IllegalArgumentException::class.java) {
                WorkspaceFolderImport.workspaceDestination(project.toPath(), parent, "sprites")
            }
        }
        for (parent in listOf("shortcut", "missing")) {
            assertThrows(IllegalStateException::class.java) {
                WorkspaceFolderImport.workspaceDestination(project.toPath(), parent, "sprites")
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            WorkspaceFolderImport.workspaceDestination(project.toPath(), "", ".git")
        }
        assertTrue(other.listFiles()!!.isEmpty())
    }

    @Test fun skippedPublishAfterDestinationChangesDoesNotLeavePartiallyImportedFiles() {
        val root = tmp.newFolder()
        val output = WorkspaceFolderImport.workspaceDestination(root.toPath(), "", "sprites")
        assertThrows(IllegalStateException::class.java) {
            WorkspaceFolderImport.copyTree("root", output,
                children = { _, visit -> visit(WorkspaceFolderImport.Row("new", "new.png", false)) },
                beforePublish = { error("Destination no longer approved") },
                open = { byteArrayOf(1, 2, 3).inputStream() })
        }
        assertFalse(output.toFile().exists())
        assertTrue(root.listFiles()!!.isEmpty())
    }
}
