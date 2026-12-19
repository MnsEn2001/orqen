package com.orqen.harness.runtime

import com.orqen.harness.model.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ManagedRemainingWorkTest {
    @get:Rule val temp = TemporaryFolder()
    private val report = "สรุปผล"
    private val work = "ยกระดับระบบต่อสู้และเชื่อมกฎกับฉากเกม"
    private val unfinished = "เพิ่มโมดูลแล้ว แต่ยังไม่ได้เชื่อมเข้ากับ game_world และยังไม่ครบระบบต่อสู้ จึงหยุดที่จุดนี้"
    private val needsPermission = "ยังไม่ได้เชื่อมเข้ากับเกม เพราะผู้ใช้ยังไม่อนุมัติสิทธิ์เขียนไฟล์นี้"

    private fun open(dir: File) = ManagedWorkJournal(dir, "p", "c", "task", "Implement requested feature")
    private fun setup(dir: File, label: String = work): ManagedWorkJournal = open(dir).apply {
        assertTrue(recordPlan(listOf("Inspect project", label, report), emptySet()))
        assertTrue(update(1, "start", ""))
        observe("read_file", "world.js", true, false, "ok")
        assertTrue(update(1, "done", ""))
        assertTrue(update(2, "start", ""))
        observe("write_file", "combat.js", true, true, "written")
    }

    @Test fun runsNextSliceAndConcludesWithoutAnotherUserMessage() = runBlocking { runPlan(unfinished, repair = true) }
    @Test fun preservesActualPermissionBlocker() = runBlocking { runPlan(needsPermission, repair = false) }
    @Test fun noEditsMeansNoUnboundedRetries() = runBlocking { runPlan(unfinished, repair = false) }

    @Test fun restoredPartialStepCannotSkipAnEditOrFinishFromHeadlessAlone() {
        val dir = temp.newFolder()
        val blocked = setup(dir, "รัน verify_godot และแก้ข้อผิดพลาดจนผ่าน")
        assertTrue(blocked.update(2, "blocked", "ยังไม่ได้เชื่อมโมดูลกับฉากเกม"))
        val reopened = open(dir)
        assertEquals(2, reopened.reopenRemainingWork { true }?.index)
        val journal = open(dir)
        assertTrue(journal.observeGodotSmoke("local:" + "a".repeat(64)))
        assertFalse(journal.finishVerifiedGodotStep())
        assertFalse(journal.update(2, "done", ""))
        journal.observe("edit_file", "game_world.gd", true, true, "linked")
        assertFalse(journal.update(2, "done", ""))
        assertTrue(journal.observeGodotSmoke("local:" + "b".repeat(64)))
        assertFalse(journal.finishVerifiedGodotStep())
        assertTrue(journal.update(2, "done", ""))
        assertTrue(open(dir).isCompleted(1))
    }

    private suspend fun runPlan(reason: String, repair: Boolean) {
        val dir = temp.newFolder()
        val journal = setup(dir)
        val workspace = temp.newFolder().canonicalFile
        val target = workspace.resolve("world.js")
        target.writeText("// test fixture\nconst linked = false;\n")
        var exchanges = 0
        var recoverySeen = false
        var edits = 0
        val summaries = mutableListOf<String>()
        fun call(name: String, args: Map<String, Any>) = JSONObject().put("id", "$exchanges-$name").put("function",
            JSONObject().put("name", name).put("arguments", JSONObject(args).toString()))
        fun block() = call("work_step", mapOf("step" to 2, "state" to "blocked", "reason" to reason))
        fun reply(vararg tools: JSONObject, text: String = "") = JSONObject().put("choices", JSONArray().put(
            JSONObject().put("message", JSONObject().put("content", text).put("tool_calls", JSONArray(tools.toList())))))
        val profile = ProviderProfile(ProviderKind.DEEPSEEK)
        val agent = ManagedDshSession({ _, _, _, input, tools, id ->
            assertEquals("session", id)
            exchanges++
            val hasRecovery = (0 until input.length()).any {
                input.optJSONObject(it)?.optString("content")?.contains("Orqen is continuing unfinished implementation.") == true
            }
            when {
                exchanges == 1 -> reply(block())
                hasRecovery && !recoverySeen -> {
                    recoverySeen = true
                    assertTrue(tools.toString().contains("edit_file"))
                    if (repair) reply(call("edit_file", mapOf("path" to "world.js", "old_text" to "linked = false", "new_text" to "linked = true")))
                    else reply(block())
                }
                repair && !journal.isCompleted(2) -> reply(call("work_step", mapOf("step" to 2, "state" to "done")))
                else -> reply(text = if (repair) "Linked combat rules in the current world implementation." else "Implementation is still incomplete.")
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val error = runCatching {
            agent.run("p", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_ACCESS, "fixture", "Implement requested feature", { false }, { _, _ -> "" }, journal = journal) {
                if (it is RuntimeEvent.AssistantDelta) summaries += it.text
                if (it is RuntimeEvent.ToolStarted && it.toolName == "edit_file") edits++
            }
        }.exceptionOrNull()
        if (repair) {
            assertNull(error?.stackTraceToString(), error)
            assertTrue(recoverySeen)
            assertEquals(1, edits)
            assertTrue(target.readText().contains("linked = true"))
            assertTrue(open(dir).isCompleted(1))
            assertFalse(open(dir).hasOutstandingSteps)
            assertEquals(1, summaries.size)
        } else {
            assertEquals(reason == unfinished, recoverySeen)
            assertTrue(error?.message.orEmpty().startsWith("ORQEN_MANAGED_PLAN_INCOMPLETE"))
            assertTrue(error?.message.orEmpty().contains(reason))
            assertTrue(open(dir).hasBlocker)
            assertEquals(0, edits)
            assertTrue(summaries.isEmpty())
        }
        assertTrue(exchanges <= 4)
    }
}
