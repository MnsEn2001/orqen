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

class ManagedPlanFirstFlowTest {
    @get:Rule val folder = TemporaryFolder()

    private fun call(id: String, name: String, args: JSONObject) =
        JSONObject().put("id", id).put("function", JSONObject().put("name", name).put("arguments", args.toString()))

    private fun reply(vararg calls: JSONObject, text: String = "") = JSONObject().put("choices", JSONArray()
        .put(JSONObject().put("message", JSONObject().put("content", text).put("tool_calls", JSONArray(calls.toList())))))

    @Test fun localMutationOnlyRunsAfterPlanIsPublishedAndStepStarted() = runBlocking {
        val workspace = folder.newFolder("workspace")
        val app = folder.newFolder("app")
        val target = workspace.resolve("app.js")
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val journal = ManagedWorkJournal(app, "project", "chat", "task", "Create the counter in app.js")
        val events = mutableListOf<RuntimeEvent>()
        var turn = 0
        fun write(id: String) = call(id, "write_file", JSONObject().put("path", target.name).put("content", "const counter = 1;"))
        fun step(id: String, i: Int, status: String) = call(id, "work_step", JSONObject().put("step", i).put("state", status))
        val agent = ManagedDshSession({ _, _, _, history, _, _ ->
            when (turn++) {
                0 -> reply(write("too-early"))
                1 -> {
                    assertFalse(target.exists())
                    assertTrue(history.toString().contains("First call work_plan"))
                    reply(call("plan", "work_plan", JSONObject().put("steps",
                        JSONArray(listOf("Create the counter in app.js", "Check JS syntax"))).put("checks", JSONArray(listOf(2)))),
                        write("step-not-started"))
                }
                2 -> {
                    assertFalse(target.exists())
                    assertTrue(history.toString().contains("Start the next pending plan step"))
                    reply(step("start-1", 1, "start"), write("actual-write"), step("done-1", 1, "done"))
                }
                3 -> {
                    assertEquals("const counter = 1;", target.readText())
                    reply(step("start-2", 2, "start"), call("syntax", "check_syntax", JSONObject().put("path", target.name)),
                        step("done-2", 2, "done"))
                }
                else -> reply(text = "Created app.js and checked its syntax.")
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, enforcePlanFirst = true)
        agent.run("project", "session", workspace.toPath(), profile, checkNotNull(ManagedDshRoute.from(profile)),
            PermissionMode.FULL_ACCESS, "fixture", "Create the counter in app.js", { false },
            { _, _ -> "Syntax check passed. JavaScript parsed, not executed." }, journal = journal) { events += it }

        val plan = events.indexOfFirst { it is RuntimeEvent.RuntimeLog && it.title == ManagedWorkPlan.EVENT_TITLE }
        val write = events.indexOfFirst { it is RuntimeEvent.ToolStarted && it.toolName == "write_file" }
        assertTrue(plan in 0 until write)
        assertEquals(1, events.filterIsInstance<RuntimeEvent.ToolStarted>().count { it.toolName == "write_file" })
        assertTrue(journal.isCompleted(2))
        assertEquals(5, turn)
    }

    @Test fun normalAnswerHasNoPlanRequirement() = runBlocking {
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val events = mutableListOf<RuntimeEvent>()
        val agent = ManagedDshSession({ _, _, _, _, _, _ -> reply(text = "Kotlin is a programming language.") },
            { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, enforcePlanFirst = true)
        agent.run("project", "session", folder.newFolder().toPath(), profile, checkNotNull(ManagedDshRoute.from(profile)),
            PermissionMode.FULL_AUTO, "fixture", "What is Kotlin?", { false }, { _, _ -> "" }) { events += it }
        assertEquals("Kotlin is a programming language.", events.filterIsInstance<RuntimeEvent.AssistantDelta>().single().text)
        assertFalse(events.any { it is RuntimeEvent.RuntimeLog && it.title == ManagedWorkPlan.EVENT_TITLE })
    }
}
