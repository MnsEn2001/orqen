package com.orqen.harness.runtime

import com.orqen.harness.model.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedGodotRepairCycleTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun prematureFinalRunsRealVerifierRepairsAndVerifiesAgainBeforeSummary() = runBlocking {
        val root = folder.newFolder("godot")
        root.resolve("project.godot").writeText("[application]\nrun/main_scene=\"res://main.tscn\"\n")
        root.resolve("main.tscn").writeText("[gd_scene format=3]\n")
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        var exchange = 0
        var approvals = 0
        var checks = 0
        var trustedRoot: java.nio.file.Path? = null
        val output = mutableListOf<String>()
        fun answer(content: String) = JSONObject().put("content", content)
        fun tool(id: String, name: String, args: Map<String, String>) = JSONObject().put("tool_calls",
            JSONArray().put(JSONObject().put("id", id).put("function",
                JSONObject().put("name", name).put("arguments", JSONObject(args).toString()))))
        val session = ManagedDshSession({ _, _, _, messages, _, _ ->
            val reply = when (exchange++) {
                0 -> tool("write", "write_file", mapOf("path" to "main.gd", "content" to "extends Node\n# test fixture\nconst STATE := \"BROKEN\"\n"))
                1 -> answer("Premature success")
                2 -> {
                    assertTrue(messages.toString().contains("Headless failed"))
                    tool("repair", "edit_file", mapOf("path" to "main.gd", "old_text" to "BROKEN", "new_text" to "FIXED"))
                }
                3 -> answer("Still premature")
                else -> {
                    assertTrue(messages.toString().contains("Headless passed"))
                    answer("Verified the repair")
                }
            }
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", reply)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> },
            mayRememberGodot = { it == "project" },
            trustsGodot = { project, path -> project == "project" && trustedRoot == path },
            rememberGodot = { _, path -> trustedRoot = path })
        session.run("project", "session", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_ACCESS, "fixture", "Repair the game", { false }, { _, _ -> "" },
            verifyGodot = { path ->
                assertEquals(root.canonicalFile.toPath(), path)
                checks++
                if ("BROKEN" in root.resolve("main.gd").readText()) {
                    GodotVerificationResult("main.gd:1 — GDScript parse error", structureValid = true,
                        runtime = GodotRuntimeEvidence.RUNTIME_TEST_FAILED)
                } else GodotVerificationResult("Headless passed", structureValid = true,
                    runtime = GodotRuntimeEvidence.RUNTIME_TEST_PASSED, localEvidence = "local:" + "a".repeat(64))
            }) {
                if (it is RuntimeEvent.ToolRequested) {
                    approvals++
                    assertTrue(it.request.canRememberForProject)
                    assertTrue(session.respond(it.request, allowed = true, remember = true))
                }
                if (it is RuntimeEvent.AssistantDelta) output += it.text
            }
        assertEquals(2, checks)
        assertEquals(1, approvals)
        assertEquals(listOf("Verified the repair"), output)
    }
    @Test fun resumedTaskVerifiesSavedEditsEvenWhenNoNewWriteIsNeeded() = runBlocking {
        val root = folder.newFolder("resumed")
        root.resolve("project.godot").writeText("[application]\nrun/main_scene=\"res://main.tscn\"\n")
        root.resolve("main.tscn").writeText("[gd_scene format=3]\n")
        root.resolve("main.gd").writeText("extends Node\n")
        val storage = mutableMapOf<String, String>()
        val store = com.orqen.harness.data.ResumeCheckpointStore(storage::get, { k, v -> storage[k] = v })
        val prior = ManagedMutationLedger(store, "task-key", "previous")
        val op = requireNotNull(prior.reserve("write", "write_file",
            com.orqen.harness.data.CheckpointFileEffect("main.gd", "missing", "new")))
        prior.finish(op, applied = true)
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        var checks = 0
        var replies = 0
        val output = mutableListOf<String>()
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            replies++
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                JSONObject().put("content", "Summary $replies"))))
        }, { m, _ -> PermissionPolicy(m) }, { _, _, _ -> })
        session.run("p", "new", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Resume and finish", { false }, { _, _ -> "" },
            mutationLedger = ManagedMutationLedger(store, "task-key", "new"),
            verifyGodot = {
                checks++
                GodotVerificationResult("Passed", structureValid = true,
                    runtime = GodotRuntimeEvidence.RUNTIME_TEST_PASSED, localEvidence = "local:" + "a".repeat(64))
            }) {
            if (it is RuntimeEvent.ToolRequested) assertTrue(session.respond(it.request, true))
            if (it is RuntimeEvent.AssistantDelta) output += it.text
        }
        assertEquals(1, checks)
        assertEquals(listOf("Summary 2"), output)
        assertEquals(listOf("main.gd"), prior.completedPaths())
    }

    @Test fun deniedVerifierIsNotAnAttemptAndDoesNotTurnIntoAlreadyChecked() = runBlocking {
        val root = folder.newFolder("denied")
        root.resolve("project.godot").writeText("[application]\nrun/main_scene=\"res://main.tscn\"\n")
        root.resolve("main.tscn").writeText("[gd_scene format=3]\n")
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        var replies = 0
        var prompts = 0
        var actualChecks = 0
        fun call(name: String, args: Map<String, String>) = JSONObject().put("tool_calls", JSONArray().put(
            JSONObject().put("id", "fixture-$replies").put("function",
                JSONObject().put("name", name).put("arguments", JSONObject(args).toString()))))
        val session = ManagedDshSession({ _, _, _, messages, _, _ ->
            val response = when (replies++) {
                0 -> call("write_file", mapOf("path" to "main.gd", "content" to "extends Node\n"))
                1 -> call("verify_godot", mapOf("path" to ""))
                2 -> {
                    assertTrue(messages.toString().contains("Owner did not approve"))
                    call("write_file", mapOf("path" to "second.gd", "content" to "extends Node\n"))
                }
                else -> JSONObject().put("content", "Files saved.")
            }
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", response)))
        }, { m, _ -> PermissionPolicy(m) }, { _, _, _ -> })
        val failure = runCatching {
            session.run("p", "run", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Edit and verify", { false }, { _, _ -> "" },
                verifyGodot = { actualChecks++; error("A denied verifier must not execute.") }) {
                if (it is RuntimeEvent.ToolRequested) {
                    prompts++
                    assertTrue(session.respond(it.request, allowed = false))
                }
            }
        }.exceptionOrNull()
        assertEquals("ORQEN_MANAGED_GODOT_NOT_VERIFIED: Owner did not approve Godot verification.", failure?.message)
        assertEquals(1, prompts)
        assertEquals(0, actualChecks)
        assertTrue(root.resolve("second.gd").isFile)
    }

}
