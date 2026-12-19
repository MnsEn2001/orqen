package com.orqen.harness.intelligence

import com.orqen.harness.model.ProviderProtocol
import com.orqen.harness.network.ManagedRequestContext
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AdaptiveReadReplayTest {
    private val body = "fun importantProjectCode() { /* actual source */ }\n".repeat(100)
    private fun call(id: String, path: String = "app.kt") = JSONObject().put("role", "assistant")
        .put("tool_calls", JSONArray().put(JSONObject().put("id", id).put("type", "function")
            .put("function", JSONObject().put("name", "read_file").put("arguments", JSONObject().put("path", path).toString()))))
    private fun result(id: String, content: String = body) =
        JSONObject().put("role", "tool").put("tool_call_id", id).put("content", content)
            .put("_orqen_successful_read", true).put(ManagedReadReuse.HASH, ContextIntelligence.hash(content))

    @Test fun repeatedReadReusesOnlyAFullInRequestAnchor() {
        val original = JSONArray().put(call("first")).put(result("first")).put(call("second")).put(result("second"))
        val projected = ManagedReadReuse.project(original)
        assertEquals(body, projected.getJSONObject(1).getString("content"))
        assertTrue(projected.getJSONObject(3).getString("content").contains("earlier tool result first"))
        assertEquals(body, original.getJSONObject(3).getString("content"))
        assertEquals(projected.toString(), ManagedReadReuse.project(original).toString())
        val compacted = JSONArray().put(original.get(2)).put(original.get(3))
        assertEquals(body, ManagedReadReuse.project(compacted).getJSONObject(1).getString("content"))
    }

    @Test fun newBytesDifferentFilesAndFullModeDoNotReuse() {
        val differing = JSONArray().put(call("a")).put(result("a")).put(call("b", "other.kt")).put(result("b"))
            .put(call("c")).put(result("c", body + "new"))
        assertSame(differing, ManagedReadReuse.project(differing))
        val same = JSONArray().put(call("a")).put(result("a")).put(call("b")).put(result("b"))
        assertSame(same, ManagedReadReuse.project(same, IntelligenceConfig(level = OutputLevel.FULL)))
    }

    @Test fun apexieWireUsesStablePrefixAndDoesNotInventCacheOptions() {
        val endpoint = "https://api.apexie.online/v1/chat/completions"
        val protocol = ProviderProtocol.OPENAI_CHAT
        val model = "gpt-6.2-astra"
        val system = JSONObject().put("role","system").put("content","Stable project rules")
        val earlier = JSONArray().put(system).put(call("a")).put(result("a"))
        val later = JSONArray(earlier.toString()).put(call("b")).put(result("b"))
        val limits = ContextLimitResolver.resolve(model, ContextSettingsSnapshot.DEFAULT)
        val a = ManagedRequestContext.prepare(endpoint,model,protocol,earlier,JSONArray(),limits)
        val b = ManagedRequestContext.prepare(endpoint,model,protocol,later,JSONArray(),limits)
        val bMessages = b.body.getJSONArray("messages")
        for (i in 0 until earlier.length()) assertEquals(a.body.getJSONArray("messages").get(i).toString(), bMessages.get(i).toString())
        assertFalse(b.body.has("prompt_cache_key"))
        assertFalse(b.body.has("context_management"))
        assertFalse(bMessages.getJSONObject(4).has(ManagedReadReuse.HASH))
        assertTrue(bMessages.getJSONObject(4).getString("content").length < body.length)
    }

    @Test fun unknownCacheIsNotAMissAndCostsRemainSeparate() {
        val unknown = ApiRequestTelemetry(1, inputTokens = 1000, outputTokens = 40, reasoningTokens = 20,
            dataSource = UsageDataSource.PROVIDER_REPORTED)
        val measured = ApiRequestTelemetry(2, inputTokens = 80, outputTokens = 50, cacheReadTokens = 20,
            actualCostUsd = 0.01, estimatedCostUsd = 0.02)
        assertEquals(CacheStatus.NONE, unknown.cacheStatus)
        assertEquals(1040L, unknown.totalTokens)
        assertNull(unknown.cacheHitRate)
        assertEquals(CacheStatus.MISS, unknown.copy(cacheReported = true).cacheStatus)
        val turn = TurnTelemetry("x", requestCount = 2, requests = listOf(unknown, measured))
        assertEquals(20.0, turn.cacheHitRate!!, 0.0)
        assertNull(turn.actualCostUsd)
        assertEquals(measured, ApiRequestTelemetry.fromJson(measured.toJson()))
    }
}
