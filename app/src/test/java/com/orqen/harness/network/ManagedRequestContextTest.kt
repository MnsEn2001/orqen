package com.orqen.harness.network

import com.orqen.harness.intelligence.ContextSettingsScope
import com.orqen.harness.intelligence.EffectiveContextLimits
import com.orqen.harness.intelligence.ManagedConversationContext
import com.orqen.harness.model.ChatMessage
import com.orqen.harness.model.ProviderProtocol
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ManagedRequestContextTest {
    private val endpoint = "https://example.test/chat/completions"
    private val limits = EffectiveContextLimits(4000, 4000, 500, 500, true, 70, false, ContextSettingsScope.CHAT)

    private fun row(role: String, body: String) = JSONObject().put("role", role).put("content", body)

    private fun call(id: String) = row("assistant", "").put("tool_calls", JSONArray().put(JSONObject().put("id", id)
        .put("function", JSONObject().put("name", "read_file").put("arguments", "{}"))))

    private fun result(id: String, content: String, successful: Boolean) = row("tool", content)
        .put("tool_call_id", id).put("_orqen_successful_read", successful)

    @Test fun wireBudgetKeepsSystemLatestToolsAndErrorsAndDoesNotRewriteTheOriginal() {
        val history = JSONArray().put(row("system", "Stable instructions")).put(row("user", "Keep application ID"))
            .put(call("old")).put(result("old", "ภาษาไทย".repeat(650), true))
            .put(call("error")).put(result("error", "Cannot read requested path", false))
            .put(call("latest")).put(result("latest", "/app/Main.kt", true))
        val tools = JSONArray().put(JSONObject().put("function", JSONObject().put("name", "read_file")))
        val before = history.toString()
        fun prepare() = ManagedRequestContext.prepare(endpoint, "model", ProviderProtocol.OPENAI_CHAT, history, tools, limits)
        val projected = prepare()
        assertTrue(projected.compacted)
        assertFalse(projected.exceeds(limits))
        assertEquals(before, history.toString())
        assertEquals(projected.body.toString(), prepare().body.toString())
        assertFalse(projected.body.toString().contains("_orqen_successful_read"))
        val rows = projected.body.getJSONArray("messages")
        assertEquals("Stable instructions", rows.getJSONObject(0).getString("content"))
        assertEquals("Keep application ID", rows.getJSONObject(1).getString("content"))
        assertEquals("old", rows.getJSONObject(3).getString("tool_call_id"))
        assertEquals("Cannot read requested path", rows.getJSONObject(5).getString("content"))
        assertEquals("/app/Main.kt", rows.getJSONObject(7).getString("content"))
        assertEquals(500, projected.body.getInt("max_tokens"))
        val disabled = ManagedRequestContext.prepare(endpoint, "model", ProviderProtocol.OPENAI_CHAT, history, tools, limits.copy(autoCompact = false))
        assertTrue(disabled.exceeds(limits))
    }

    @Test fun manualAndAutomaticConversationProjectionNeverDeleteUserInstructions() {
        val history = listOf(
            ChatMessage(id = "goal", fromUser = true, text = "ห้ามเปลี่ยนลายเซ็น"),
            ChatMessage(id = "old", fromUser = false, text = "Build failed in Engine.kt"),
            ChatMessage(id = "anchor", fromUser = true, text = "ทำต่อ"),
            ChatMessage(id = "recent", fromUser = false, text = "Testing"),
        )
        val projected = ManagedConversationContext.project(history, limits, 0, "anchor")
        assertEquals(listOf("goal", "anchor", "recent"), projected.retained.map { it.id })
        assertTrue(projected.evidenceBlock().contains("old: Build failed in Engine.kt"))
        assertEquals(4, history.size)
        assertEquals("ห้ามเปลี่ยนลายเซ็น", history[0].text)
    }

    @Test fun nativeCompactionIsOfficialRouteOnlyAndReplaysOpaqueState() {
        val history = JSONArray().put(row("system", "Fixed")).put(row("user", "Earlier"))
            .put(row("assistant", "").put(ManagedToolProtocol.REPLAY,
                JSONArray().put(JSONObject().put("type", "compaction").put("encrypted_content", "opaque"))))
            .put(row("user", "Recent"))
        val native = ManagedRequestContext.prepare("https://api.openai.com/v1/responses", "gpt-5.2",
            ProviderProtocol.OPENAI_RESPONSES, history, JSONArray(), limits)
        assertTrue(native.body.has("context_management"))
        assertEquals(2, native.body.getJSONArray("input").length())
        assertEquals("opaque", native.body.getJSONArray("input").getJSONObject(0).getString("encrypted_content"))
        val proxy = ManagedRequestContext.prepare("https://api.openai.com.example.test/v1/responses", "gpt-5.2",
            ProviderProtocol.OPENAI_RESPONSES, history, JSONArray(), limits)
        assertFalse(proxy.body.has("context_management"))
        assertEquals(3, proxy.body.getJSONArray("input").length())
    }
    private fun responsesCall(id: String) = call(id).put(
        ManagedToolProtocol.REPLAY, JSONArray().put(JSONObject().put("type", "function_call")
            .put("call_id", id).put("name", "read_file").put("arguments", "{}"))
    )

    @Test fun nearBudgetActualInputFeedbackProjectsOldReadsAndCountsTheNewWire() = runBlocking {
        val history = JSONArray().put(row("system", "Workspace policy")).put(row("user", "Preserve application ID"))
            .put(responsesCall("old")).put(result("old", "abcdefghijkl".repeat(500), true))
            .put(responsesCall("latest")).put(result("latest", "Latest source", true))
        val before = history.toString()
        val inputs = mutableListOf<String>()
        val effective = limits.copy(compactThresholdPercent = 50)
        val request = ManagedRequestContext.prepareCounted("https://api.openai.com/v1/responses", "gpt-5.2",
            ProviderProtocol.OPENAI_RESPONSES, history, JSONArray(), effective, counter = {
                inputs += it.toString()
                if (inputs.size == 1) 3900L else 1200L
            })
        assertEquals(2, inputs.size)
        assertTrue(inputs.last().length < inputs.first().length)
        assertTrue(request.request.compacted)
        assertEquals(1200L, request.preflightInput)
        assertFalse(request.request.exceeds(effective, request.preflightInput))
        assertEquals(before, history.toString())
        val unavailable = ManagedRequestContext.prepareCounted("https://api.openai.com/v1/responses", "gpt-5.2",
            ProviderProtocol.OPENAI_RESPONSES, history, JSONArray(), effective, counter = {
                if (it.toString().contains("[Older successful")) null else 3900L
            })
        assertTrue(unavailable.request.exceeds(effective, unavailable.preflightInput))
    }

    @Test fun unknownProxyDoesNotReceiveNativeFieldsOrInputCounting() = runBlocking {
        val history = JSONArray().put(row("system", "Fixed")).put(row("user", "a".repeat(9_000)))
        val request = ManagedRequestContext.prepareCounted("https://proxy.example.test/v1/responses", "gpt-5.2",
            ProviderProtocol.OPENAI_RESPONSES, history, JSONArray(), limits.copy(compactThresholdPercent = 50),
            counter = { error("No capability to call this endpoint") })
        assertNull(request.preflightInput)
        assertFalse(request.request.body.has("context_management"))
    }

    @Test fun exactCountOnlyReusesSamePayloadAndSessionAndCachesFailuresBriefly() = runBlocking {
        var now = 0L
        val cache = ManagedTokenCountCache(clockMillis = { now })
        var successes = 0
        suspend fun sample(session: String, payload: String) =
            cache.count(session, endpoint, payload) { (++successes).toLong() }
        assertEquals(1L, sample("sessionA", "requestA"))
        repeat(3) { assertEquals(1L, sample("sessionA", "requestA")) }
        assertEquals(2L, sample("sessionA", "requestB"))
        assertEquals(3L, sample("sessionB", "requestA"))
        var failures = 0
        suspend fun fail() = cache.count("sessionA", endpoint, "fail") { failures++; null }
        assertNull(fail())
        assertNull(fail())
        assertEquals(1, failures)
        now += 5_001L
        assertNull(fail())
        assertEquals(2, failures)
    }

    @Test fun alternateProviderFallbackEstimatesActualReturnedProtocolPayload() {
        val raw = JSONObject("""{"choices":[{"message":{"content":"ทดสอบ","tool_calls":[{"function":{"arguments":"{}"}}]}}]}""")
        assertTrue(ManagedRequestContext.estimatedOutput(ProviderProtocol.OPENAI_CHAT, raw) > 0)
        assertEquals(0, ManagedRequestContext.estimatedOutput(ProviderProtocol.OPENAI_RESPONSES, raw))
    }

    @Test fun oversizedRecentReadHasAnExplicitExcerptAndKeepsItsPair() {
        val history = JSONArray().put(row("system", "Fixed")).put(row("user", "Inspect the fixture"))
            .put(call("big")).put(result("big", "def count(): return 1\n".repeat(1700), true))
        val before = history.toString()
        val request = ManagedRequestContext.prepare(endpoint, "model", ProviderProtocol.OPENAI_CHAT,
            history, JSONArray(), limits)
        val wire = request.body.getJSONArray("messages")
        assertTrue(request.compacted)
        assertFalse(request.exceeds(limits))
        assertEquals("big", wire.getJSONObject(2).getJSONArray("tool_calls").getJSONObject(0).getString("id"))
        assertEquals("big", wire.getJSONObject(3).getString("tool_call_id"))
        assertTrue(wire.getJSONObject(3).getString("content").contains("Excerpt only"))
        assertEquals(before, history.toString())
    }

    @Test fun neverRetiresAnIncompleteExchangeOrAnOpaqueNativeCheckpoint() {
        val opaque = responsesCall("native")
        opaque.getJSONArray(ManagedToolProtocol.REPLAY).put(JSONObject().put("type", "compaction").put("encrypted_content", "keep-opaque"))
        val history = JSONArray().put(row("system", "Fixed")).put(row("user", "Original"))
            .put(call("missing-result")).put(opaque).put(result("native", "native-result", true))
            .put(call("retire")).put(result("retire", "Output", true))
            .put(call("latest")).put(result("latest", "Newest", true))
        val projected = com.orqen.harness.intelligence.ManagedCompletedHistory.project(history) { false }
        val wire = projected.toString()
        assertTrue(wire.contains("missing-result"))
        assertTrue(wire.contains("keep-opaque"))
        assertTrue(wire.contains("native-result"))
        assertFalse(wire.contains("retire"))
        assertTrue(wire.contains("Newest"))
        assertTrue(wire.contains("Original"))
    }

}
