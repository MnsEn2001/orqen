package com.orqen.harness.runtime

import com.orqen.harness.model.*
import com.orqen.harness.network.ManagedToolProtocol
import com.orqen.harness.ui.ProjectChatProse
import com.orqen.harness.ui.ProjectTurn
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WebsiteChatRegressionTest {
    @get:Rule val folder = TemporaryFolder()
    private val reportedCreation = "ออช่วยสร้างเว็บไซต์ในการเว็บไซต์ขายของช่วยสร้างให้ผมหน่อย"

    @Test fun routesBothExactTranscriptPromptsWithoutTreatingQuestionsAsWork() {
        assertEquals(ProjectTurn.EXECUTE, ProjectTurn.classify(reportedCreation))
        assertEquals(ProjectTurn.APPROVE, ProjectTurn.classify("โอเคเอาตามนั้นเลยสั่งมาให้ผมหน่อย"))
        assertEquals(ProjectTurn.DISCUSS, ProjectTurn.classify("อ่อ ถ้าจะสร้างเว็บไซต์ต้องทำยังไง"))
        assertEquals(ProjectTurn.DISCUSS, ProjectTurn.classify("ออช่วยวางแผนสร้างเว็บไซต์ให้หน่อย"))
        val old = listOf(ChatMessage(fromUser = true, text = reportedCreation),
            ChatMessage(fromUser = false, text = "ไม่มีสิทธิ์เข้าถึงไฟล์\nข้อเสนอ: เว็บร้านค้า\n```html\n<script>truncated"))
        val plan = "ไม่มีสิทธิ์เข้าถึงไฟล์\nข้อเสนอ: เว็บร้านค้า"
        assertEquals(plan, ProjectTurn.plan(old))
        val twice = old + listOf(ChatMessage(fromUser = true, text = "โอเคเอาตามนั้นเลยสั่งมาให้ผมหน่อย"),
            ChatMessage(fromUser = false, text = "สร้างเว็บตามนี้\n```html\n" + "<div>demo</div>\n".repeat(12)))
        assertEquals(plan, ProjectTurn.plan(twice))
    }

    @Test fun hidesCompleteIncompleteAndUnfencedWebsiteSourceButKeepsAdvice() {
        assertEquals("เปิดในเบราว์เซอร์ได้\n\nไฟล์พร้อมแล้ว", ProjectChatProse.filter(
            "เปิดในเบราว์เซอร์ได้\n\n```html\n<div>Hello</div>\n```\nไฟล์พร้อมแล้ว"))
        assertEquals("คำแนะนำ", ProjectChatProse.filter("คำแนะนำ\n```html\n<script>unfinished"))
        assertEquals("ดูตัวอย่าง", ProjectChatProse.filter("<!DOCTYPE html>\n<div>sample</div>\n<script>secret</script>\n</html>\nดูตัวอย่าง"))
        assertEquals("เปิด `index.html` ในเบราว์เซอร์", ProjectChatProse.filter("เปิด `index.html` ในเบราว์เซอร์"))
    }

    @Test fun rejectsTruncatedToolCallAndCreatesFileOnlyFromCompleteAction() = runBlocking {
        val root = folder.newFolder()
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "selected")
        var exchange = 0
        fun message(content: String, calls: JSONArray? = null) = JSONObject().put("choices", JSONArray().put(
            JSONObject().put("message", JSONObject().put("content", content).put("tool_calls", calls))))
        val session = ManagedDshSession({ _, _, _, messages, _, _ ->
            when (exchange++) {
                0 -> ManagedToolProtocol.response(ProviderProtocol.OPENAI_CHAT,
                    JSONObject("""{"choices":[{"finish_reason":"length","message":{"content":"partial-code"}}]}"""))
                1 -> {
                    assertFalse(root.resolve("index.html").exists())
                    assertFalse(messages.toString().contains("partial-code"))
                    message("Here is some code")
                }
                2 -> {
                    assertTrue(messages.toString().contains("No website source file exists yet"))
                    message("", JSONArray().put(JSONObject().put("id", "success").put("function",
                        JSONObject().put("name", "write_file").put("arguments",
                            JSONObject().put("path", "index.html").put("content", "<h1>Café</h1>").toString()))))
                }
                else -> message("บันทึกไฟล์เว็บไซต์แล้ว")
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val visible = mutableListOf<String>()
        session.run("project", "turn", root.toPath(), profile, ManagedDshRoute.from(profile)!!, PermissionMode.FULL_ACCESS,
            "fake", reportedCreation + "\n" + ManagedWebsiteBrief.REQUEST_FILES, { false }, { _, _ -> "" }) {
            if (it is RuntimeEvent.AssistantDelta) visible += it.text
        }
        assertEquals(listOf("บันทึกไฟล์เว็บไซต์แล้ว"), visible)
        assertEquals("<h1>Café</h1>", root.resolve("index.html").readText())
        assertEquals(4, exchange)
    }

    @Test fun recognizesAllThreeObservedWireCutoffShapes() {
        val cases = listOf(
            ProviderProtocol.OPENAI_CHAT to """{"choices":[{"finish_reason":"length"}]}""",
            ProviderProtocol.ANTHROPIC to """{"stop_reason":"max_tokens"}""",
            ProviderProtocol.OPENAI_RESPONSES to """{"status":"incomplete","incomplete_details":{"reason":"max_output_tokens"}}""",
        )
        cases.forEach { (kind, body) -> assertTrue(ManagedToolProtocol.hitOutputLimit(kind, JSONObject(body))) }
        assertFalse(ManagedToolProtocol.hitOutputLimit(ProviderProtocol.OPENAI_CHAT,
            JSONObject("""{"choices":[{"finish_reason":"tool_calls"}]}""")))
    }
}
