package com.orqen.harness.runtime

import com.orqen.harness.model.AgentKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class McpRemoteChecksTest {
    private fun remote(headers: JSONObject, host: String = "https://example.test/mcp") =
        ManagedMcpServer("sample", JSONObject().put("url", host).put("headers", headers), setOf(AgentKind.CLAUDE_CODE))

    @Test fun remoteStatusMatchesEndpointAndHeadersButNotLocalExecutable() {
        val a = remote(JSONObject().put("B", "one").put("A", "app-token"))
        val b = remote(JSONObject().put("A", "app-token").put("B", "one"))
        val c = remote(JSONObject().put("A", "rotated").put("B", "one"))
        assertEquals(remoteCheckKey(a), remoteCheckKey(b))
        assertNotEquals(remoteCheckKey(a), remoteCheckKey(c))
        assertNotEquals(remoteCheckKey(a), remoteCheckKey(remote(a.config.getJSONObject("headers"), "https://other.test/mcp")))
        assertFalse(remoteCheckKey(a).toString().contains("app-token"))
        assertNull(remoteCheckKey(a.copy(config = JSONObject().put("command", "example"))))
    }

    @Test fun resultSurvivesUiSubscriberAndDuplicateIsNotExecuted() = runBlocking {
        val registry = McpRemoteCheckRegistry(this, parallelism = 1)
        val key = McpRemoteCheckKey("A", "one")
        val other = McpRemoteCheckKey("B", "one")
        val release = CompletableDeferred<Unit>()
        var probes = 0
        val report = McpConnectionReport(listOf("list"))
        registry.start(key) { probes++; release.await(); report }
        assertEquals(McpTestStatus.Running, registry.states.value[key])
        registry.start(key) { probes++; report }
        registry.start(other) { probes++; report }
        assertEquals(McpTestStatus.Busy, registry.states.value[other])
        release.complete(Unit)
        // A different screen may subscribe after the first observer left; no work is tied to either.
        val refreshed = withTimeout(2_000) { registry.states.first { it[key] is McpTestStatus.Connected } }
        assertEquals(McpTestStatus.Connected(report), refreshed[key])
        assertEquals(1, probes)
    }

    @Test fun removalCancelsProbeAndRawErrorsNeverBecomeUiText() = runBlocking {
        val registry = McpRemoteCheckRegistry(this)
        val key = McpRemoteCheckKey("A", "test")
        val started = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        registry.start(key) {
            try {
                started.complete(Unit)
                awaitCancellation()
            } finally {
                stopped.complete(Unit)
            }
        }
        withTimeout(2_000) { started.await() }
        registry.forget("A")
        withTimeout(2_000) { stopped.await() }
        assertFalse(registry.states.value.containsKey(key))
        assertEquals(McpTestStatus.Failed(401), mcpCheckFailure(IllegalStateException("HTTP 401 Authorization secret")))
        assertEquals(McpTestStatus.Failed(null), mcpCheckFailure(IllegalStateException("Bad secret")))
    }
}
