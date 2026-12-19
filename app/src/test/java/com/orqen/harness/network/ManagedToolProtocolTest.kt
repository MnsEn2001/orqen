package com.orqen.harness.network

import com.orqen.harness.model.ProviderProtocol
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ManagedToolProtocolTest {
    private val tools = JSONArray("""[{"type":"function","function":{"name":"read_file","description":"Read a project file","parameters":{"type":"object","properties":{"path":{"type":"string"}},"required":["path"]}}}]""")
    private fun commonHistory() = JSONArray("""[{"role":"system","content":"Only project tools"},{"role":"user","content":"Read UI"}]""")
    private fun commonReply(protocol: ProviderProtocol, json: String) =
        ManagedToolProtocol.response(protocol, JSONObject(json)).getJSONArray("choices").getJSONObject(0).getJSONObject("message")

    @Test fun messagesGroupsToolResultsAndReplaysServerBlocks() {
        val p = ProviderProtocol.ANTHROPIC
        val assistant = commonReply(p, """{"content":[{"type":"text","text":"Checking source"},{"type":"tool_use","id":"tool-1","name":"read_file","input":{"path":"Main.kt"}},{"type":"tool_use","id":"tool-2","name":"read_file","input":{"path":"View.kt"}}]}""")
        assertEquals("tool-1", assistant.getJSONArray("tool_calls").getJSONObject(0).getString("id"))
        val history = commonHistory().put(assistant)
            .put(JSONObject("""{"role":"tool","tool_call_id":"tool-1","content":"Main source"}"""))
            .put(JSONObject("""{"role":"tool","tool_call_id":"tool-2","content":"View source"}"""))
        val request = ManagedToolProtocol.request(p, "model", history, tools)
        assertEquals("Only project tools", request.getString("system"))
        val turns = request.getJSONArray("messages")
        assertEquals(3, turns.length())
        assertEquals("tool_use", turns.getJSONObject(1).getJSONArray("content").getJSONObject(1).getString("type"))
        assertEquals("tool-2", turns.getJSONObject(2).getJSONArray("content").getJSONObject(1).getString("tool_use_id"))
        assertTrue(request.getJSONArray("tools").getJSONObject(0).has("input_schema"))
    }

    @Test fun responsesKeepsCallIdsAndReplaysOpaqueReasoningBeforeResults() {
        val p = ProviderProtocol.OPENAI_RESPONSES
        val assistant = commonReply(p, """{"output":[{"type":"reasoning","id":"r_1","summary":[],"encrypted_content":"opaque"},{"type":"function_call","id":"fc_2","call_id":"call_2","name":"read_file","status":"completed","arguments":"{\"path\":\"Main.kt\"}"}]}""")
        val call = assistant.getJSONArray("tool_calls").getJSONObject(0)
        assertEquals("call_2", call.getString("id"))
        val history = commonHistory().put(assistant)
            .put(JSONObject("""{"role":"tool","tool_call_id":"call_2","content":"Main source"}"""))
        val request = ManagedToolProtocol.request(p, "model", history, tools)
        assertFalse(request.getBoolean("store"))
        val input = request.getJSONArray("input")
        assertEquals("opaque", input.getJSONObject(1).getString("encrypted_content"))
        assertEquals("function_call", input.getJSONObject(2).getString("type"))
        assertEquals("call_2", input.getJSONObject(3).getString("call_id"))
    }
}
