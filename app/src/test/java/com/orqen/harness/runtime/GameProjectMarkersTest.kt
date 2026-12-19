package com.orqen.harness.runtime

import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GameProjectMarkersTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun generatedGamesHaveDistinctEngineEvidenceAndTheWebGameHasAnActualPreviewEntry() {
        val godot = temporary.newFolder()
        val web = temporary.newFolder()
        GameProjectStarter.create(godot, "Godot game", godot = true)
        GameProjectStarter.create(web, "Browser game", godot = false)
        assertEquals(GameProjectProfile.GODOT, GameProjectMarkers.detect(godot))
        assertEquals(GameProjectProfile.WEB, GameProjectMarkers.detect(web))
        assertEquals("index.html", com.orqen.harness.browser.DevServerManager.findStaticEntryHtml(web))
        assertFalse(GameProjectMarkers.hasGodotEntry(web))
        assertTrue(GameProjectMarkers.hasGodotEntry(godot))
        assertNull(com.orqen.harness.cloud.AndroidWorkflowTemplate.detect(godot))
    }

    @Test fun importedGodotIsDetectedButSampleKitsAndSymlinksCannotOverrideProjectType() {
        val project = temporary.newFolder()
        val packageRoot = project.resolve(".ai/example").apply { mkdirs() }
        packageRoot.resolve("project.godot").writeText("Example only")
        val outside = temporary.newFile().apply { writeText("External") }
        Files.createSymbolicLink(project.resolve("project.godot").toPath(), outside.toPath())
        assertNull(GameProjectMarkers.detect(project))
        assertFalse(GameProjectMarkers.hasGodotEntry(project))
        val wrapped = project.resolve("actual").apply { mkdirs() }
        wrapped.resolve("project.godot").writeText("config_version=5")
        assertEquals(GameProjectProfile.GODOT, GameProjectMarkers.detect(project))
        assertFalse(GameProjectMarkers.hasGodotEntry(project))
    }

    @Test fun nativeEngineMetadataIsNotAWebOrGradleBuildPlan() {
        val unity = temporary.newFolder()
        unity.resolve("Assets").mkdir()
        unity.resolve("ProjectSettings/ProjectVersion.txt").apply {
            parentFile!!.mkdirs()
            writeText("m_EditorVersion: 6000.0.1f1")
        }
        assertEquals(GameProjectProfile.UNITY, GameProjectMarkers.detect(unity))
        assertTrue(GameProjectMarkers.detect(unity)!!.guidance().contains("real Unity toolchain"))
    }
}
