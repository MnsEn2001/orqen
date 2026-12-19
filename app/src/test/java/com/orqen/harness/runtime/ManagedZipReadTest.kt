package com.orqen.harness.runtime

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ManagedZipReadTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun readsActualPatchWithoutExtractingAndBlocksSensitiveMembers() {
        val root = temp.newFolder("project")
        val archive = root.resolve(".ai/chat-attachments/room/fix.zip").apply { parentFile.mkdirs() }
        zip(archive, mapOf(
            "patches/kyzer-headless.patch" to "-var tween := label.create_tween()\n+var tween: Tween = label.create_tween()\n",
            "../outside.patch" to "blocked",
            ".env.txt" to "blocked",
            "assets/key.pem" to "blocked",
            "oversized.txt" to "a".repeat(100_000),
            "notes.txt" to "password = \"not-a-real-password\"",
        ))
        val workspace = root.resolve("game").apply { mkdir() }
        val tools = ManagedProjectTools(workspace.toPath(), root.toPath())
        val args = JSONObject().put("path", archive.relativeTo(root).invariantSeparatorsPath)
        val listed = JSONObject(tools.prepare("read_zip", args).perform()).getJSONArray("entries").toString()
        assertTrue(listed.contains("kyzer-headless.patch"))
        assertFalse(listed.contains("outside.patch"))
        assertFalse(listed.contains("key.pem"))
        assertFalse(listed.contains("oversized.txt"))
        val read = tools.prepare("read_zip", args.put("entry", "patches/kyzer-headless.patch"))
        assertEquals(PermissionCategory.FILE_READ, read.category)
        assertTrue(read.perform().contains("var tween: Tween"))
        assertFalse(read.changesBytesOnSuccess)
        assertFalse(root.resolve("patches").exists())
        assertFalse(workspace.resolve("patches").exists())
        for (name in listOf("notes.txt", "../outside.patch", "assets/key.pem", ".env.txt", "oversized.txt")) {
            assertTrue(runCatching { tools.prepare("read_zip", args.put("entry", name)).perform() }.isFailure)
        }
    }

    @Test fun refusesArchiveSymlink() {
        val root = temp.newFolder("isolated")
        val outside = temp.newFile("other.zip")
        zip(outside, mapOf("note.txt" to "not accessible"))
        Files.createSymbolicLink(root.resolve("link.zip").toPath(), outside.toPath())
        val tools = ManagedProjectTools(root.toPath())
        assertTrue(runCatching { tools.prepare("read_zip", JSONObject().put("path", "link.zip")).perform() }.isFailure)
    }

    private fun zip(file: File, entries: Map<String, String>) = ZipOutputStream(file.outputStream()).use { out ->
        for ((name, text) in entries) {
            out.putNextEntry(ZipEntry(name))
            out.write(text.encodeToByteArray())
            out.closeEntry()
        }
    }
}
