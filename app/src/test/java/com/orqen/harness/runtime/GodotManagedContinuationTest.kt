package com.orqen.harness.runtime

import com.orqen.harness.model.*
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GodotManagedContinuationTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun resumedGodotImportCopiesFiveFilesAfterProviderCutoffsAndNeverFakesRuntimeVerification() = runBlocking {
        val root = folder.newFolder("godot")
        val names = listOf("maps", "classes", "monsters", "skills", "items")
        val importDir = root.resolve(".ai/Kyzer fixture/03_Game_Data_Schemas").apply { mkdirs() }
        val targetDir = root.resolve("data").apply { mkdir() }
        val payloads = names.associateWith { name ->
            val rows = if (name == "maps") 3800 else 35
            JSONArray((1..rows).map { JSONObject().put("id", it) }).toString().also {
                importDir.resolve("$name.json").writeText(it)
            }
        }
        assertTrue(importDir.resolve("maps.json").length() in 44_000L..46_000L)
        targetDir.resolve("items.json").writeText("[999]")
        root.resolve("project.godot").writeText("""
            config_version=5
            [application]
            config/name="Orqen managed JSON verification fixture"
            [rendering]
            renderer/rendering_method="gl_compatibility"
        """.trimIndent())
        root.resolve("verify.gd").writeText("""
            extends SceneTree
            func _initialize():
                for name in ["maps", "classes", "monsters", "skills", "items"]:
                    var parsed = JSON.parse_string(FileAccess.get_file_as_string("res://data/" + name + ".json"))
                    var expected = 3800 if name == "maps" else 35
                    if not parsed is Array or parsed.size() != expected or int(parsed[expected - 1]["id"]) != expected:
                        push_error("Invalid load: " + name)
                        quit(1)
                        return
                print("GODOT_JSON_OK files=5 maps=3800")
                quit(0)
        """.trimIndent())

        val journalDir = folder.newFolder("journal")
        fun reopen() = ManagedWorkJournal(journalDir, "project", "chat", "existing-godot-task", "Import the Godot kit")
        val journal = reopen()
        assertTrue(journal.recordPlan(listOf("Copy 5 JSON files from the imported kit", "Run Godot headless verification"), emptySet()))
        assertTrue(journal.update(1, "start", ""))
        assertTrue(journal.update(1, "blocked", "No shell to copy JSON"))
        val restored = reopen()
        val provider = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        fun reply(vararg calls: JSONObject, text: String? = null, truncated: Boolean = false): JSONObject {
            val message = JSONObject()
            if (text != null) message.put("content", text)
            if (calls.isNotEmpty()) message.put("tool_calls", JSONArray(calls.toList()))
            val choice = JSONObject().put("message", message)
            if (truncated) choice.put("finish_reason", "length")
            val raw = JSONObject().put("choices", JSONArray().put(choice))
            return if (truncated) com.orqen.harness.network.ManagedToolProtocol.response(ProviderProtocol.OPENAI_CHAT, raw)
                else raw
        }
        fun call(id: String, name: String, args: JSONObject) =
            JSONObject().put("id", id).put("function", JSONObject().put("name", name).put("arguments", args.toString()))
        fun read(id: String) = call(id, "read_file",
            JSONObject().put("path", ".ai/Kyzer fixture/03_Game_Data_Schemas/maps.json"))
        fun step(id: String, index: Int, state: String, reason: String = "") =
            call(id, "work_step", JSONObject().put("step", index).put("state", state).put("reason", reason))
        fun copy(name: String) = call("copy-$name", "copy_file",
            JSONObject().put("source", ".ai/Kyzer fixture/03_Game_Data_Schemas/$name.json").put("path", "data/$name.json"))

        val events = mutableListOf<RuntimeEvent>()
        val approval = mutableListOf<ToolRequest>()
        var turn = 0
        lateinit var session: ManagedDshSession
        session = ManagedDshSession({ _, _, _, messages, tools, sessionId ->
            assertEquals("same-task-session", sessionId)
            when (val i = turn++) {
                0, 1, 2 -> reply(read("read-$i"))
                3 -> {
                    assertTrue(messages.toString().contains("identical read batch"))
                    // A truncated unsafe mutation must be discarded in its entirety.
                    reply(call("discarded", "write_file", JSONObject().put("path", "discarded.json").put("content", "{}")), truncated = true)
                }
                4 -> reply(copy("maps"), truncated = true)
                5 -> {
                    assertTrue(messages.toString().contains("cut-off reply did not execute"))
                    assertTrue(tools.toString().contains("copy_file"))
                    reply(*names.map(::copy).toTypedArray())
                }
                6 -> reply(step("finish-import", 1, "done"), step("start-test", 2, "start"),
                    call("read-verify", "read_file", JSONObject().put("path", "verify.gd")),
                    step("reject-false-completion", 2, "done"))
                7 -> {
                    assertTrue(messages.toString().contains("verified_godot_headless_required"))
                    reply(step("block-test", 2, "blocked", "Real Godot runtime is unavailable to managed file tools"))
                }
                else -> reply(text = "Files are copied. Runtime verification was not run.")
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> error("A copy replacement cannot be remembered") })
        val error = runCatching {
            session.run("project", "same-task-session", root.toPath(), provider, ManagedDshRoute.from(provider)!!,
                PermissionMode.FULL_ACCESS, "fixture", "Continue prior Godot project", { false },
                { _, _ -> error("No fake syntax evidence") }, journal = restored) { event ->
                events += event
                if (event is RuntimeEvent.ToolRequested) {
                    approval += event.request
                    assertFalse(event.request.canRememberForProject)
                    assertEquals("[999]", targetDir.resolve("items.json").readText())
                    assertTrue(session.respond(event.request, true))
                }
            }
        }.exceptionOrNull()
        if (error?.message?.startsWith("ORQEN_MANAGED_PLAN_INCOMPLETE:") != true) {
            throw AssertionError("Expected the runtime-verification blocker at provider turn $turn", error)
        }
        assertTrue(reopen().hasBlocker)
        assertEquals(1, approval.size)
        assertFalse(root.resolve("discarded.json").exists())
        assertEquals(5, events.filterIsInstance<RuntimeEvent.ToolCompleted>().count { it.toolName == "copy_file" })
        assertEquals(3, events.filterIsInstance<RuntimeEvent.ToolCompleted>().count { it.toolName == "read_file" })
        assertFalse(events.any { it is RuntimeEvent.AssistantDelta })
        payloads.forEach { (name, data) -> assertEquals(data, targetDir.resolve("$name.json").readText()) }

        // Optional supplemental local engine smoke test; the managed session did not run this.
        System.getenv("ORQEN_GODOT_BINARY")?.takeIf(String::isNotBlank)?.let { bin ->
            val output = folder.newFile("godot-output.txt")
            val process = ProcessBuilder(bin, "--headless", "--path", root.absolutePath, "--script", "res://verify.gd")
                .redirectErrorStream(true).redirectOutput(output).apply {
                    val home = folder.newFolder("engine-home")
                    environment()["HOME"] = home.absolutePath
                    environment()["XDG_CACHE_HOME"] = home.absolutePath
                    environment()["XDG_CONFIG_HOME"] = home.absolutePath
                    environment()["XDG_DATA_HOME"] = home.absolutePath
                }.start()
            try {
                assertTrue("Godot fixture could not finish", process.waitFor(30, TimeUnit.SECONDS))
                val log = output.readText()
                assertEquals(log, 0, process.exitValue())
                assertTrue(log, log.contains("GODOT_JSON_OK files=5 maps=3800"))
                println(log)
            } finally {
                if (process.isAlive) process.destroyForcibly()
            }
        }
        Unit
    }
}
