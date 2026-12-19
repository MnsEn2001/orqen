package com.orqen.harness.runtime

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE

/** Dependency-free, editable 2D game starters. Never replaces a file in an existing workspace. */
internal object GameProjectStarter {
    @Synchronized
    fun create(root: File, name: String, godot: Boolean, godotAndroidId: String? = null) {
        val path = root.toPath()
        require(name.isNotBlank() && name.length <= 100 && name.none(Char::isISOControl)) { "Invalid game name" }
        if (!Files.exists(path, NOFOLLOW_LINKS)) {
            path.toAbsolutePath().parent?.let { Files.createDirectories(it) }
            Files.createDirectory(path)
        }
        require(Files.isDirectory(path, NOFOLLOW_LINKS)) { "The game workspace must be a regular directory" }
        Files.newDirectoryStream(path).use {
            require(!it.iterator().hasNext()) { "The game workspace is not empty" }
        }

        require(godotAndroidId == null || godot)
        val exportFiles = godotAndroidId?.let(GodotAndroidStarter::files).orEmpty()
        val files = if (godot) linkedMapOf(
            ".gitignore" to ".godot/\n/export/\n*.apk\n*.aab\n*.jks\n*.keystore\n*.p12\n*.pfx\n*.pem\n*.key\n.env\n.env.*\n" +
                if (godotAndroidId != null) "/android/\n/.ai/\n/export_credentials.cfg\n" else "",
            "icon.svg" to GODOT_ICON,
            "game.gd" to GODOT_GAME,
            "main.tscn" to GODOT_SCENE,
        ) + exportFiles + mapOf(
            // Publish the engine entry point last so an incomplete write does not look playable.
            "project.godot" to godotProject(name),
        ) else linkedMapOf(
            "game.js" to WEB_GAME,
            "orqen-game.json" to """{"format":"orqen-web-game","version":1}""" + "\n",
            "index.html" to webPage(name),
        )
        files.forEach { (file, contents) ->
            path.resolve(file).parent?.let { Files.createDirectories(it) }
            Files.write(path.resolve(file), contents.toByteArray(Charsets.UTF_8), CREATE_NEW, WRITE)
        }
    }

    private fun godotProject(name: String): String {
        val escaped = name.replace("\\", "\\\\").replace("\"", "\\\"")
        return """
            config_version=5

            [application]
            config/name="$escaped"
            config/icon="res://icon.svg"
            run/main_scene="res://main.tscn"
            config/features=PackedStringArray("4.0", "GL Compatibility")

            [display]
            window/size/viewport_width=480
            window/size/viewport_height=320
            window/stretch/mode="canvas_items"

            [rendering]
            renderer/rendering_method="gl_compatibility"
            renderer/rendering_method.mobile="gl_compatibility"
            textures/vram_compression/import_etc2_astc=true
            environment/defaults/default_clear_color=Color(0.045, 0.07, 0.13, 1)
        """.trimIndent() + "\n"
    }

    private fun webPage(name: String): String {
        val escaped = name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&#39;")
        return """
            <!doctype html>
            <html lang="en">
            <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>$escaped</title>
                <style>
                    :root { color-scheme: dark; }
                    body { margin: 0; min-height: 100vh; display: grid; place-items: center;
                           font: 1rem system-ui, sans-serif; background: #101829; color: #edf5ff; }
                    main { width: min(92vw, 540px); text-align: center; }
                    canvas { display: block; width: 100%; aspect-ratio: 3 / 2; touch-action: none;
                             border: 1px solid #467081; border-radius: 12px; background: #16243c; }
                    p { color: #b3ced9; }
                </style>
            </head>
            <body><main>
                <h1>$escaped</h1>
                <p>Collect the yellow stars. Use arrows / WASD, or drag on the playfield.</p>
                <p>Score: <output id="score">0</output></p>
                <canvas id="board" width="480" height="320" aria-label="Star collection game"></canvas>
                <script src="game.js" defer></script>
            </main></body>
            </html>
        """.trimIndent() + "\n"
    }

    private const val GODOT_ICON = """<svg xmlns="http://www.w3.org/2000/svg" width="128" height="128" viewBox="0 0 128 128">
<rect width="128" height="128" rx="25" fill="#16243c"/>
<path d="M64 20l12 27 29 4-21 20 5 29-25-14-25 14 5-29-21-20 29-4z" fill="#ffce64"/>
<circle cx="31" cy="33" r="5" fill="#59e0bc"/><circle cx="98" cy="91" r="5" fill="#59e0bc"/>
</svg>
"""

    private const val GODOT_SCENE = """[gd_scene load_steps=2 format=3]

[ext_resource type="Script" path="res://game.gd" id="1"]

[node name="Game" type="Node2D"]
script = ExtResource("1")
"""

    private val GODOT_GAME = """
        extends Node2D

        const FIELD := Vector2(480.0, 320.0)
        const SPEED := 190.0
        const PLAYER_RADIUS := 12.0
        var player := Vector2(80.0, 140.0)
        var star := Vector2(272.0, 126.0)
        var target := Vector2.ZERO
        var steering := false
        var score := 0
        var active_touch := -1

        func _process(delta: float) -> void:
            var direction := Input.get_vector("ui_left", "ui_right", "ui_up", "ui_down")
            if direction != Vector2.ZERO:
                steering = false
                player += direction * SPEED * delta
            elif steering:
                player = player.move_toward(target, SPEED * delta)
            player = player.clamp(Vector2(PLAYER_RADIUS, 52.0), FIELD - Vector2.ONE * PLAYER_RADIUS)
            if player.distance_to(star) < PLAYER_RADIUS + 9.0:
                score += 1
                star = Vector2(40.0 + float((score * 89) % 400), 65.0 + float((score * 71) % 210))
            queue_redraw()

        func _input(event: InputEvent) -> void:
            if event is InputEventScreenTouch:
                if event.pressed and active_touch == -1:
                    active_touch = event.index
                    target = event.position
                    steering = true
                elif not event.pressed and event.index == active_touch:
                    active_touch = -1
            elif event is InputEventScreenDrag and event.index == active_touch:
                target = event.position
                steering = true
            elif event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_LEFT and event.pressed:
                target = event.position
                steering = true

        func _draw() -> void:
            draw_rect(Rect2(Vector2.ZERO, FIELD), Color("#16243c"))
            draw_circle(star, 9.0, Color("#ffce64"))
            draw_circle(player, PLAYER_RADIUS, Color("#59e0bc"))
            var font := ThemeDB.fallback_font
            draw_string(font, Vector2(13.0, 24.0), "Collect the stars   |   Score: " + str(score),
                HORIZONTAL_ALIGNMENT_LEFT, -1.0, 19, Color("#edf5ff"))
            draw_string(font, Vector2(13.0, 43.0), "Arrow keys or touch / click",
                HORIZONTAL_ALIGNMENT_LEFT, -1.0, 13, Color("#b3ced9"))
    """.trimIndent() + "\n"

    private val WEB_GAME = """
        "use strict";
        const board = document.querySelector("#board");
        const scoreText = document.querySelector("#score");
        const ctx = board.getContext("2d");
        const keys = new Set();
        const player = { x: 80, y: 140 };
        const star = { x: 272, y: 126 };
        const movement = new Set(["arrowleft", "arrowright", "arrowup", "arrowdown", "a", "d", "w", "s"]);
        let target = null, pointer = null, score = 0, last = 0;
        window.addEventListener("keydown", e => {
            const key = e.key.toLowerCase();
            if (!movement.has(key)) return;
            e.preventDefault();
            keys.add(key);
        });
        window.addEventListener("keyup", e => keys.delete(e.key.toLowerCase()));
        window.addEventListener("blur", () => keys.clear());
        function aim(e) {
            const bounds = board.getBoundingClientRect();
            if (bounds.width && bounds.height) target = {
                x: (e.clientX - bounds.left) * board.width / bounds.width,
                y: (e.clientY - bounds.top) * board.height / bounds.height
            };
        }
        board.addEventListener("pointerdown", e => {
            if (pointer !== null) return;
            pointer = e.pointerId;
            board.setPointerCapture(e.pointerId);
            aim(e);
        });
        board.addEventListener("pointermove", e => { if (pointer === e.pointerId) aim(e); });
        function release(e) { if (pointer === e.pointerId) pointer = null; }
        board.addEventListener("pointerup", release);
        board.addEventListener("pointercancel", release);
        board.addEventListener("lostpointercapture", release);
        const pressed = (a, b) => keys.has(a) || keys.has(b);
        const clamp = (n, min, max) => Math.max(min, Math.min(max, n));
        function disk(point, radius, color) {
            ctx.beginPath();
            ctx.arc(point.x, point.y, radius, 0, Math.PI * 2);
            ctx.fillStyle = color;
            ctx.fill();
        }
        function frame(ms) {
            const distance = 190 * Math.min(0.05, last ? (ms - last) / 1000 : 0);
            last = ms;
            const dx = Number(pressed("arrowright", "d")) - Number(pressed("arrowleft", "a"));
            const dy = Number(pressed("arrowdown", "s")) - Number(pressed("arrowup", "w"));
            if (dx || dy) {
                target = null;
                const length = Math.hypot(dx, dy);
                player.x += dx / length * distance;
                player.y += dy / length * distance;
            } else if (target) {
                const x = target.x - player.x, y = target.y - player.y, length = Math.hypot(x, y);
                if (length <= distance) {
                    player.x = target.x;
                    player.y = target.y;
                    target = null;
                } else {
                    player.x += x / length * distance;
                    player.y += y / length * distance;
                }
            }
            player.x = clamp(player.x, 12, board.width - 12);
            player.y = clamp(player.y, 12, board.height - 12);
            if (Math.hypot(player.x - star.x, player.y - star.y) < 21) {
                score++;
                scoreText.value = String(score);
                star.x = 40 + score * 89 % 400;
                star.y = 35 + score * 71 % 250;
            }
            ctx.clearRect(0, 0, board.width, board.height);
            disk(star, 9, "#ffce64");
            disk(player, 12, "#59e0bc");
            requestAnimationFrame(frame);
        }
        requestAnimationFrame(frame);
    """.trimIndent() + "\n"
}
