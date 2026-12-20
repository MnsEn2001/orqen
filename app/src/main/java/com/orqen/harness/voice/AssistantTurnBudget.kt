package com.orqen.harness.voice

import org.json.JSONObject

/** Bounded work and semantic deduplication, independent of provider tool call IDs. */
internal class AssistantTurnBudget(
    private val maxToolCalls: Int = 14,
    private val maxChanges: Int = 3,
    private val maximum: Boolean = false,
) {
    private var attemptedCalls = 0
    private val changedResources = linkedSetOf<String>()
    private val recentReads = mutableMapOf<String, AssistantResult>()

    fun enter(tool: AssistantTool, args: JSONObject): AssistantResult? {
        if (++attemptedCalls > maxToolCalls)
            return AssistantResult("rejected", "This turn has reached its tool limit. Ask the user to continue if needed.")
        if (tool.risk.isWrite()) {
            // Start/resume/stop the same exact chat only once per turn, even if rephrased.
            val resources = when {
                maximum && (tool.name in AssistantDirectProjectTools.names || tool.name == "mcp_call_tool") ->
                    setOf(signature(tool, args))
                maximum && tool.name in setOf("project_start_task", "project_resume_task", "project_request_stop") ->
                    setOf("task:" + args.optString("project_id") + ":" + args.optString("chat_id"))
                tool.name.startsWith("project_") ->
                    setOf("project:" + args.optString("project_id"))
                tool.name.startsWith("settings_") ->
                    AssistantSettings.affectedKeys(tool.name, args).map { "setting:$it" }.toSet()
                else -> setOf(tool.name.substringBefore('_') + ":" + args.optString("name", args.optString("project_id")))
            }
            if (resources.any { it in changedResources })
                return AssistantResult("rejected", "This operation was already proposed for the same target in this turn. Do not retry automatically.")
            if (resources.isEmpty() || changedResources.size + resources.size > maxChanges)
                return AssistantResult("rejected", "This turn reached its change limit or has invalid targets.")
            changedResources += resources
            recentReads.clear()
        }
        return if (cacheable(tool)) recentReads[signature(tool, args)] else null
    }

    fun record(tool: AssistantTool, args: JSONObject, result: AssistantResult) {
        if (cacheable(tool) && result.status == "succeeded") recentReads[signature(tool, args)] = result
    }

    private fun cacheable(tool: AssistantTool): Boolean = tool.name in setOf("settings_list", "settings_validate",
        "settings_get_defaults", "device_info", "project_list")

    private fun signature(tool: AssistantTool, args: JSONObject) = tool.name + ":" +
        args.keys().asSequence().sorted().joinToString(",") { JSONObject.quote(it) + ":" + JSONObject.quote(args.getString(it)) }
}

/** Bounded adaptive envelope; measured/estimated processed tokens are separate from billing. */
internal data class AssistantExecutionBudget(val exchanges: Int, val toolCalls: Int, val changes: Int,
                                             val timeoutMillis: Long, val processedTokenCeiling: Long) {
    companion object {
        fun choose(textSize: Int, historyCount: Int, contextLimit: Long, hasTools: Boolean, maximum: Boolean = false): AssistantExecutionBudget {
            if (!hasTools) return AssistantExecutionBudget(1, 0, 0, 45_000, 32_000)
            if (maximum) return AssistantExecutionBudget(14, 36, 16, 300_000, (contextLimit * 3).coerceIn(48_000, 360_000))
            val complex = textSize > 620 || textSize > 260 && historyCount > 8
            val max = if (complex) 9 else if (textSize > 100 || historyCount > 3) 7 else 5
            return AssistantExecutionBudget(max, if (complex) 22 else 14, if (complex) 5 else 3,
                if (complex) 235_000 else 160_000, (contextLimit * 2).coerceIn(24_000, 260_000))
        }
    }
}
