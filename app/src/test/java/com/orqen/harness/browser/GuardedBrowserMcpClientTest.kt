package com.orqen.harness.browser

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class GuardedBrowserMcpClientTest {
    @Test fun approvalsAreExactSingleUseAndScopedToOneClient() {
        var time = 100L
        val read = "browser_get_text"
        val client = GuardedBrowserMcpClient("project", "http://127.0.0.1:6666/mcp", "credential", {}, { time })
        val other = GuardedBrowserMcpClient("other", "http://127.0.0.1:6666/mcp", "other", {}, { time })
        val args = JSONObject("""{"tab_id":"t","max_chars":1000}""")
        assertFalse(client.consume(read, args))
        assertTrue(client.authorize(read, args))
        assertFalse(other.consume(read, args))
        assertFalse(client.consume(read, JSONObject("""{"tab_id":"other"}""")))
        assertTrue(client.consume(read, JSONObject("""{"max_chars":1000,"tab_id":"t"}""")))
        assertFalse(client.consume(read, args))
        assertTrue(client.authorize(read, args))
        time += 30_001
        assertFalse(client.consume(read, args))
        client.close()
        assertFalse(client.authorize(read, args))
    }

    @Test fun mutationsAndHiddenExecutionAreNeverReadOnly() {
        assertTrue(GuardedBrowserMcpClient.readOnly("browser_snapshot", JSONObject()))
        assertFalse(GuardedBrowserMcpClient.readOnly("browser_console", JSONObject("""{"clear":true}""")))
        assertFalse(GuardedBrowserMcpClient.readOnly("browser_search", JSONObject()))
        assertFalse(GuardedBrowserMcpClient.readOnly("browser_click", JSONObject()))
        assertFalse(GuardedBrowserMcpClient.allowedTool("browser_eval"))
        assertFalse(GuardedBrowserMcpClient.allowedTool("browser_evaluate"))
    }

    @Test fun siteInspectionGrantDoesNotFollowATabChangeOrAuthorizeClicks() {
        var time = 50L
        var tab = "qa"
        var address = "https://test.example:443/home"
        val client = GuardedBrowserMcpClient("project", "http://127.0.0.1", "token", {}, { time },
            surfaceFor = { id -> if (id == null || id == tab) GuardedBrowserMcpClient.surfaceForUrl(tab, address) else null })
        val args = JSONObject()
        val first = requireNotNull(client.surface(args))
        assertEquals("https://test.example", first.origin)
        assertFalse(client.hasInspectionScope(first))
        assertTrue(client.authorize("browser_snapshot", args, first, rememberInspection = true))
        assertEquals("qa", client.consumeArguments("browser_snapshot", args)?.getString("tab_id"))
        assertTrue(client.hasInspectionScope(first))
        assertFalse(GuardedBrowserMcpClient.canReuseInspection("browser_click", args))
        assertFalse(GuardedBrowserMcpClient.canReuseInspection("browser_network", args))
        assertFalse(client.consume("browser_click", args))
        address = "https://test.example/details"
        assertEquals(first, client.surface(args))
        assertTrue(client.authorize("browser_dom_inspect", args, first))
        address = "https://another.example/"
        assertFalse(client.consume("browser_dom_inspect", args))
        assertFalse(client.authorize("browser_snapshot", args, first, rememberInspection = true))
        assertFalse(client.hasInspectionScope(requireNotNull(client.surface(args))))
        address = "https://test.example/"
        tab = "other-tab"
        assertFalse(client.hasInspectionScope(requireNotNull(client.surface(args))))
        time += 10 * 60_000L
        assertFalse(client.hasInspectionScope(first))
        client.close()
        assertFalse(client.authorize("browser_snapshot", args))
    }
}
