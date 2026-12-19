package com.orqen.harness.runtime

import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GameProjectStarterTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun webGameHasOfflineEntryAndEscapesDisplayName() {
        val root = folder.newFolder()
        GameProjectStarter.create(root, "<b>Star & Moon</b>", godot = false)
        assertEquals(setOf("index.html", "game.js", "orqen-game.json"), root.list()!!.toSet())
        val page = root.resolve("index.html").readText()
        assertTrue(page.contains("&lt;b&gt;Star &amp; Moon&lt;/b&gt;"))
        assertTrue(page.contains("""src="game.js""""))
        assertFalse(page.contains("https://"))
        assertTrue(root.resolve("orqen-game.json").readText().contains("orqen-web-game"))
        val game = root.resolve("game.js").readText()
        assertTrue(game.contains("pointerdown"))
        assertTrue(game.contains("keydown"))
        assertTrue(game.contains("score++"))
    }

    @Test fun existingWorkspaceAndSymlinkAreNotOverwritten() {
        val existing = folder.newFolder("existing")
        val index = existing.resolve("index.html").apply { writeText("owner's page") }
        val problem = runCatching { GameProjectStarter.create(existing, "Other", godot = true) }
        assertTrue(problem.isFailure)
        assertEquals("owner's page", index.readText())
        assertEquals(setOf("index.html"), existing.list()!!.toSet())

        val empty = folder.newFolder("empty")
        val link = File(folder.root, "linked")
        Files.createSymbolicLink(link.toPath(), empty.toPath())
        assertTrue(runCatching { GameProjectStarter.create(link, "Other", godot = false) }.isFailure)
        assertTrue(empty.list()!!.isEmpty())
    }

    @Test fun nativeAndroidPresetsSeparatePreviewFromPlayAndNeverBundleSigningKeys() {
        val root = folder.newFolder("godotAndroid")
        val appId = "dev.orqen.games.g0123456789"
        GameProjectStarter.create(root, "Star Sprint", true, appId)
        val preset = root.resolve("export_presets.cfg").readText()
        val (preview, play) = preset.split("[preset.1]", limit = 2)
        assertTrue(preview.contains("""package/unique_name="${appId}.preview""""))
        assertTrue(preview.contains("package/signed=true"))
        assertTrue(preview.contains("gradle_build/use_gradle_build=false"))
        assertTrue(play.contains("""package/unique_name="$appId""""))
        assertTrue(play.contains("""gradle_build/target_sdk="36""""))
        assertTrue(play.contains("gradle_build/export_format=1"))
        assertTrue(play.contains("architectures/arm64-v8a=true"))
        assertTrue(play.contains("package/signed=false"))
        assertTrue(preset.contains("*.keystore,*.p12"))
        assertTrue(root.resolve(".gitignore").readText().contains("*.keystore"))
        val ci = root.resolve(GodotAndroidStarter.WORKFLOW_PATH).readText()
        assertTrue(ci.contains("--export-debug"))
        assertTrue(ci.contains("--export-release"))
        assertTrue(ci.contains("persist-credentials: false"))
        assertTrue(ci.contains("sha256sum --check"))
        assertFalse(ci.contains("secrets."))
        assertFalse(root.resolve("app/build.gradle.kts").exists())
        assertEquals(GameProjectProfile.GODOT, GameProjectMarkers.detect(root))
    }

    @Test fun rejectsInvalidAndroidPackageWithoutWritingProjectFiles() {
        val root = folder.newFolder("invalid")
        assertTrue(runCatching { GameProjectStarter.create(root, "Star", true, "dev.game.\nwrong") }.isFailure)
        assertTrue(root.list()!!.isEmpty())
        assertTrue(runCatching { GameProjectStarter.create(root, "Star", false, "dev.game.good") }.isFailure)
        assertTrue(root.list()!!.isEmpty())
    }

    @Test fun godotStarterOpensMainSceneHeadlesslyWhenEngineIsAvailable() {
        val root = folder.newFolder("godot")
        GameProjectStarter.create(root, """Fox "Star"""", godot = true)
        val manifest = root.resolve("project.godot").readText()
        assertTrue(manifest.contains("""run/main_scene="res://main.tscn""""))
        assertTrue(manifest.contains("Fox \\\"Star\\\""))
        assertTrue(root.resolve("main.tscn").readText().contains("res://game.gd"))
        val script = root.resolve("game.gd").readText()
        assertTrue(script.contains("InputEventScreenTouch"))
        assertTrue(script.contains("Input.get_vector"))
        val binary = System.getenv("ORQEN_GODOT_BINARY")?.takeIf { it.isNotBlank() } ?: return
        val output = folder.newFile("godot.log")
        val cache = folder.newFolder("cache")
        val engine = ProcessBuilder(binary, "--headless", "--path", root.absolutePath, "--quit-after", "8")
            .redirectErrorStream(true).redirectOutput(output).apply {
                environment()["HOME"] = cache.absolutePath
                environment()["XDG_CONFIG_HOME"] = cache.absolutePath
                environment()["XDG_CACHE_HOME"] = cache.absolutePath
                environment()["XDG_DATA_HOME"] = cache.absolutePath
            }.start()
        try {
            assertTrue("Godot did not terminate", engine.waitFor(25, TimeUnit.SECONDS))
            val result = output.readText()
            assertEquals(result, 0, engine.exitValue())
            assertFalse(result, Regex("(?im)^\\s*(?:SCRIPT ERROR|ERROR:)|Parse Error").containsMatchIn(result))
        } finally { if (engine.isAlive) engine.destroyForcibly() }
    }
}
