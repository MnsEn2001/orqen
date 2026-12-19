package com.orqen.harness.voice

import com.orqen.harness.model.AgentKind
import com.orqen.harness.runtime.ManagedMcpServer
import com.orqen.harness.runtime.McpConnectionReport
import com.orqen.harness.runtime.McpTestStatus
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AssistantMcpEvidenceTest {
    private val server = ManagedMcpServer("demo", JSONObject()
        .put("url", "https://example.org/mcp?private=hidden-url")
        .put("headers", JSONObject().put("Authorization", "Bearer hidden-auth")),
        setOf(AgentKind.DEEPSEEK_HARNESS))

    @Test fun unknownConfigurationRemainsUnknown() {
        val evidence = AssistantMcpEvidence.payload(server, null, true, 0)
        assertEquals("not_checked_for_current_configuration", evidence.getString("connection_check"))
        assertFalse(evidence.has("untrusted_tool_names"))
        assertFalse(evidence.getBoolean("tool_execution_performed"))
    }

    @Test fun boundedIdentifiersDoNotDiscloseConfiguration() {
        val names = listOf("read_status", "read_status", "hidden-auth", "line\nbreak") + (1..22).map { "tool_$it" }
        val report = McpConnectionReport(names, listOf("secret-resource://auth"), serverName = "private-identity")
        val evidence = AssistantMcpEvidence.payload(server, McpTestStatus.Connected(report), true, 0)
        val json = evidence.toString()
        assertEquals(20, evidence.getJSONArray("untrusted_tool_names").length())
        assertEquals(20, evidence.getInt("next_offset"))
        assertTrue(json.contains("read_status"))
        for (privateValue in listOf("hidden-auth", "hidden-url", "secret-resource", "private-identity", "break"))
            assertFalse(json.contains(privateValue))
    }

    @Test fun projectFullDoesNotExposeMcpCatalog() {
        val scope = AssistantExecutionScope(AssistantScope.PROJECT_ASSISTANT, "call", VoiceChatOwner("p", "c"), "id", null)
        assertFalse(AssistantCatalog.schema(VoiceAgentAccess.FULL, scope).toString().contains("mcp_list_tools"))
        assertFalse(scope.authorizes("mcp_inspect", JSONObject().put("name", "demo")))
    }
    @Test fun reviewedMcpToggleBindingRejectsCredentialsChangesLocalProgramsAndStateChanges() {
        val identical = server.copy(config = JSONObject(server.config.toString()))
        assertTrue(com.orqen.harness.runtime.sameReviewedRemoteMcp(server, identical))
        assertFalse(com.orqen.harness.runtime.sameReviewedRemoteMcp(server, identical.copy(enabled = false)))
        val reauthorized = identical.copy(config = JSONObject(identical.config.toString())
            .put("headers", JSONObject().put("Authorization", "Bearer rotated")))
        assertFalse(com.orqen.harness.runtime.sameReviewedRemoteMcp(server, reauthorized))
        val executable = server.copy(config = JSONObject().put("command", "no"))
        assertFalse(com.orqen.harness.runtime.sameReviewedRemoteMcp(executable, executable))
        val scope = AssistantExecutionScope(AssistantScope.PROJECT_ASSISTANT, "call", VoiceChatOwner("p", "c"), "id", null)
        assertFalse(scope.authorizes("mcp_set_remote_enabled", JSONObject().put("name", "demo").put("enabled", "true")))
        assertTrue(AssistantCatalog.needsApproval(VoiceAgentAccess.FULL, AssistantMcpEvidence.toggleTool.risk))
    }
}
