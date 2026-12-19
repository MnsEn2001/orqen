package com.orqen.harness.runtime

import com.orqen.harness.model.*
import com.orqen.harness.ui.ProjectTurn
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkContinuationRegressionTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun routesReportedThaiContinuationAndCompoundAction() {
        val resume = "โอเคช่วยทำงานต่อให้เสร็จหน่อย"
        assertTrue(ProjectTurn.wantsResume(resume))
        assertEquals(ProjectTurn.EXECUTE, ProjectTurn.classify(resume))
        assertEquals(ProjectTurn.EXECUTE, ProjectTurn.classify("โอเคคุณช่วยคิดแล้วก็สร้างมาให้ฉันเลย"))
        assertEquals(ProjectTurn.DISCUSS, ProjectTurn.classify("แล้วเราต้องทำยังไงคุณถึงจะสามารถมีสิทธิ์ทำได้"))
        assertTrue(ProjectTurn.shouldSteer("ขอพื้นหลังเป็นสีเขียวด้วย"))
        assertFalse(ProjectTurn.shouldSteer("ตอนนี้ถึงไหนแล้ว?"))
        assertFalse(ProjectTurn.shouldSteer("ขอบคุณครับ"))
        assertFalse(ProjectTurn.shouldSteer("ทำตามนี้เลย"))
    }

    @Test fun appendAndLocalEditCanAutoRunButReplacementAndDeletionCannot() {
        val root = folder.newFolder("writes")
        val file = root.resolve("Theme.kt").apply { writeText("package sample\nval color = \"blue\"\n") }
        val tools = ManagedProjectTools(root.toPath())
        val append = JSONObject().put("path", file.name).put("content", file.readText() + "val margin = 8\n")
        assertFalse(tools.prepare("write_file", append).alwaysAsk)
        tools.prepare("write_file", append).perform()
        val edit = JSONObject().put("path", file.name).put("old_text", "blue").put("new_text", "green")
        assertFalse(tools.prepare("edit_file", edit).alwaysAsk)
        tools.prepare("edit_file", edit).perform()
        assertTrue(file.readText().contains("green"))
        val replace = JSONObject().put("path", file.name).put("content", "replacement").put("reason", "Replace the implementation")
        assertTrue(tools.prepare("write_file", replace).alwaysAsk)
        assertTrue(tools.prepare("delete_file", JSONObject().put("path", file.name).put("reason", "Remove old file")).alwaysAsk)
    }

    @Test fun typedAdditionReachesSameLiveSessionBeforeFinalReply() = runBlocking {
        val root = folder.newFolder("steer")
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "selected")
        var turn = 0
        val pending = mutableListOf<String>()
        val answers = mutableListOf<String>()
        val read = mutableListOf<String>()
        fun reply(value: String) = JSONObject().put("choices", JSONArray()
            .put(JSONObject().put("message", JSONObject().put("content", value))))
        val runtime = ManagedDshSession({ _, _, _, messages, _, id ->
            assertEquals("same-running-task", id)
            if (turn++ == 0) {
                pending += "เพิ่มพื้นหลังสีเขียว"
                reply("ร่างแรก ยังไม่ควรส่ง")
            } else {
                assertTrue(messages.toString().contains("เพิ่มพื้นหลังสีเขียว"))
                assertTrue("The message is not read until this request succeeds", read.isEmpty())
                reply("รวมคำสั่งเพิ่มแล้ว")
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        runtime.run("project", "same-running-task", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fake", "ทำงานเดิม", { false }, { _, _ -> "" },
            takeSteering = { pending.toList().also { pending.clear() } },
            onSteeringRead = { read.addAll(it) }) {
            if (it is RuntimeEvent.AssistantDelta) answers += it.text
        }
        assertEquals(2, turn)
        assertEquals(listOf("รวมคำสั่งเพิ่มแล้ว"), answers)
        assertEquals(listOf("เพิ่มพื้นหลังสีเขียว"), read)
    }
    @Test fun steeringStopsUnstartedToolsWithoutRepeatingCompletedWrite() = runBlocking {
        val root = folder.newFolder("steer-tool-boundary")
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "selected")
        var turn = 0
        val pending = mutableListOf<String>()
        var completedWrites = 0
        fun write(id: String, file: String): JSONObject = JSONObject().put("id", id).put("type", "function")
            .put("function", JSONObject().put("name", "write_file")
                .put("arguments", JSONObject().put("path", file).put("content", id).toString()))
        fun reply(message: JSONObject): JSONObject =
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message)))
        val runtime = ManagedDshSession({ _, _, _, messages, _, id ->
            assertEquals("same-tool-boundary-task", id)
            if (turn++ == 0) reply(JSONObject().put("tool_calls", JSONArray()
                .put(write("first-write", "first.txt")).put(write("stale-write", "stale.txt"))))
            else {
                assertTrue(messages.toString().contains(InterjectionPrompt.UNSTARTED_TOOL))
                assertTrue(messages.toString().contains("Keep first and skip stale"))
                assertEquals("first-write", root.resolve("first.txt").readText())
                assertFalse(root.resolve("stale.txt").exists())
                reply(JSONObject().put("content", "Task updated"))
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        runtime.run("project", "same-tool-boundary-task", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_AUTO, "fake", "Write requested files", { false }, { _, _ -> "" },
            takeSteering = { pending.toList().also { pending.clear() } }) {
            if (it is RuntimeEvent.ToolCompleted && it.toolName == "write_file" && it.succeeded == true) {
                completedWrites++
                pending += "Keep first and skip stale"
            }
        }
        assertEquals(2, turn)
        assertEquals(1, completedWrites)
    }

}
