package com.orqen.harness.runtime

import com.orqen.harness.model.AgentKind
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class ManagedMcpServersTest {

    @Test
    fun parsesAutoStreamableHttpLegacySseAndStdioTransports() {
        assertEquals(
            McpTransport.AUTO,
            mcpTransport(JSONObject().put("url", "https://mcp.example.com/mcp")),
        )
        assertEquals(
            McpTransport.AUTO,
            mcpTransport(JSONObject().put("type", "auto").put("url", "https://mcp.example.com/mcp")),
        )
        assertEquals(
            McpTransport.HTTP,
            mcpTransport(JSONObject().put("type", "streamable-http").put("url", "https://mcp.example.com/mcp")),
        )
        assertEquals(
            McpTransport.SSE,
            mcpTransport(JSONObject().put("type", "sse").put("url", "https://mcp.example.com/sse")),
        )
        assertEquals(
            McpTransport.STDIO,
            mcpTransport(JSONObject().put("type", "stdio").put("command", "npx")),
        )
    }

    @Test
    fun importsMcpServersJsonWithLegacySseAndServerUrl() {
        val json = """
            {
              "mcpServers": {
                "legacy-sse": {
                  "type": "sse",
                  "url": "https://mcp.example.com/sse",
                  "headers": { "Authorization": "Bearer test-token" }
                },
                "auto-remote": {
                  "serverUrl": "https://mcp.example.com/mcp"
                }
              }
            }
        """.trimIndent()
        val imported = importMcpServers(json, setOf(AgentKind.CLAUDE_CODE))
        assertEquals(2, imported.size)
        val sse = imported.first { it.name == "legacy-sse" }
        assertEquals(McpTransport.SSE, mcpTransport(sse.config))
        assertEquals("sse", buildProbeConfig(sse.config).getString("type"))

        val autoRemote = imported.first { it.name == "auto-remote" }
        assertEquals(McpTransport.AUTO, mcpTransport(autoRemote.config))
        assertEquals("auto", buildProbeConfig(autoRemote.config).getString("type"))
    }

    @Test
    fun nativeMcpConfigMapsSseForClaudeAndDeepSeek() {
        val config = JSONObject()
            .put("type", "sse")
            .put("url", "https://mcp.example.com/sse")
        val claude = nativeMcpConfig(AgentKind.CLAUDE_CODE, config)
        assertNotNull(claude)
        assertEquals("sse", claude!!.getString("type"))

        val dsh = nativeMcpConfig(AgentKind.DEEPSEEK_HARNESS, config)
        assertNotNull(dsh)
        assertEquals("sse", dsh!!.getString("transport"))
    }

    @Test
    fun rejectsInsecureRemotePlainHttpEndpoint() {
        val insecure = ManagedMcpServer(
            name = "bad-http",
            config = JSONObject().put("type", "auto").put("url", "http://example.com/mcp"),
            agents = setOf(AgentKind.CLAUDE_CODE),
        )
        var failed = false
        try {
            validateMcpServer(insecure)
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue("Expected plain http:// remote endpoint to be rejected", failed)
    }

    @Test
    fun importsAWholeBatchDisabledWithoutOverwritingOrTrustingScripts() {
        val agents = setOf(AgentKind.CLAUDE_CODE)
        val existing = ManagedMcpServer("old", JSONObject("""{"url":"https://example.org/mcp"}"""), agents)
        val preview = previewMcpImport(
            """{"mcpServers":{"OLD":{"url":"https://new.example.org/mcp"},"local":{"command":"node"},"new":{"url":"https://example.org/sse","disabled":false}}}""",
            agents,
            listOf(existing),
        )
        assertEquals(listOf("OLD"), preview.existingNames)
        assertEquals(setOf("local", "new"), preview.new.map { it.name }.toSet())
        preview.new.forEach {
            assertFalse(it.enabled)
            assertFalse(it.allowClaudeTools)
        }
    }

    @Test
    fun exportsSafeRemoteUrlsWithoutOpaquePathsOrTokensAndCanRoundTripFullJson() {
        val agents = setOf(AgentKind.CLAUDE_CODE)
        val servers = importMcpServers(
            """{"mcpServers":{"remote":{"type":"http","url":"https://example.org/mcp?token=private-query","headers":{"X-Custom":"private-header"}},"opaque":{"url":"https://example.org/private-path"},"local":{"command":"node","args":["private-argument"],"env":{"SECRET":"private-env"}}}}""",
            agents,
        )
        val safe = exportMcpServers(servers)
        assertFalse(safe.contains("private-"))
        val remotes = importMcpServers(safe, agents).associateBy { it.name }
        assertEquals(setOf("remote", "opaque"), remotes.keys)
        assertEquals("https://example.org/mcp", remotes.getValue("remote").config.getString("url"))
        assertEquals("https://example.org", remotes.getValue("opaque").config.getString("url"))
        val full = importMcpServers(exportMcpServers(servers, includeSensitive = true), agents).associateBy { it.name }
        assertEquals("private-header", full.getValue("remote").config.getJSONObject("headers").getString("X-Custom"))
        assertEquals("private-env", full.getValue("local").config.getJSONObject("env").getString("SECRET"))
        assertTrue(full.values.none { it.enabled })
    }
}
