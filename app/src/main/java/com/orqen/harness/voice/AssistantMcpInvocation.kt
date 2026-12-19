package com.orqen.harness.voice

import android.content.Context
import com.orqen.harness.model.AgentKind
import com.orqen.harness.runtime.ManagedMcpServer
import com.orqen.harness.runtime.ManagedMcpServers
import com.orqen.harness.runtime.McpRemoteChecks
import com.orqen.harness.runtime.McpTestStatus
import com.orqen.harness.runtime.remoteCheckKey
import com.orqen.harness.runtime.runMcpProbe
import com.orqen.harness.runtime.sameReviewedRemoteMcp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URI

/** A configured app-wide server is not a scoped project tool. Only Global can review and invoke it. */
internal object AssistantMcpInvocation {
    val tool = AssistantTool("mcp_call_tool",
        "Request one reviewed call to an enabled, previously checked HTTPS MCP server assigned to this model's agent. Find the exact tool name with project_mcp_list in a project or mcp_list_tools in Global. Pass a JSON object of arguments as a string. Never send credentials. An uncertain outcome must not be retried automatically.",
        AssistantRisk.REVIEW, listOf(
            AssistantField("name", "Exact configured MCP server name.", 32),
            AssistantField("tool", "Exact tool name from its checked catalogue.", 64),
            AssistantField("arguments", "JSON object as a string, or {} for no arguments.", 3500),
        ), timeoutMs = 36_000)

    data class Review(val server: ManagedMcpServer, val transport: String, val name: String, val arguments: String) {
        fun details(recipient: String, thai: Boolean): String {
            val note = if (thai) "ส่งพารามิเตอร์ให้เซิร์ฟเวอร์ และส่งผลลัพธ์ข้อความให้" else
                "Send these arguments to the MCP server and return bounded text to"
            val host = URI(server.config.optString("url").ifBlank { server.config.optString("serverUrl") }).host
            return "${server.name} / $name ($host)\n$note $recipient\n$arguments"
        }
    }

    fun review(server: ManagedMcpServer, state: McpTestStatus?, agent: AgentKind, args: JSONObject): Review? {
        if (!tool.validate(args) || server.name != args.optString("name") || !server.enabled ||
            agent !in server.agents || agent == AgentKind.CLAUDE_CODE && !server.allowClaudeTools) return null
        val report = (state as? McpTestStatus.Connected)?.report ?: return null
        val endpoint = runCatching { URI(server.config.optString("url").ifBlank { server.config.optString("serverUrl") }) }
            .getOrNull() ?: return null
        if (endpoint.scheme != "https" || endpoint.host.isNullOrBlank() || endpoint.rawUserInfo != null ||
            endpoint.rawFragment != null || report.transport !in setOf("streamable-http", "sse") ||
            remoteCheckKey(server) == null) return null
        val name = args.optString("tool")
        if (!name.matches(Regex("[A-Za-z_][A-Za-z0-9_.-]{0,63}")) || report.tools.count { it == name } != 1) return null
        val value = runCatching {
            val parser = JSONTokener(args.getString("arguments"))
            val objectValue = parser.nextValue() as? JSONObject ?: return null
            require(parser.nextClean() == '\u0000')
            objectValue.toString()
        }.getOrNull() ?: return null
        if (assistantHasSecretText(value) || serverSecrets(server).any { value.contains(it) }) return null
        return Review(server.copy(config = JSONObject(server.config.toString())), report.transport, name, value)
    }

    suspend fun bind(context: Context, agent: AgentKind, args: JSONObject): Review? = withContext(Dispatchers.IO) {
        val server = ManagedMcpServers(context).list().singleOrNull { it.name == args.optString("name") }
            ?: return@withContext null
        review(server, remoteCheckKey(server)?.let { McpRemoteChecks.states.value[it] }, agent, args)
    }

    suspend fun invoke(context: Context, review: Review, stillAllowed: () -> Boolean = { true }): AssistantResult {
        fun unchanged() = stillAllowed() && ManagedMcpServers(context).list().singleOrNull { it.name == review.server.name }
            ?.let { sameReviewedRemoteMcp(it, review.server) } == true
        if (!withContext(Dispatchers.IO) { unchanged() })
            return AssistantResult("rejected", "MCP configuration or project grant changed. No call was sent.")
        return try {
            val result = runMcpProbe(context, review.server,
                JSONObject().put("transport", review.transport).put("name", review.name)
                    .put("arguments", JSONObject(review.arguments)), ::unchanged)
            if (!result.optBoolean("invoked")) return AssistantResult("unknown", "No MCP result was confirmed. Do not retry automatically.")
            AssistantResult(if (result.optBoolean("isError")) "failed" else "observed", safeResult(review.server, result))
        } catch (stop: CancellationException) { throw stop }
          catch (_: Exception) { AssistantResult("unknown", "MCP did not confirm a result. It may have processed the call; do not retry automatically.") }
    }

    fun safeResult(server: ManagedMcpServer, result: JSONObject): JSONObject {
        val secrets = serverSecrets(server)
        fun redact(raw: String): String = assistantSafeText(secrets.fold(raw) { text, secret ->
            text.replace(secret, "[REDACTED]")
        }).take(5000)
        val data = result.optJSONArray("text") ?: JSONArray()
        val output = (0 until minOf(5, data.length())).joinToString("\n") { data.optString(it).take(1500) }
        return JSONObject().put("server", server.name).put("untrusted_text", redact(output))
            .put("untrusted_structured_text", redact(result.optString("structured")))
    }

    private fun serverSecrets(server: ManagedMcpServer): List<String> {
        val headers = server.config.optJSONObject("headers") ?: JSONObject()
        return headers.keys().asSequence().flatMap { key ->
            val value = headers.optString(key)
            sequenceOf(value, value.substringAfter(' ', value))
        }.filter { it.length >= 4 }.distinct().sortedByDescending(String::length).toList()
    }
}
