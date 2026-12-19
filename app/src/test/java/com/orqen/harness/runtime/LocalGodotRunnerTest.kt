package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LocalGodotRunnerTest {
    @Test fun stagingSkipsCredentialsAndLinksAndDetectsChanges() {
        val source = Files.createTempDirectory("godot-source").toFile()
        val stage = Files.createTempDirectory("godot-stage").toFile()
        try {
            File(source, "project.godot").writeText("project")
            File(source, "main.gd").writeText("first")
            File(source, ".git").mkdir()
            File(source, ".git/config").writeText("private")
            File(source, ".env").writeText("private")
            File(source, ".ssh").mkdir()
            File(source, ".ssh/config").writeText("private")
            File(source, "tokens.json").writeText("private")
            File(source, "addon.gdextension").writeText("native")
            Files.createSymbolicLink(File(source, "outside").toPath(), File(source, ".env").toPath())
            val original = LocalGodotRunner.snapshot(source, stage)
            assertEquals(64, original.length)
            assertEquals(original, LocalGodotRunner.snapshot(source))
            assertFalse(File(stage, ".git").exists())
            assertFalse(File(stage, ".env").exists())
            assertFalse(File(stage, "outside").exists())
            assertFalse(File(stage, ".ssh").exists())
            assertFalse(File(stage, "tokens.json").exists())
            assertFalse(File(stage, "addon.gdextension").exists())
            assertEquals("first", File(stage, "main.gd").readText())
            File(source, "main.gd").writeText("second")
            assertNotEquals(original, LocalGodotRunner.snapshot(source))
        } finally { source.deleteRecursively(); stage.deleteRecursively() }
    }
    @Test fun stagingRefusesOutputInsideSource() {
        val root = Files.createTempDirectory("godot-parent").toFile()
        try {
            val nested = File(root, "nested").apply { mkdir() }
            assertThrows(IllegalArgumentException::class.java) {
                LocalGodotRunner.snapshot(root, nested)
            }
        } finally { root.deleteRecursively() }
    }

    @Test fun previewLogsReadBoundedTailAndRefuseSymlinks() {
        val directory = Files.createTempDirectory("godot-log").toFile()
        try {
            val log = File(directory, "runtime.log")
            log.writeText("not in tail\n" + "x".repeat(110_000) + "\nlast line")
            val link = File(directory, "linked.log")
            Files.createSymbolicLink(link.toPath(), log.toPath())
            val tail = LocalGodotRunner.readPreviewLog(log)!!
            assertTrue(tail.length <= 6000)
            assertTrue(tail.endsWith("last line"))
            assertFalse(tail.contains("not in tail"))
            assertNull(LocalGodotRunner.readPreviewLog(link))
        } finally { directory.deleteRecursively() }
    }
    @Test fun disposalNeverFollowsLinksOutOfThePreview() {
        val workspace = Files.createTempDirectory("godot-disposal").toFile()
        val preview = File(workspace, "preview").apply { mkdir() }
        val userFiles = File(workspace, "user").apply { mkdir() }
        val saved = File(userFiles, "save.json").apply { writeText("keep") }
        try {
            Files.createSymbolicLink(File(preview, "link").toPath(), userFiles.toPath())
            LocalGodotRunner.deleteDisposableTree(preview)
            assertFalse(preview.exists())
            assertEquals("keep", saved.readText())
        } finally { workspace.deleteRecursively() }
    }

    @Test fun existingInstallNeedsFontLibraryConfigAndDefaultFont() {
        val root = Files.createTempDirectory("godot-font-root").toFile()
        try {
            assertFalse(LocalGodotRunner.hasFontSupport(root))
            listOf("usr/lib/aarch64-linux-gnu/libfontconfig.so.1", "etc/fonts/fonts.conf").forEach {
                File(root, it).apply { parentFile!!.mkdirs(); writeText("fixture") }
                assertFalse(LocalGodotRunner.hasFontSupport(root))
            }
            File(root, "usr/share/fonts/truetype/dejavu/DejaVuSans.ttf").apply {
                parentFile!!.mkdirs(); writeText("fixture")
            }
            assertTrue(LocalGodotRunner.hasFontSupport(root))
        } finally { root.deleteRecursively() }
    }

    @Test fun missingFontLibraryIsAnExternalDependencyEvenAfterEngineBanner() {
        val result = LocalGodotRunner.localFailure(java.nio.file.Paths.get("."), "Godot asset import", """
            libfontconfig.so.1: cannot open shared object file: No such file or directory
            Godot Engine v4.7.2.stable.official.ed1daf0bf
            ERROR: Unable to load fontconfig, system font support is disabled.
        """.trimIndent(), engineStarted = true)
        assertEquals(GodotRuntimeEvidence.RUNTIME_NOT_VERIFIED, result.runtime)
        assertEquals(GodotExternalDependency.LOCAL_ENGINE, result.waitFor)
        assertTrue(result.detail.contains("install or repair"))
    }

    @Test fun gameParseErrorRemainsAnActionableScriptFailure() {
        val root = Files.createTempDirectory("godot-parse").toFile()
        try {
            File(root, "main.gd").writeText("extends Node")
            val result = LocalGodotRunner.localFailure(root.toPath(), "Godot main scene", """
                SCRIPT ERROR: Parse Error: Cannot infer the type of x.
                   at: GDScript::reload (res://main.gd:19)
            """.trimIndent(), engineStarted = true)
            assertEquals(GodotRuntimeEvidence.RUNTIME_TEST_FAILED, result.runtime)
            assertNull(result.waitFor)
            assertTrue(result.detail.contains("main.gd:19"))
        } finally { root.deleteRecursively() }
    }
}
