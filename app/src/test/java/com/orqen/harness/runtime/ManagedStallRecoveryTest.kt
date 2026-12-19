package com.orqen.harness.runtime

import com.orqen.harness.model.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Path

class ManagedStallRecoveryTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun webSyntaxDiagnosticRecoversFromReadLoopInSameTask() = runBlocking { exercise(false, true) }

    @Test fun godotDiagnosticRecoversFromReadLoopInSameTask() = runBlocking { exercise(true, true) }

    @Test fun stuckModelDoesNotReadForeverAndPreservesCurrentDiagnostic() = runBlocking { exercise(false, false) }

    @Test fun evenProgressDoesNotRenewOverallRecoveryAllowance() {
        val recover = ManagedStallRecovery()
        repeat(4) {
            assertTrue(recover.reserve())
            assertFalse(recover.reserve())
            recover.sourceChanged()
        }
        assertFalse(recover.reserve())
        recover.remember("check_syntax", "app.js: SyntaxError", failed = true)
        assertTrue(recover.hasCurrentFailure)
        recover.sourceChanged()
        assertFalse(recover.hasCurrentFailure)
        assertEquals("Stopped", recover.stopReason("Stopped"))
    }

    private suspend fun exercise(godot: Boolean, repair: Boolean) {
        val workspace = temp.newFolder().canonicalFile
        if (godot) {
            workspace.resolve("project.godot").writeText("[application]\nrun/main_scene=\"res://main.tscn\"\n")
            workspace.resolve("main.tscn").writeText("[gd_scene format=3]\n")
        }
        val path = if (godot) "main.gd" else "app.js"
        val failed = if (godot) "main.gd:3 — GDScript parse error" else "Syntax check failed: SyntaxError at app.js:3"
        val chosenTool = if (godot) "verify_godot" else "check_syntax"
        val original = if (godot) "extends Node\n# fixture\nconst STATE = \"BROKEN\"\n"
            else "// test fixture\nconst name = \"BROKEN\";\n"
        val file = workspace.resolve(path).apply { writeText(original) }
        val journal = ManagedWorkJournal(temp.newFolder(), "p", "chat", "task", "Fix feature")
        assertTrue(journal.recordPlan(listOf("Inspect project", if (godot) "Verify Godot headless" else "Check syntax"), setOf(2)))
        assertTrue(journal.update(1, "start", ""))
        journal.observe("read_file", path, true, false, "")
        assertTrue(journal.update(1, "done", ""))
        assertTrue(journal.update(2, "start", ""))
        var exchange = 0
        var tests = 0
        var attempts = 0
        var reads = 0
        fun call(name: String, args: Map<String, Any>) = JSONObject().put("id", "exchange-$exchange-$name").put("function",
            JSONObject().put("name", name).put("arguments", JSONObject(args).toString()))
        fun verify() = call(chosenTool, mapOf("path" to if (godot) "." else path))
        fun result(vararg calls: JSONObject, text: String = "") = JSONObject().put("choices", JSONArray().put(
            JSONObject().put("message", JSONObject().put("content", text).put("tool_calls", JSONArray(calls.toList())))))
        val profile = ProviderProfile(ProviderKind.DEEPSEEK)
        val agent = ManagedDshSession({ _, _, _, messages, _, session ->
            assertEquals("same-session", session)
            exchange++
            if (!journal.hasOutstandingSteps) return@ManagedDshSession result(text = "Verified repair.")
            if (messages.toString().contains("Orqen stalled-work recovery")) {
                if (attempts++ == 0) {
                    assertTrue(messages.getJSONObject(messages.length() - 1).getString("content").contains(failed))
                    if (repair) return@ManagedDshSession result(call("edit_file", mapOf("path" to path, "old_text" to "BROKEN", "new_text" to "FIXED")))
                }
                if (repair && tests == 1) return@ManagedDshSession result(verify())
                if (repair) return@ManagedDshSession result(call("work_step", mapOf("step" to 2, "state" to "done")))
            }
            when {
                !journal.hasOutstandingSteps -> result(text = "Verified repair.")
                exchange == 1 -> result(verify())
                else -> result(call("read_file", mapOf("path" to path)))
            }
        }, { m, _ -> PermissionPolicy(m) }, { _, _, _ -> },
            mayRememberGodot = { true }, trustsGodot = { _, _ -> true })
        val verifier: (suspend (Path) -> GodotVerificationResult)? = if (godot) { _ ->
            tests++
            if ("BROKEN" in file.readText()) GodotVerificationResult(failed, structureValid = true,
                runtime = GodotRuntimeEvidence.RUNTIME_TEST_FAILED)
            else GodotVerificationResult("Headless passed.", structureValid = true,
                runtime = GodotRuntimeEvidence.RUNTIME_TEST_PASSED, localEvidence = "local:" + LocalGodotRunner.snapshot(workspace))
        } else null
        val outcome = runCatching {
            agent.run("p", "same-session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_ACCESS, "fixture", "Fix feature", { false },
                { _, _ -> tests++; if ("BROKEN" in file.readText()) failed else "Syntax check passed. Not executed." },
                journal = journal, verifyGodot = verifier) {
                if (it is RuntimeEvent.ToolStarted && it.toolName == "read_file") reads++
            }
        }.exceptionOrNull()
        if (repair) {
            assertNull(outcome?.stackTraceToString(), outcome)
            assertFalse(journal.hasOutstandingSteps)
            assertEquals(original.replace("BROKEN", "FIXED"), file.readText())
            assertEquals(2, tests)
        } else {
            assertTrue(outcome?.message.orEmpty().startsWith("ORQEN_MANAGED_BUDGET: repeated_reads"))
            assertTrue(outcome?.message.orEmpty().contains(failed))
            assertEquals(1, tests)
            assertTrue(journal.hasOutstandingSteps)
        }
        assertTrue(attempts > 0)
        assertEquals(2, reads)
        assertTrue(exchange < 12)
    }
}
