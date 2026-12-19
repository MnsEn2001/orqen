package com.orqen.harness.runtime

import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.RuntimeEvent
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedRepairPlanFlowTest {
    @get:Rule val folder = TemporaryFolder()

    private fun call(id: String, name: String, args: JSONObject) =
        JSONObject().put("id", id).put("function", JSONObject().put("name", name).put("arguments", args.toString()))

    private fun reply(vararg calls: JSONObject, text: String = "") = JSONObject().put("choices", JSONArray()
        .put(JSONObject().put("message", JSONObject().put("content", text).put("tool_calls", JSONArray(calls.toList())))))

    @Test fun failedSyntaxBlocksEarlyRepairThenVerifiesTheSameFile() = runBlocking<Unit> {
        val workspace = folder.newFolder("workspace")
        val app = folder.newFolder("app")
        val target = workspace.resolve("app.js")
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val journal = ManagedWorkJournal(app, "p", "c", "t", "Create and verify app.js")
        val events = mutableListOf<RuntimeEvent>()
        var turn = 0
        fun step(id: String, i: Int, phase: String) =
            call(id, "work_step", JSONObject().put("step", i).put("state", phase))
        fun write(id: String) =
            call(id, "write_file", JSONObject().put("path", "app.js").put("content", "const result = ;"))
        fun edit(id: String) = call(id, "edit_file", JSONObject().put("path", "app.js")
            .put("old_text", "const result = ;").put("new_text", "const result = 1;"))
        fun check(id: String) = call(id, "check_syntax", JSONObject().put("path", "app.js"))
        val agent = ManagedDshSession({ _, _, _, history, _, _ ->
            when (turn++) {
                0 -> reply(call("plan", "work_plan", JSONObject().put("steps",
                    JSONArray(listOf("Create app.js", "Check JS syntax"))).put("checks", JSONArray(listOf(2)))),
                    step("start-1", 1, "start"), write("broken"), step("done-1", 1, "done"))
                1 -> reply(step("start-2", 2, "start"), check("failed"), edit("too-early"), step("too-early-done", 2, "done"))
                2 -> {
                    assertEquals("const result = ;", target.readText())
                    assertTrue(history.toString().contains("call repair_plan"))
                    reply(call("repair", "repair_plan", JSONObject().put("diagnose", "The parser found a missing value in app.js.")
                        .put("fix", "Fill in the value in app.js.").put("verify", "Rerun the JavaScript parser on app.js.")),
                        edit("repair-file"), check("passing"), step("done-2", 2, "done"))
                }
                else -> reply(text = "Fixed and checked app.js.")
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, enforcePlanFirst = true)
        agent.run("p", "session", workspace.toPath(), profile, checkNotNull(ManagedDshRoute.from(profile)),
            PermissionMode.FULL_ACCESS, "fixture", "Create and verify app.js", { false },
            { _, bytes ->
                if (bytes.toString(Charsets.UTF_8).contains("= ;")) "Syntax check failed. Unexpected token."
                else "Syntax check passed. JavaScript parsed, not executed."
            }, journal = journal) { events += it }
        val phases = events.filterIsInstance<RuntimeEvent.RuntimeLog>().filter { it.title == ManagedRepairPlan.EVENT_TITLE }
            .map { JSONObject(it.detail).getString("status") }
        assertEquals(listOf("waiting", "fixing", "verifying", "resolved"), phases)
        assertEquals(1, events.filterIsInstance<RuntimeEvent.ToolStarted>().count { it.toolName == "edit_file" })
        assertEquals("const result = 1;", target.readText())
        assertTrue(journal.isCompleted(1))
        assertTrue(journal.isCompleted(2))
    }
}
