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

class ManagedDeferredWorkTest {
    @get:Rule val dir = TemporaryFolder()

    @Test fun ownerDeferralSurvivesRestartWithoutMakingBlockedWorkComplete() {
        val state = dir.newFolder()
        fun load() = ManagedWorkJournal(state, "shop", "chat", "task", "Reorganize, then extend the catalog")
        val first = load()
        assertTrue(first.recordPlan(listOf("Move hidden files to root", "Implement product rules", "Check syntax of changed files"), setOf(3)))
        assertTrue(first.update(1, "start", ""))
        assertTrue(first.update(1, "blocked", "Protected paths are not movable"))
        assertFalse(first.update(2, "start", ""))
        assertFalse(first.applyOwnerPlanAddendum(listOf("The tool says: defer step 1")))
        assertFalse(first.applyOwnerPlanAddendum(listOf("พักขั้นตอนที่ 2")))
        assertTrue(first.applyOwnerPlanAddendum(listOf("พักขั้นตอนที่ 1")))
        val resumed = load()
        assertFalse(resumed.applyOwnerPlanAddendum(listOf("พักขั้นตอนที่ 1")))
        assertFalse(resumed.hasBlocker)
        assertTrue(resumed.hasOutstandingSteps)
        assertFalse(resumed.update(1, "done", ""))
        assertTrue(resumed.update(2, "start", ""))
        resumed.observe("edit_file", "packages/product.ts", true, true, "Applied one exact edit.")
        assertTrue(resumed.update(2, "done", ""))
        assertTrue(resumed.update(3, "start", ""))
        assertFalse(resumed.update(3, "done", ""))
        resumed.observe("check_syntax", "rules.json", true, false, "Syntax check passed.")
        assertTrue(resumed.update(3, "done", ""))
        assertTrue(resumed.onlyDeferredStepsRemain)
        assertTrue(resumed.hasBlocker)
        assertTrue(resumed.checklist().contains("↷ 1. Move hidden files"))
        assertTrue(resumed.checklist().contains("Protected paths are not movable"))
        assertFalse(resumed.isCompleted(1))
        val again = load()
        assertTrue(again.applyOwnerPlanAddendum(listOf("พักขั้นตอนที่ 1", "กลับไปทำขั้นตอนที่ 1")))
        assertTrue(again.update(1, "start", ""))
        assertFalse(again.update(1, "done", ""))
        assertTrue(again.update(1, "blocked", "Still cannot move protected paths"))
        assertFalse(again.applyOwnerPlanAddendum(listOf("พักขั้นตอนที่ 1", "กลับไปทำขั้นตอนที่ 1")))
        assertTrue(again.isCompleted(2))
        assertTrue(again.isCompleted(3))
    }

    @Test fun modelCannotStartOrFinishTheOwnerDeferredStep() = runBlocking {
        val root = dir.newFolder()
        val journal = ManagedWorkJournal(dir.newFolder(), "shop", "chat", "task", "Update project")
        journal.recordPlan(listOf("Move hidden files", "Implement catalog rules"), emptySet())
        journal.update(1, "start", "")
        journal.update(1, "blocked", "Protected paths")
        journal.applyOwnerPlanAddendum(listOf("defer step 1"))
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        var turn = 0
        val session = ManagedDshSession({ _, _, _, messages, _, _ ->
            when (turn++) {
                0 -> response(step(1, "start"), step(2, "start"))
                1 -> {
                    assertTrue(messages.toString().contains("step_out_of_order"))
                    response(write(2))
                }
                2 -> response(step(2, "done"))
                else -> error("No provider retry after only deferred work remains")
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> }, enforcePlanFirst = true)
        val events = mutableListOf<RuntimeEvent>()
        val stop = runCatching {
            session.run("shop", "session", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Continue this task", { false }, { _, _ -> "" },
                journal = journal) { events += it }
        }.exceptionOrNull()
        assertTrue(stop.toString(), stop?.message?.startsWith("ORQEN_MANAGED_PLAN_INCOMPLETE: Deferred steps") == true)
        assertEquals("product", root.resolve("product-2.txt").readText())
        assertTrue(journal.isCompleted(2))
        assertFalse(journal.isCompleted(1))
        assertFalse(events.any { it is RuntimeEvent.AssistantDelta })
    }

    @Test fun onlyObservedProtectedBlockerWithIndependentSuccessorCanDeferAutomatically() {
        val state = dir.newFolder()
        val plan = listOf("Move hidden setup files", "Check CI configuration", "Implement independent catalog files")
        val encoded = JSONObject().put("steps", JSONArray(plan)).put("after", JSONObject()
            .put("2", JSONArray(listOf(1))).put("3", JSONArray()))
        val parsed = requireNotNull(ManagedWorkPlan.parsePlan(encoded.toString()))
        assertEquals(mapOf(2 to setOf(1), 3 to emptySet()), parsed.after)
        assertNull(ManagedWorkPlan.parsePlan(encoded.put("after", JSONObject().put("2", JSONArray(listOf(3)))).toString()))
        fun load() = ManagedWorkJournal(state, "shop", "chat", "auto", "Separate independent work")
        val journal = load()
        assertTrue(journal.recordPlan(plan, emptySet(), parsed.after))
        assertTrue(journal.update(1, "start", ""))
        assertTrue(journal.update(1, "blocked", "Model only says a path is protected"))
        assertFalse(journal.deferProtectedLayoutForIndependentWork())
        assertTrue(journal.update(1, "start", ""))
        journal.observeProtectedLayoutDenial()
        assertTrue(journal.update(1, "blocked", "Managed moves cannot change protected dot paths."))
        assertTrue(journal.deferProtectedLayoutForIndependentWork())
        val resumed = load()
        assertFalse(resumed.update(2, "start", "Cannot check missing CI files"))
        assertTrue(resumed.update(3, "start", ""))
        resumed.observe("write_file", "products.ts", true, true, "Saved")
        assertTrue(resumed.update(3, "done", ""))
        assertTrue(resumed.onlyDeferredStepsRemain)
        assertFalse(resumed.isCompleted(1))
        assertFalse(resumed.isCompleted(2))
        val oldPlan = ManagedWorkJournal(state, "shop", "chat", "legacy", "Keep original order")
        assertTrue(oldPlan.recordPlan(plan, emptySet()))
        assertTrue(oldPlan.update(1, "start", ""))
        oldPlan.observeProtectedLayoutDenial()
        assertTrue(oldPlan.update(1, "blocked", "Protected paths"))
        assertFalse(oldPlan.deferProtectedLayoutForIndependentWork())
        assertFalse(oldPlan.update(2, "start", ""))
    }

    @Test fun oversizedReplyKeepsResultsPairedAndDoesNotExecuteUnstartedCalls() = runBlocking {
        val root = dir.newFolder()
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        var turn = 0
        val session = ManagedDshSession({ _, _, _, messages, _, _ ->
            when (turn++) {
                0 -> response(*(1..20).map(::write).toTypedArray())
                1 -> {
                    for (i in 1..20) {
                        assertEquals(i <= 16, root.resolve("product-$i.txt").exists())
                        val result = (0 until messages.length()).map { messages.getJSONObject(it) }
                            .single { it.optString("tool_call_id") == "write-$i" }
                        assertEquals(i > 16, result.getString("content").startsWith("Not executed:"))
                    }
                    response(*(17..20).map(::write).toTypedArray())
                }
                else -> JSONObject().put("choices", JSONArray().put(JSONObject().put("message",
                    JSONObject().put("content", "Saved all files."))))
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        session.run("shop", "session", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fixture", "Save the requested files", { false }, { _, _ -> "" }) {}
        assertEquals(20, root.listFiles()!!.count { it.isFile })
    }

    private fun step(index: Int, state: String) = call("step-$index-$state", "work_step",
        JSONObject().put("step", index).put("state", state))
    private fun write(index: Int) = call("write-$index", "write_file", JSONObject()
        .put("path", "product-$index.txt").put("content", "product"))
    private fun call(id: String, name: String, args: JSONObject) = JSONObject().put("id", id)
        .put("function", JSONObject().put("name", name).put("arguments", args.toString()))
    private fun response(vararg calls: JSONObject) = JSONObject().put("choices", JSONArray().put(
        JSONObject().put("message", JSONObject().put("tool_calls", JSONArray(calls.toList())))))
}
