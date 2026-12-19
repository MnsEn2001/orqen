package com.orqen.harness.runtime

import android.content.Context
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

internal data class McpConnectionReport(
    val tools: List<String>,
    val resources: List<String> = emptyList(),
    val prompts: List<String> = emptyList(),
    val transport: String = "",
    val protocolVersion: String = "",
    val serverName: String = "",
    val capabilities: List<String> = emptyList(),
    /** `bearer`, `custom` or `none` — never the credential itself. */
    val authStatus: String = "",
)

internal suspend fun testMcpConnection(context: Context, server: ManagedMcpServer): List<String> =
    testMcpConnectionDetailed(context, server).tools

internal suspend fun testMcpConnectionDetailed(context: Context, server: ManagedMcpServer): McpConnectionReport {
    val result = runMcpProbe(context, server)
    return McpConnectionReport(
        tools = result.optJSONArray("tools").toStringList(),
        resources = result.optJSONArray("resources").toStringList(),
        prompts = result.optJSONArray("prompts").toStringList(),
        transport = result.optString("transport"),
        protocolVersion = result.optString("protocolVersion"),
        serverName = result.optString("serverName"),
        capabilities = result.optJSONArray("capabilities").toStringList(),
        authStatus = result.optString("authStatus"),
    )
}

internal suspend fun runMcpProbe(context: Context, server: ManagedMcpServer,
    approvedCall: JSONObject? = null, stillAuthorized: () -> Boolean = { true }): JSONObject =
    withContext(Dispatchers.IO) {
        validateMcpServer(server)
        if (approvedCall != null) require(server.enabled && mcpTransport(server.config)?.isRemote == true)
        val installer = RuntimeInstaller(context)
        val runtime = installer.installedRuntime()
        val job = Files.createTempDirectory(context.cacheDir.toPath(), "mcp-test-").toFile()
        try {
            context.assets.open("mcp/probe.cjs").use { input ->
                File(job, "probe.cjs").outputStream().use { input.copyTo(it) }
            }
            File(job, "server.json").writeText(buildProbeConfig(server.config).toString())
            if (approvedCall != null) File(job, "approved-call.json").writeText(approvedCall.toString())
            val output = File(job, "output")
            check(stillAuthorized())
            val process = installer.process(
                runtime.proot, runtime.rootfs, job, emptyMap(),
                listOf("/usr/local/bin/node", "/workspace/probe.cjs", "/workspace/server.json") +
                    (if (approvedCall != null) listOf("/workspace/approved-call.json") else emptyList()),
                outputFile = output, emulateHardLinks = false, prepareAgentWorkspace = false,
                bindAgentBridge = approvedCall == null,
            )
            try {
                process.outputStream.close()
                check(withTimeoutOrNull(25_000) {
                    while (process.isAlive) {
                        check(stillAuthorized())
                        check(output.length() <= 256 * 1024) { "The MCP test returned too much output." }
                        delay(75)
                    }
                    true
                } == true) { "The MCP connection timed out." }
                check(stillAuthorized())
                check(output.isFile && output.length() <= 256 * 1024) { "The MCP test returned an invalid result." }
                val result = output.useLines { lines ->
                    lines.mapNotNull { runCatching { JSONObject(it) }.getOrNull() }.lastOrNull()
                } ?: error("Could not start the MCP connection test.")
                check(!result.has("error")) { result.optString("error") }
                result
            } finally {
                if (process.isAlive) process.destroyForcibly()
            }
        } finally {
            job.deleteRecursively()
        }
    }

internal fun buildProbeConfig(config: JSONObject): JSONObject {
    val copy = JSONObject(config.toString())
    val transport = mcpTransport(copy)
    val endpoint = copy.optString("url").ifBlank { copy.optString("serverUrl") }
    when (transport) {
        McpTransport.AUTO -> copy.put("type", "auto").put("url", endpoint)
        McpTransport.HTTP -> copy.put("type", "http").put("url", endpoint)
        McpTransport.SSE -> copy.put("type", "sse").put("url", endpoint)
        McpTransport.STDIO -> copy.put("type", "stdio")
        null -> Unit
    }
    return copy
}

private fun JSONArray?.toStringList(): List<String> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
