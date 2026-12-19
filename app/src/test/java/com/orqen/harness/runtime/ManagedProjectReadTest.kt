package com.orqen.harness.runtime

import java.nio.file.Files
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedProjectReadTest {
    @get:Rule val folder = TemporaryFolder()

    private fun path(path: String) = JSONObject().put("path", path)

    @Test fun permittedHiddenProjectFilesAreReadOnlyAndHiddenSecretsStayHidden() {
        val root = folder.root
        root.resolve(".ai/guide.md").apply { parentFile.mkdirs(); writeText("Road map") }
        root.resolve(".github/workflows/android.yml").apply { parentFile.mkdirs(); writeText("name: build") }
        root.resolve(".ai/.env").writeText("secret")
        root.resolve(".github/service-account.json").writeText("secret")
        root.resolve(".git/config").apply { parentFile.mkdirs(); writeText("secret") }
        root.resolve(".orqen/state.json").apply { parentFile.mkdirs(); writeText("secret") }
        val other = folder.newFile("outside")
        Files.createSymbolicLink(root.resolve(".ai/alias").toPath(), other.toPath())
        val tool = ManagedProjectTools(root.toPath())
        val map = tool.prepare("inspect_project", path(".")).perform()
        assertTrue(".ai/guide.md" in map)
        assertTrue(".github/workflows/android.yml" in map)
        assertFalse(listOf(".env", "service-account", ".git/config", ".orqen", "alias").any { it in map })
        assertEquals("Road map", tool.prepare("read_file", path(".ai/guide.md")).perform())
        assertThrows(IllegalArgumentException::class.java) { tool.prepare("read_file", path(".ai/alias")) }
        assertThrows(IllegalArgumentException::class.java) {
            tool.prepare("write_file", path(".ai/guide.md").put("content", "not allowed"))
        }
        for (blocked in listOf(".ai/.env", ".github/service-account.json", ".git/config", ".orqen/state.json", "../outside")) {
            assertThrows(IllegalArgumentException::class.java) { tool.prepare("read_file", path(blocked)) }
        }
    }

    @Test fun nestedProjectSeesFreshManualUploadsInItsOwnImportArea() {
        val base = folder.newFolder("project")
        val root = base.resolve("game").apply { mkdir() }
        base.resolve("sibling.txt").writeText("outside selected workspace")
        val fresh = base.resolve(".ai/new kit/Player.gd")
        fresh.parentFile.mkdirs()
        val tools = ManagedProjectTools(root.toPath(), projectBase = base.toPath())
        fresh.writeText("extends Node2D")
        assertTrue(".ai/" in tools.prepare("list_files", path(".")).perform())
        assertTrue(".ai/new kit/Player.gd" in tools.prepare("inspect_project", path(".")).perform())
        assertEquals("extends Node2D", tools.prepare("read_file", path(".ai/new kit/Player.gd")).perform())
        fresh.writeText("extends CharacterBody2D")
        assertEquals("extends CharacterBody2D", tools.prepare("read_file", path(".ai/new kit/Player.gd")).perform())
        assertThrows(Exception::class.java) { tools.prepare("read_file", path("sibling.txt")).perform() }
        base.resolve(".ai/.env").writeText("secret")
        assertThrows(IllegalArgumentException::class.java) { tools.prepare("read_file", path(".ai/.env")) }
        assertThrows(IllegalArgumentException::class.java) { tools.prepare("write_file", path(".ai/new kit/Player.gd").put("content", "no")) }
    }

    @Test fun binaryMetadataAndBoundedUtf8ExcerptDoNotReturnUnrequestedBytes() {
        val root = folder.root
        root.resolve("large.txt").writeText((1..5000).joinToString("\n") { "บรรทัดที่ $it " + "x".repeat(35) })
        root.resolve("image.png").writeBytes(byteArrayOf(0, 1, 2, 3))
        val tools = ManagedProjectTools(root.toPath())
        val large = JSONObject(tools.prepare("read_file", path("large.txt")).perform())
        assertEquals("large", large.getString("kind"))
        val excerpt = JSONObject(tools.prepare("read_file", path("large.txt").put("start_line", 1000).put("end_line", 1002)).perform())
        assertEquals(1000, excerpt.getInt("start_line"))
        assertEquals(1002, excerpt.getInt("end_line"))
        assertTrue(excerpt.getString("content").contains("บรรทัดที่ 1001"))
        assertFalse(excerpt.getString("content").contains("บรรทัดที่ 1003"))
        val image = JSONObject(tools.prepare("read_file", path("image.png")).perform())
        assertEquals("binary", image.getString("kind"))
        assertEquals(4L, image.getLong("size_bytes"))
        assertFalse(image.has("content"))
        for (bad in listOf(0, 2.5, 201, "2")) {
            assertThrows(IllegalArgumentException::class.java) {
                tools.prepare("read_file", path("large.txt").put("end_line", bad))
            }
        }
    }

    @Test fun literalCredentialsInOtherwiseVisibleSourceAreNotReturned() {
        val root = folder.root
        root.resolve("settings.js").writeText("const apiKey = 'ghp_12345678901234567890';")
        root.resolve("notes.txt").writeText("-----BEGIN PRIVATE KEY-----\naGVsbG8td29ybGQ=\n-----END PRIVATE KEY-----")
        val tools = ManagedProjectTools(root.toPath())
        assertThrows(IllegalArgumentException::class.java) { tools.prepare("read_file", path("settings.js")).perform() }
        assertThrows(IllegalArgumentException::class.java) {
            tools.prepare("read_file", path("notes.txt").put("start_line", 2).put("end_line", 2)).perform()
        }
    }
}
