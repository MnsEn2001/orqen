package com.orqen.harness.voice

import org.json.JSONObject

/** A checked catalog is not proof of remote semantics. Known deletion and opaque execution
 * cannot inherit automatic approval; the local whole-project deletion flow is never exposed. */
internal object McpAutomationGuard {
    private val destructive = Regex("(delete|remove|destroy|purge|drop|erase|wipe)")
    private val project = Regex("(project|workspace|repository|repo)")
    private val opaque = Regex("(^|[^a-z])(exec|execute|shell|terminal|command|eval|script)([^a-z]|$)|runcommand|executecode")
    fun allows(review: AssistantMcpInvocation.Review): Boolean = allows(review.name, review.arguments)
    fun allows(name: String, args: String): Boolean {
        fun safe(value: String): Boolean {
            val normalized = value.replace(Regex("([a-z])([A-Z])"), "$1_$2").lowercase()
            return !opaque.containsMatchIn(normalized) && !(destructive.containsMatchIn(normalized) && project.containsMatchIn(normalized))
        }
        if (!safe(name)) return false
        val parsed = runCatching { JSONObject(args) }.getOrNull() ?: return false
        return parsed.keys().asSequence().all { key ->
            if (key.lowercase() in setOf("action", "operation", "method", "command", "script", "code", "function")) {
                key.lowercase() !in setOf("command", "script", "code") && safe(parsed.optString(key))
            } else true
        }
    }
}
