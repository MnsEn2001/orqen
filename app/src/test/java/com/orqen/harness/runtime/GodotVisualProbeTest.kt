package com.orqen.harness.runtime

import java.io.File
import java.lang.IllegalStateException
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GodotVisualProbeTest {
    @get:Rule val temp = TemporaryFolder()
    private val key = "a".repeat(64)
    private val nonce = "633f8e32-2e2d-4a42-bad9-65470ccda013"

    @Test fun addsOnlyOneDisposableAutoloadAndKeepsExistingSceneSettings() {
        val source = "[application]\nrun/main_scene=\"res://Menu.tscn\"\n\n[autoload]\nGameRules=\"*res://rules.gd\"\n\n[rendering]\n"
        val output = GodotVisualProbe.withAutoload(source)
        assertEquals(source, output.replace("OrqenVisualProbeV1=\"*res://__orqen_visual_probe.gd\"\n", ""))
        assertTrue(output.indexOf("GameRules=") < output.indexOf("OrqenVisualProbeV1="))
        assertTrue(output.indexOf("OrqenVisualProbeV1=") < output.indexOf("[rendering]"))
        assertTrue(GodotVisualProbe.withAutoload("[application]\n").contains("[autoload]"))
        assertThrows(IllegalStateException::class.java) { GodotVisualProbe.withAutoload(output) }
    }

    @Test fun stageWritesFixedProbeWithoutModifyingTheOriginalProject() {
        val template = "const OUTPUT = @ORQEN_OUTPUT@\nconst NONCE = @ORQEN_NONCE@"
        val original = temp.newFile("project.godot").apply { writeText("[application]\n") }
        val copy = temp.newFolder("disposable")
        original.copyTo(File(copy, original.name))
        val output = temp.newFolder("preview")
        GodotVisualProbe.addProbe(copy, output, key, nonce, template)
        assertEquals("[application]\n", original.readText())
        assertTrue(File(copy, "project.godot").readText().contains("OrqenVisualProbeV1="))
        assertTrue(File(copy, "__orqen_visual_probe.gd").readText().contains(JSONObject.quote(output.canonicalPath)))
        assertTrue(File(output, GodotVisualProbe.LAUNCH_MARKER).readText().contains(nonce))
    }

    @Test fun noSuccessFromMissingForeignOrUnfinishedReport() {
        val output = temp.newFolder()
        File(output, GodotVisualProbe.LAUNCH_MARKER).writeText(JSONObject().put("key", key).put("nonce", nonce).toString())
        val result = File(output, "visual-report.json")
        result.writeText(JSONObject().put("nonce", nonce).put("button", "ambiguous").put("scene_changed", true).toString())
        assertNull(GodotVisualProbe.read(output, key))
        File(output, "visual.done").writeText(nonce)
        assertNull(GodotVisualProbe.read(output, "b".repeat(64)))
        val verified = requireNotNull(GodotVisualProbe.read(output, key))
        assertEquals(GodotVisualProbe.Interaction.AMBIGUOUS, verified.interaction)
        assertFalse(verified.sceneChanged)
        assertNull(verified.before)
        assertNull(verified.after)
        result.writeText(JSONObject().put("nonce", "different").toString())
        assertNull(GodotVisualProbe.read(output, key))
    }
}
