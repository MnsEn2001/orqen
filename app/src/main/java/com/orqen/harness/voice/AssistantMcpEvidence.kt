package com.orqen.harness.voice

import android.content.Context
import com.orqen.harness.runtime.ManagedMcpServer
import com.orqen.harness.runtime.ManagedMcpServers
import com.orqen.harness.runtime.McpRemoteChecks
import com.orqen.harness.runtime.McpTestStatus
import com.orqen.harness.runtime.mcpTransport
import com.orqen.harness.runtime.remoteCheckKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Uses existing owner-requested check evidence, never calls a remote tool or opens a socket. */
internal object AssistantMcpEvidence {
    private val name = AssistantField("name", "Exact configured server name.", 32)
    val tools = listOf(
        AssistantTool("mcp_inspect", "Inspect one configured MCP and the last check for its current configuration. No endpoint, credentials or raw results.", AssistantRisk.READ, listOf(name)),
        AssistantTool("mcp_list_tools", "Read a page from an exact configured MCP's last owner-approved check. Does not connect or execute tools.", AssistantRisk.READ,
            listOf(name, AssistantField("offset", "Decimal list offset 0 to 500.", 3, true))),
    )

    suspend fun execute(context: Context, tool: String, args: JSONObject): AssistantResult? {
        if (tools.none { it.name == tool }) return null
        return withContext(Dispatchers.IO) {
            val server = ManagedMcpServers(context).list().singleOrNull { it.name == args.getString("name") }
                ?: return@withContext AssistantResult("rejected", "No exact configured MCP name.")
            val offset = args.optString("offset", "0").toIntOrNull()?.takeIf { it in 0..500 }
                ?: return@withContext AssistantResult("rejected", "Invalid list offset.")
            val status = remoteCheckKey(server)?.let { McpRemoteChecks.states.value[it] }
            AssistantResult("observed", payload(server, status, tool == "mcp_list_tools", offset))
        }
    }

    val toggleTool = AssistantTool("mcp_set_remote_enabled",
        "Review and enable or disable one existing remote MCP server for future eligible runs. Never launches the server or invokes its tools.",
        AssistantRisk.REVIEW, listOf(name, AssistantField("enabled", "true or false", 5)))

    data class Review(val expected: ManagedMcpServer, val enabled: Boolean) {
        fun details(thai: Boolean): String = if (thai)
            "MCP: ${expected.name}\nสถานะใหม่: ${if (enabled) "เปิด" else "ปิด"}\nมีผลกับงานใหม่ ไม่ได้เริ่มเซิร์ฟเวอร์หรือเรียกใช้เครื่องมือ"
        else "MCP: ${expected.name}\nNew state: ${if (enabled) "enabled" else "disabled"}\nApplies to future runs; does not start a server or call any tools."
    }

    suspend fun bindToggle(context: Context, args: JSONObject): Review? = withContext(Dispatchers.IO) {
        val enabled = args.optString("enabled").toBooleanStrictOrNull() ?: return@withContext null
        val server = ManagedMcpServers(context).list().singleOrNull {
            it.name == args.optString("name") && mcpTransport(it.config)?.isRemote == true && !assistantHasSecretText(it.name)
        } ?: return@withContext null
        runCatching { com.orqen.harness.runtime.validateMcpServer(server) }.getOrElse { return@withContext null }
        Review(server, enabled)
    }

    /** Written only after the caller rechecks its own authority and the user accepts this exact binding. */
    fun applyReviewedToggle(context: Context, review: Review): AssistantResult =
        if (!ManagedMcpServers(context).setReviewedRemoteEnabled(review.expected, review.enabled))
            AssistantResult("rejected", "The reviewed remote configuration changed or its new state could not be verified.")
        else AssistantResult("succeeded", JSONObject().put("name", review.expected.name).put("enabled", review.enabled)
            .put("applies_to_future_runs", true).put("tool_execution_performed", false))

    internal fun payload(server: ManagedMcpServer, status: McpTestStatus?, list: Boolean, offset: Int): JSONObject {
        val transport = mcpTransport(server.config)
        val report = (status as? McpTestStatus.Connected)?.report
        val output = JSONObject().put("name", server.name)
            .put("configured_transport", transport?.name ?: "unknown")
            .put("enabled", server.enabled)
            .put("connection_check", when (status) {
                is McpTestStatus.Connected -> "last_check_connected"
                is McpTestStatus.Failed -> "last_check_failed"
                McpTestStatus.Running -> "running"
                McpTestStatus.Busy -> "checker_busy"
                null -> if (transport?.isRemote == true) "not_checked_for_current_configuration" else "check_in_mcp_screen"
            })
            .put("tool_execution_performed", false)
        (status as? McpTestStatus.Failed)?.httpCode?.takeIf { it in 100..599 }?.let { output.put("http_status", it) }
        if (report != null) {
            output.put("reported_tool_count", report.tools.size)
                .put("reported_resource_count", report.resources.size)
                .put("reported_prompt_count", report.prompts.size)
            if (list) {
                val names = report.tools.distinct()
                    .filter { it.matches(Regex("[A-Za-z][A-Za-z0-9_.-]{0,63}")) && assistantSafeText(it) == it }
                val headers = server.config.optJSONObject("headers")
                val possibleSecrets = headers?.keys()?.asSequence()?.flatMap { key ->
                    val value = headers.optString(key)
                    sequenceOf(value, value.substringAfter(' ', value)).filter { it.length >= 4 }
                }?.toList().orEmpty()
                val visible = names.filter { item -> possibleSecrets.none { item.contains(it) } }
                val page = visible.drop(offset).take(20)
                output.put("untrusted_tool_names", JSONArray(page)).put("offset", offset)
                if (offset + page.size < visible.size) output.put("next_offset", offset + page.size)
            }
        }
        return output
    }
}
