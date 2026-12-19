package com.orqen.harness.runtime

/** Journal replay restores evidence, never executes a tool. Unknown native effects fail closed. */
internal object RunReplaySafety {
    private val observations = setOf("read", "read_file", "list_files", "inspect_project", "glob", "grep")
    fun isObservationTool(tool: String): Boolean = tool.trim().lowercase() in observations

    fun hasUnresolvedNativeMutation(events: List<DurableAgentEvent>): Boolean {
        val pending = mutableMapOf<Pair<String, String>, String>()
        events.sortedBy { it.sequence }.forEach { event ->
            val call = event.toolCallId ?: return@forEach
            val key = event.sessionId to call
            when (event.kind) {
                "tool_started" -> pending[key] = event.payload.trim().lowercase()
                "tool_completed" -> pending.remove(key)
            }
        }
        return pending.values.any { !isObservationTool(it) }
    }
}
