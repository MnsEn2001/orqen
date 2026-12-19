package com.orqen.harness.runtime

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.util.Locale

/** File evidence, not a license to launch executables found in imports. */
internal enum class GameProjectProfile {
    GODOT, GODOT_SOURCES, WEB, ANDROID_WEB, UNITY, UNREAL, GAMEMAKER,
    ;

    fun guidance(): String = when (this) {
        GODOT -> "This workspace has a Godot game. Keep project.godot, .tscn, .tres and existing scripts as the source of truth. " +
            "Do not replace it with an Android/Compose app or a web page unless the user requests a port. " +
            "Use the matching Godot version and verify the actual project or run a bounded headless smoke test if Godot is installed. " +
            "JSON parsing and compiling a Gradle wrapper are not Godot verification. If Godot is unavailable report that accurately. " +
            "Use the local Godot game panel for previews and smoke tests; use export_presets.cfg only when APK/AAB export is explicitly requested. Preserve the release package and keep the Play upload key separate from debug signing. An unsigned AAB is not ready to upload."
        GODOT_SOURCES -> "This workspace contains Godot scripts/scenes but may not yet have a Godot project manifest. " +
            "Check the user's target and supplied assets; for a requested Godot game build project.godot and a runnable main scene, preserving source. " +
            "Do not silently substitute an Android application. Use a real Godot check if the engine is available."
        WEB -> "This is a web game. Keep it playable in the browser and use its existing HTML entry point and engine. " +
            "Check desktop and touch controls where possible, test actual UI interactions when requested, and distinguish a syntax parse " +
            "from a real gameplay test. Do not launch an Android build unless an Android target actually exists and is requested."
        ANDROID_WEB -> "This game shares its browser files in game/ with the Android APK. Keep HTML, scripts and assets in that folder. " +
            "Preview game/index.html in the browser; build the Android app with its existing Gradle module when creating an APK. " +
            "Preserve the established application ID and signer. A browser check is not proof that an APK was built or installed."
        UNITY -> "Detected a Unity game. Preserve Unity scenes, assets, package settings and the engine version. " +
            "Do not claim a build or gameplay test unless it ran using the real Unity toolchain."
        UNREAL -> "Detected an Unreal game. Preserve the .uproject, assets and existing Unreal configuration. " +
            "Use the matching Unreal toolchain for builds; do not count another toolchain's result as verification."
        GAMEMAKER -> "Detected a GameMaker game. Preserve the .yyp project and resources. " +
            "GameMaker build/export needs the corresponding runtime; report if it was not executed."
    }
}

internal object GameProjectMarkers {
    private val ignored = setOf("node_modules", "build", "dist", "vendor", "target", "test", "tests",
        "androidtest", "addons", "library", "intermediate", "binaries", "saved")
    private val webPackages = Regex("""(?i)"(?:phaser|kaboom|kaplay|excalibur|@excaliburjs/[^"]+)"\s*:""")

    fun hasGodotEntry(root: File): Boolean = Files.isDirectory(root.toPath(), NOFOLLOW_LINKS) &&
        regular(root.toPath().resolve("project.godot"))

    /** A starter preview may open itself only from the app's expected local entry points. */
    fun browserEntry(root: File): String? {
        val base = root.toPath()
        if (!Files.isDirectory(base, NOFOLLOW_LINKS)) return null
        val game = base.resolve("game")
        if (Files.isDirectory(game, NOFOLLOW_LINKS) && regular(game.resolve("orqen-game.json")) &&
            regular(game.resolve("index.html"))) return "game/index.html"
        return "index.html".takeIf { regular(base.resolve("orqen-game.json")) && regular(base.resolve(it)) }
    }

    fun detect(root: File, includeNested: Boolean = true): GameProjectProfile? {
        val rootPath = root.toPath()
        if (!Files.isDirectory(rootPath, NOFOLLOW_LINKS)) return null
        if (!hasGodotEntry(root) && browserEntry(root) == "game/index.html" &&
            Files.isDirectory(rootPath.resolve("app"), NOFOLLOW_LINKS) &&
            regular(rootPath.resolve("app/build.gradle.kts"))) return GameProjectProfile.ANDROID_WEB
        val pending = ArrayDeque<Pair<Path, Int>>()
        pending.add(rootPath to 0)
        var directories = 0
        var visited = 0
        var scriptCount = 0
        var candidate: GameProjectProfile? = null
        while (pending.isNotEmpty() && directories++ < 72 && visited < 900) {
            val (directory, depth) = pending.removeFirst()
            if (!Files.isDirectory(directory, NOFOLLOW_LINKS)) continue
            if (regular(directory.resolve("project.godot"))) return GameProjectProfile.GODOT
            if (regular(directory.resolve("ProjectSettings/ProjectVersion.txt")) &&
                Files.isDirectory(directory.resolve("Assets"), NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(directory.resolve("ProjectSettings"))) candidate = GameProjectProfile.UNITY
            try {
                Files.newDirectoryStream(directory).use { entries ->
                    for (path in entries) {
                        if (visited++ >= 900) break
                        val name = path.fileName.toString().lowercase(Locale.ROOT)
                        if (name.startsWith('.') || name in ignored || Files.isSymbolicLink(path)) continue
                        if (Files.isDirectory(path, NOFOLLOW_LINKS)) {
                            if (includeNested && depth < 3) pending.add(path to depth + 1)
                            continue
                        }
                        if (!regular(path)) continue
                        when {
                            name.endsWith(".uproject") -> candidate = candidate ?: GameProjectProfile.UNREAL
                            name.endsWith(".yyp") -> candidate = candidate ?: GameProjectProfile.GAMEMAKER
                            name.endsWith(".gd") || name.endsWith(".tscn") -> scriptCount++
                            name == "orqen-game.json" && regular(directory.resolve("index.html")) ->
                                candidate = candidate ?: GameProjectProfile.WEB
                            name == "package.json" && Files.size(path) <= 65_536 &&
                                webPackages.containsMatchIn(Files.newInputStream(path, NOFOLLOW_LINKS).bufferedReader().use { it.readText() }) ->
                                candidate = candidate ?: GameProjectProfile.WEB
                        }
                    }
                }
            } catch (_: Exception) {
                // Unsupported/unreadable paths don't become project evidence.
            }
        }
        return candidate ?: GameProjectProfile.GODOT_SOURCES.takeIf { scriptCount >= 2 }
    }

    private fun regular(path: Path) = Files.isRegularFile(path, NOFOLLOW_LINKS)
}
