package com.orqen.harness.runtime

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceFolderArchiveTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun archivesSelectedUnexpandedSubtreeAndRetainsEmptyFolders() {
        val root = temporary.newFolder()
        root.make("selected/nested/main.kt", "source")
        root.resolve("selected/empty").mkdirs()
        root.make("unselected.txt", "other")
        assertEquals(mapOf("selected/" to "", "selected/nested/" to "", "selected/nested/main.kt" to "source",
            "selected/empty/" to ""), archive(root, "selected"))
    }

    @Test fun skipsSecretsPrivateStateAndLinksIncludingOutsideDirectory() {
        val root = temporary.newFolder()
        val outside = temporary.newFolder()
        val target = outside.make("private.txt", "outside")
        root.make("selected/file.txt", "safe")
        root.make("selected/.env.local", "credential")
        root.make("selected/serviceAccountCredentials.json", "credential")
        root.make("selected/upload-keystore.jks", "credential")
        root.make("selected/.git/config", "credential")
        root.make("selected/.orqen/state/run.json", "credential")
        root.make("selected/.orqen/plan/overview.md", "plan")
        Files.createSymbolicLink(root.resolve("selected/outside.txt").toPath(), target.toPath())
        Files.createSymbolicLink(root.resolve("selected/outside-dir").toPath(), outside.toPath())
        val zipped = archive(root, "selected")
        assertEquals("safe", zipped["selected/file.txt"])
        assertEquals("plan", zipped["selected/.orqen/plan/overview.md"])
        assertTrue(zipped.values.none { it == "credential" || it == "outside" })
        assertTrue(zipped.keys.none { "outside" in it || "/state" in it || "/.git" in it })
    }

    @Test fun rejectsRootTraversalAndTopLevelSymlink() {
        val root = temporary.newFolder()
        val outside = temporary.newFolder()
        Files.createSymbolicLink(root.resolve("link").toPath(), outside.toPath())
        for (path in listOf("", ".", "../", "link", "link/child", "/absolute", "C:outside", "\\outside")) {
            assertTrue(path, runCatching { archive(root, path) }.isFailure)
        }
    }

    @Test fun deletingFolderDeletesOnlyItsLinkNotTheLinkedDirectory() {
        val root = temporary.newFolder()
        val outside = temporary.newFolder()
        val preserved = outside.make("keep.txt", "outside")
        root.make("selected/delete.txt", "selected")
        Files.createSymbolicLink(root.resolve("selected/link").toPath(), outside.toPath())
        WorkspaceFolderArchive.deleteEntry(root.toPath(), "selected")
        assertFalse(root.resolve("selected").exists())
        assertEquals("outside", preserved.readText())
    }

    private fun File.make(path: String, content: String) = resolve(path).apply {
        parentFile.mkdirs()
        writeText(content)
    }

    private fun archive(root: File, path: String): Map<String, String> {
        val output = ByteArrayOutputStream()
        WorkspaceFolderArchive.archive(root.toPath(), path, output)
        return buildMap {
            ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    put(entry.name, zip.readBytes().decodeToString())
                }
            }
        }
    }
}
