package com.orqen.harness.runtime

import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.ProviderProtocol
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedProjectToolsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun createReadExactEditAndDeleteAreSeparateOperations() {
        val root = folder.root
        val tools = ManagedProjectTools(root.toPath())
        val file = root.resolve("src/Main.kt")
        val original = "fun main() = println(\"old\")\n"
        val arguments = JSONObject().put("path", "src/Main.kt")
        val new = tools.prepare("write_file", JSONObject(arguments.toString()).put("content", original))
        assertFalse(new.alwaysAsk)
        assertFalse(file.exists())
        new.perform()
        assertEquals(original, tools.prepare("read_file", arguments).perform())
        val edit = tools.prepare("edit_file", JSONObject(arguments.toString())
            .put("old_text", "old").put("new_text", "new"))
        assertFalse(edit.alwaysAsk)
        edit.perform()
        assertTrue(file.readText().contains("new"))
        val destruction = tools.prepare("delete_file", JSONObject(arguments.toString()).put("reason", "Remove obsolete file"))
        assertTrue(destruction.alwaysAsk)
        assertEquals(PermissionCategory.FILE_DELETE, destruction.category)
        assertTrue(file.exists())
        file.appendText("// changed by user")
        assertThrows(IllegalArgumentException::class.java) { destruction.perform() }
        assertTrue(file.exists())
    }

    @Test fun filePersistenceLeavesOlderSuccessfulFilesInPlaceAndDoesNotClobberOwnerEdits() {
        val root = folder.newFolder()
        val tools = ManagedProjectTools(root.toPath())
        fun write(path: String, content: String) = tools.prepare("write_file",
            JSONObject().put("path", path).put("content", content))
        val first = write("src/first.txt", "บันทึกทันที")
        first.perform()
        assertEquals(first.fileEffect?.after, tools.fingerprintPath("src/first.txt"))
        val second = write("src/second.txt", "agent")
        root.resolve("src/second.txt").writeText("owner created after planning")
        assertThrows(IllegalArgumentException::class.java) { second.perform() }
        assertEquals("owner created after planning", root.resolve("src/second.txt").readText())
        assertEquals("บันทึกทันที", root.resolve("src/first.txt").readText())
        assertFalse(root.resolve("src").listFiles()!!.any { it.name.startsWith(".orqen-pending-") })
    }

    @Test fun verifiedReplacementPreservesExistingExecutableModeWhenSupported() {
        val root = folder.newFolder()
        val tools = ManagedProjectTools(root.toPath())
        val file = root.resolve("run.sh").apply { writeText("echo old") }
        org.junit.Assume.assumeTrue(java.nio.file.Files.getFileStore(file.toPath()).supportsFileAttributeView("posix"))
        assertTrue(file.setExecutable(true, true))
        val edit = tools.prepare("edit_file", JSONObject().put("path", file.name)
            .put("old_text", "old").put("new_text", "new")
            .put("reason", "Verify an explicitly approved executable script edit"))
        assertTrue(edit.alwaysAsk)
        edit.perform()
        assertTrue(file.canExecute())
        assertEquals("echo new", file.readText())
        assertEquals(edit.fileEffect?.after, tools.fingerprintPath(file.name))
    }

    @Test fun refusesProtectedEscapesAndFullOverwritesCanNeverBeAutomatic() {
        val root = folder.newFolder("scope")
        val tools = ManagedProjectTools(root.toPath())
        val target = root.resolve("Main.kt").apply { writeText("User's existing work") }
        val secret = folder.newFile("private").apply { writeText("not for sharing") }
        java.nio.file.Files.createSymbolicLink(root.resolve("alias").toPath(), secret.toPath())
        for (path in listOf("../private", ".git/config", ".env", "/sdcard/file", "alias", "keys/release.jks")) {
            assertThrows(path, IllegalArgumentException::class.java) {
                tools.prepare("read_file", JSONObject().put("path", path))
            }
        }
        val overwrite = tools.prepare("write_file", JSONObject().put("path", "Main.kt")
            .put("content", "Entirely different work").put("reason", "Replace file"))
        assertTrue(overwrite.alwaysAsk)
        assertEquals("User's existing work", target.readText())
    }

    @Test fun cssLayoutEditsDoNotRequireApprovalEvenWhenToolSendsTheWholeFile() {
        val root = folder.newFolder("front-end")
        val tools = ManagedProjectTools(root.toPath())
        val css = root.resolve("styles.css")
        val tail = (0..22).joinToString("\n") { i -> ".card-$i { padding: ${i + 4}px; }" }
        val oldRules = ".shop { display: block; }\n$tail\n.cart { width: 100%; }"
        css.writeText(oldRules)
        val newRules = oldRules.replace("display: block;", "display: grid; grid-template-columns: 1fr 320px;")
            .replace(".cart { width: 100%; }", ".cart { position: sticky; top: 8px; }")
        val action = tools.prepare("write_file", JSONObject().put("path", css.name).put("content", newRules))
        assertFalse(action.alwaysAsk)
        assertEquals(PermissionCategory.FILE_WRITE, action.category)
        action.perform()
        assertEquals(newRules, css.readText())
        val wipe = tools.prepare("edit_file", JSONObject().put("path", css.name).put("old_text", newRules)
            .put("new_text", " ").put("reason", "Remove styles"))
        assertTrue(wipe.alwaysAsk)
    }

    @Test fun longExactExcerptIsNotARiskyEditWhenActualChangeIsSmall() {
        val root = folder.newFolder("long")
        val tools = ManagedProjectTools(root.toPath())
        val css = root.resolve("styles.css")
        val before = (0..80).joinToString("\n") { i -> ".item-$i { margin: ${i + 2}px; }" }
        css.writeText(before)
        val after = before.replace("margin: 20px;", "margin: 10px;")
        val action = tools.prepare("edit_file", JSONObject().put("path", css.name)
            .put("old_text", before).put("new_text", after))
        assertFalse(action.alwaysAsk)
        action.perform()
        assertEquals(after, css.readText())
        val build = root.resolve("build.gradle.kts").apply { writeText("plugins { id(\"sample.plugin\") }") }
        val change = tools.prepare("edit_file", JSONObject().put("path", build.name)
            .put("old_text", "sample.plugin").put("new_text", "other.plugin").put("reason", "Change build"))
        assertTrue(change.alwaysAsk)
    }

    @Test fun projectInspectionReturnsNestedSourceWithoutSecretsOrSymlinks() {
        val root = folder.newFolder("inspect")
        root.resolve("app/src/main/Main.kt").apply { parentFile.mkdirs(); writeText("fun main() {}") }
        root.resolve(".env").writeText("not visible")
        root.resolve("app/release.keystore").writeText("not visible")
        java.nio.file.Files.createSymbolicLink(root.resolve("dup").toPath(), root.resolve("app").toPath())
        val tool = ManagedProjectTools(root.toPath()).prepare("inspect_project", JSONObject().put("path", "."))
        assertEquals(PermissionCategory.FILE_READ, tool.category)
        assertEquals("app/src/main/Main.kt", tool.perform())
    }

    @Test fun syntaxCheckPassesOnlySourceBytesToFixedParser() {
        val root = folder.root
        val script = "require('node:fs').rmSync('.', { recursive: true });"
        val path = "src/\$(id);sample.cjs"
        root.resolve(path).apply { parentFile.mkdirs(); writeText(script) }
        val tools = ManagedProjectTools(root.toPath()) { plan, source ->
            assertEquals(listOf("/usr/local/bin/node", "--check", "/workspace/check.cjs"), plan.command)
            assertEquals(script, source.decodeToString())
            "parsed"
        }
        val action = tools.prepare("check_syntax", JSONObject().put("path", path))
        assertEquals(PermissionCategory.FILE_READ, action.category)
        assertEquals("parsed", action.perform())
        assertThrows(IllegalArgumentException::class.java) {
            tools.prepare("check_syntax", JSONObject().put("path", "gradlew"))
        }
    }

    @Test fun importedJsonCopiesExactlyWithoutModelRoundTripOrOverwrite() {
        val root = folder.newFolder("import-copy")
        val source = root.resolve(".ai/kit/maps.json").apply {
            parentFile.mkdirs()
            writeText("[" + (1..4000).joinToString(",") { "{\"id\":$it}" } + "]")
        }
        val tools = ManagedProjectTools(root.toPath())
        val args = JSONObject().put("source", ".ai/kit/maps.json").put("path", "data/maps.json")
        val action = tools.prepare("copy_file", args)
        assertTrue(action.changesBytesOnSuccess)
        assertTrue(action.perform().contains("SHA-256"))
        val dest = root.resolve("data/maps.json")
        assertArrayEquals(source.readBytes(), dest.readBytes())
        val same = tools.prepare("copy_file", args)
        assertFalse(same.changesBytesOnSuccess)
        assertTrue(same.perform().contains("already matches"))
        dest.writeText("[1]")
        val replacement = tools.prepare("copy_file", args)
        assertTrue(replacement.alwaysAsk)
        assertFalse(replacement.rememberProjectEdit)
        assertEquals("[1]", dest.readText())
        replacement.perform() // runtime must first receive one-time permission
        assertArrayEquals(source.readBytes(), dest.readBytes())
        assertThrows(IllegalArgumentException::class.java) {
            tools.prepare("copy_file", JSONObject().put("source", ".ai/../maps.json").put("path", "data/new.json"))
        }
    }

    @Test fun exactGodotEditMayBeRememberedButWipeAndDeleteMayNot() {
        val root = folder.newFolder("godot-edit")
        val file = root.resolve("Player.gd").apply { writeText("extends Node2D\nvar speed = 120\nfunc _ready():\n    pass\n") }
        val tools = ManagedProjectTools(root.toPath())
        val patch = tools.prepare("edit_file", JSONObject().put("path", file.name).put("old_text", "120").put("new_text", "180"))
        assertTrue(patch.rememberProjectEdit)
        val whole = file.readText()
        val wholeRewrite = tools.prepare("edit_file", JSONObject().put("path", file.name)
            .put("old_text", whole).put("new_text", whole.replace("120", "180")))
        assertFalse(wholeRewrite.rememberProjectEdit)
        val projectConfig = root.resolve("project.godot").apply { writeText("config_version=5\n[application]\nconfig/name=\"Fixture\"\n") }
        val configEdit = tools.prepare("edit_file", JSONObject().put("path", projectConfig.name).put("old_text", "Fixture").put("new_text", "Changed").put("reason", "change config"))
        assertFalse(configEdit.rememberProjectEdit)
        val wipe = tools.prepare("edit_file", JSONObject().put("path", file.name).put("old_text", file.readText()).put("new_text", " ").put("reason", "replace"))
        assertFalse(wipe.rememberProjectEdit)
        val delete = tools.prepare("delete_file", JSONObject().put("path", file.name).put("reason", "remove"))
        assertFalse(delete.rememberProjectEdit)
        assertTrue(delete.alwaysAsk)
        val scope = RememberedApproval("project", PermissionCategory.FILE_WRITE, PermissionPolicy.MANAGED_PROJECT_EDIT_SCOPE)
        val policy = PermissionPolicy(PermissionMode.CONFIRM_ALL, listOf(scope))
        assertTrue(policy.hasManagedProjectEditApproval("project"))
        assertFalse(policy.hasManagedProjectEditApproval("other"))
        assertTrue(policy.decide(PermissionRequest(PermissionCategory.FILE_DELETE, "project")) is PermissionDecision.Ask)
    }

    @Test fun routePreservesProviderModelAndProtocol() {
        val deepSeek = ManagedDshRoute.from(ProviderProfile(ProviderKind.DEEPSEEK, model = "deepseek-v4-flash"))!!
        assertEquals("https://api.deepseek.com", deepSeek.baseUrl)
        assertEquals("deepseek-v4-flash", deepSeek.model)
        val go = ManagedDshRoute.from(ProviderProfile(ProviderKind.OPENCODE_GO))!!
        assertEquals("https://opencode.ai/inference/go/openai/v1", go.baseUrl)
        assertEquals("deepseek-v4.1-flash", go.model)
        val responses = ManagedDshRoute.from(ProviderProfile(ProviderKind.CUSTOM, "https://example.org", "my-model",
            dshApi = "openai-responses"))!!
        assertEquals(ProviderProtocol.OPENAI_RESPONSES, responses.protocol)
        assertEquals("my-model", responses.model)
        val anthropic = ManagedDshRoute.from(ProviderProfile(ProviderKind.CUSTOM, "https://example.org", "claude-any",
            dshApi = "anthropic-messages"))!!
        assertEquals(ProviderProtocol.ANTHROPIC_GATEWAY, anthropic.protocol)
        assertNull(ManagedDshRoute.from(ProviderProfile(ProviderKind.CLAUDE, model = "login")))
    }
}
