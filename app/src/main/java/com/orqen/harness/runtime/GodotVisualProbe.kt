package com.orqen.harness.runtime

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.util.UUID

/** Result handoff for a separate disposable Android preview; never a headless pass. */
internal object GodotVisualProbe {
    private const val AUTOLOAD = "OrqenVisualProbeV1"
    private const val SCRIPT = "__orqen_visual_probe.gd"
    const val LAUNCH_MARKER = "visual-input.json"
    private const val REPORT = "visual-report.json"
    private const val DONE = "visual.done"
    private val HEX_KEY = Regex("[a-f0-9]{64}")
    private val ID = Regex("[0-9a-f-]{36}")

    enum class Interaction { NOT_FOUND, AMBIGUOUS, NO_RESPONSE, RESPONDED }
    data class Frame(val png: File, val width: Int, val height: Int, val dark: Boolean)
    data class Result(val before: Frame?, val after: Frame?, val interaction: Interaction, val sceneChanged: Boolean)

    fun addToStagedProject(context: Context, stage: File, output: File, key: String) {
        require(HEX_KEY.matches(key))
        val nonce = UUID.randomUUID().toString()
        val script = context.assets.open("godot/orqen_visual_probe.gd").bufferedReader().use { it.readText() }
        addProbe(stage, output, key, nonce, script)
    }

    internal fun addProbe(stage: File, output: File, key: String, nonce: String, template: String) {
        require(HEX_KEY.matches(key) && ID.matches(nonce) && output.isDirectory)
        val config = File(stage, "project.godot")
        val script = File(stage, SCRIPT)
        check(!script.exists()) { "The project already uses the reserved visual test filename." }
        val content = config.readText()
        val updated = withAutoload(content)
        script.writeText(template.replace("@ORQEN_OUTPUT@", JSONObject.quote(output.canonicalPath))
            .replace("@ORQEN_NONCE@", JSONObject.quote(nonce)))
        config.writeText(updated)
        File(output, LAUNCH_MARKER).writeText(JSONObject().put("key", key).put("nonce", nonce).toString())
    }

    internal fun withAutoload(config: String): String {
        val lines = config.lines().toMutableList()
        check(lines.none { it.trimStart().substringBefore('=').trim() == AUTOLOAD }) { "Visual test autoload name is in use." }
        val heading = lines.indexOfFirst { it.trim() == "[autoload]" }
        val entry = "$AUTOLOAD=\"*res://$SCRIPT\""
        if (heading < 0) return config.trimEnd() + "\n\n[autoload]\n\n$entry\n"
        val next = (heading + 1 until lines.size).firstOrNull {
            val trimmed = lines[it].trim()
            trimmed.startsWith('[') && trimmed.endsWith(']')
        } ?: lines.size
        lines.add(next, entry)
        return lines.joinToString("\n")
    }

    fun latest(context: Context, key: String): Result? {
        if (!HEX_KEY.matches(key)) return null
        return File(context.filesDir, "godot-previews").listFiles().orEmpty().asSequence()
            .filter { it.name.startsWith("preview-") && Files.isDirectory(it.toPath(), NOFOLLOW_LINKS) }
            .sortedByDescending { File(it, DONE).lastModified() }
            .mapNotNull { read(it, key) }.firstOrNull()
    }

    fun read(directory: File, key: String): Result? = runCatching {
        val launch = JSONObject(readText(File(directory, LAUNCH_MARKER), 512) ?: return null)
        val nonce = launch.getString("nonce")
        if (launch.getString("key") != key || !ID.matches(nonce) ||
            readText(File(directory, DONE), 60) != nonce) return null
        val report = JSONObject(readText(File(directory, REPORT), 4096) ?: return null)
        if (report.getString("nonce") != nonce) return null
        fun frame(field: String, name: String): Frame? {
            val row = report.optJSONObject(field) ?: return null
            val width = row.optInt("width")
            val height = row.optInt("height")
            val file = File(directory, name)
            if (width !in 1..16384 || height !in 1..16384 || row.opt("dark") !is Boolean ||
                !Files.isRegularFile(file.toPath(), NOFOLLOW_LINKS) || file.length() !in 32..6_000_000) return null
            return Frame(file, width, height, row.getBoolean("dark"))
        }
        val interaction = when (report.optString("button")) {
            "responded" -> Interaction.RESPONDED
            "no_response" -> Interaction.NO_RESPONSE
            "ambiguous" -> Interaction.AMBIGUOUS
            else -> Interaction.NOT_FOUND
        }
        Result(frame("before", "visual-before.png"), frame("after", "visual-after.png"), interaction,
            report.optBoolean("scene_changed") && interaction == Interaction.RESPONDED)
    }.getOrNull()

    private fun readText(file: File, limit: Int): String? {
        if (!Files.isRegularFile(file.toPath(), NOFOLLOW_LINKS) || file.length() !in 1..limit.toLong()) return null
        return Files.newInputStream(file.toPath(), NOFOLLOW_LINKS).use { input ->
            val bytes = ByteArray(limit + 1)
            var offset = 0
            while (offset < bytes.size) {
                val count = input.read(bytes, offset, bytes.size - offset)
                if (count <= 0) break
                offset += count
            }
            if (offset > limit) null else bytes.decodeToString(endIndex = offset)
        }
    }
}
