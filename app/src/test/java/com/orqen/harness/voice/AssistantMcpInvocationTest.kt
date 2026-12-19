package com.orqen.harness.voice

import com.orqen.harness.model.AgentKind
import com.orqen.harness.runtime.ManagedMcpServer
import com.orqen.harness.runtime.McpConnectionReport
import com.orqen.harness.runtime.McpTestStatus
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AssistantMcpInvocationTest {
    private val provider = AgentKind.ANTIGRAVITY
    private val server = ManagedMcpServer("fixture",
        JSONObject().put("url", "https://example.invalid/mcp")
            .put("headers", JSONObject().put("Authorization", "Bearer abcdefFixture")),
        setOf(provider))
    private val report = McpTestStatus.Connected(McpConnectionReport(listOf("lookup"), transport = "streamable-http"))
    private fun args(argument: String = """{"query":"fixture"}""") =
        JSONObject().put("name", "fixture").put("tool", "lookup").put("arguments", argument)

    @Test fun callAlwaysRequiresReviewAndIsNotExposedWithoutProjectGrant() {
        val tool = AssistantMcpInvocation.tool
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, tool, args(), false))
        assertFalse(AssistantCatalog.permitted(VoiceAgentAccess.READ_ONLY, tool.risk))
        val scope = AssistantExecutionScope(AssistantScope.PROJECT_ASSISTANT, "call",
            VoiceChatOwner("project", "chat"), "route", null)
        assertFalse(AssistantCatalog.schema(VoiceAgentAccess.FULL, scope).toString().contains(tool.name))
        assertTrue(AssistantCatalog.schema(VoiceAgentAccess.FULL, scope, projectMcp = true).toString().contains(tool.name))
        assertFalse(scope.authorizes(tool.name, args().put("project_id", "another")))
    }

    @Test fun bindRequiresEnabledCheckedExactServerToolAndAgent() {
        val review = AssistantMcpInvocation.review(server, report, provider, args())
        assertEquals("lookup", review?.name)
        assertFalse(review!!.details("Antigravity", false).contains("abcdefFixture"))
        assertNull(AssistantMcpInvocation.review(server, null, provider, args()))
        assertNull(AssistantMcpInvocation.review(server.copy(enabled = false), report, provider, args()))
        assertNull(AssistantMcpInvocation.review(server, report, AgentKind.DEEPSEEK_HARNESS, args()))
        assertNull(AssistantMcpInvocation.review(server, report, provider, args().put("tool", "unknown")))
        assertNull(AssistantMcpInvocation.review(server, report, provider, args("""{"query":"abcdefFixture"}""")))
        assertNull(AssistantMcpInvocation.review(server, report, provider, args("[]")))
    }

    @Test fun resultsAreBoundedTextAndSuppressConfiguredCredentials() {
        val result = JSONObject().put("text", JSONArray().put("abc abcdefFixture " + "x".repeat(8000)))
            .put("structured", """{"status":"abcdefFixture"}""")
            .put("content", JSONArray().put("hidden binary"))
        val safe = AssistantMcpInvocation.safeResult(server, result)
        assertFalse(safe.toString().contains("abcdefFixture"))
        assertFalse(safe.toString().contains("hidden binary"))
        assertTrue(safe.toString().contains("[REDACTED]"))
        assertTrue(safe.optString("untrusted_text").length <= 1500)
    }
}
