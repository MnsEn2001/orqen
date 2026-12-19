package com.orqen.harness.voice

import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AssistantToolsTest {
    @Test fun accessKeysAreNotARegisteredSettingOrModelTool() {
        assertEquals(0, AssistantCatalog.schema(VoiceAgentAccess.CONVERSATION).length())
        assertFalse(AssistantCatalog.schema(VoiceAgentAccess.READ_ONLY).toString().contains("project_start_task"))
        assertTrue(AssistantCatalog.schema(VoiceAgentAccess.TRUSTED).toString().contains("project_start_task"))
        assertFalse(AssistantSettings.validate("voice_agent_access", "FULL"))
        assertFalse(AssistantSettings.validate("provider_token", "test-example"))
        assertTrue(AssistantCatalog.needsApproval(VoiceAgentAccess.FULL, AssistantRisk.REVIEW))
        assertTrue(AssistantCatalog.needsApproval(VoiceAgentAccess.ASK, AssistantRisk.CHANGE))
    }

    @Test fun schemaValidationRejectsWrongTypesAndUnlistedArguments() = runBlocking {
        val read = requireNotNull(AssistantCatalog.find("project_get_details"))
        var invoked = false
        suspend fun tryArgs(json: JSONObject, canUse: Boolean = true) =
            runAssistantTool(read, json, { canUse }) { invoked = true; AssistantResult("succeeded", "test") }
        assertEquals("rejected", tryArgs(JSONObject().put("project_id", true)).status)
        assertEquals("rejected", tryArgs(JSONObject().put("project_id", "p1").put("workspace", "/etc")).status)
        assertEquals("rejected", tryArgs(JSONObject().put("project_id", "p1"), false).status)
        assertFalse(invoked)
        assertEquals("succeeded", tryArgs(JSONObject().put("project_id", "p1")).status)
        assertTrue(invoked)
    }

    @Test fun replayAndAmbiguousCallsAreRejectedBeforeExecution() {
        fun call(id: String, args: String = "{}") = JSONObject().put("id", id)
            .put("function", JSONObject().put("arguments", args))
        assertEquals(listOf("call_a", "call_b"), assistantToolIds(JSONArray().put(call("call_a")).put(call("call_b")), emptySet()))
        assertNull(assistantToolIds(JSONArray().put(call("call_a")).put(call("call_a")), emptySet()))
        assertNull(assistantToolIds(JSONArray().put(call("call_a")), setOf("call_a")))
        assertNull(assistantToolIds(JSONArray().put(call("call_a", "{\"value\":\"sk-examplelongtokenvalue1234\"}")), emptySet()))
        assertNull(assistantToolIds(JSONArray().put(call("bad id")), emptySet()))
        val quotedSecret = JSONObject().put("instruction", """old {"password":"long-account-password"}""").toString()
        assertNull(assistantToolIds(JSONArray().put(call("call_a", quotedSecret)), emptySet()))
        val long = JSONObject().put("instruction", "Implement robust behavior carefully. ".repeat(80)).toString()
        assertEquals(listOf("call_a"), assistantToolIds(JSONArray().put(call("call_a", long)), emptySet()))
    }

    @Test fun largerAdaptiveHistoryPreservesRecentThaiTurnsAndStripsCredentials() {
        val history = List(18) { VoiceLine(it % 2 == 0, "ทดสอบประโยคที่ $it: " + "ส่งงานเฉพาะโปรเจกต์ ".repeat(16)) } +
            VoiceLine(true, "Credential sk-examplelongtokenvalue1234 was accidentally pasted")
        val budgeted = assistantHistory(history, 8_000)
        assertTrue(budgeted.length() > 7)
        assertTrue(budgeted.toString().contains("ประโยคที่ 17"))
        assertFalse(budgeted.toString().contains("sk-example"))
    }

    @Test fun explicitVoiceMuteIsAnImmediateLocalControl() {
        assertEquals(SpokenCallControl.MUTE, callControl("ปิดไมค์"))
        assertEquals(SpokenCallControl.NONE, callControl("ผมต้องปิดไมค์ยังไง"))
    }
}
