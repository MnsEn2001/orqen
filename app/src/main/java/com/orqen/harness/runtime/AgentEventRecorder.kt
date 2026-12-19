package com.orqen.harness.runtime

import com.orqen.harness.model.RuntimeEvent
import java.util.UUID
import org.json.JSONArray

/** Correlates tool start/result when a legacy bridge only supplies a tool name. */
internal class AgentEventRecorder(val key: DurableRunKey) {
    private val pending = mutableMapOf<Pair<String, String>, ArrayDeque<String>>()
    private val lastApproval = mutableMapOf<Pair<String, String>, String>()

    @Synchronized
    fun describe(event: RuntimeEvent, answer: String?): AgentJournalEntry? {
        val session = event.sessionId
        var tool: String? = null
        var terminal: String? = null
        var dedup = UUID.randomUUID().toString()
        var body = ""
        var changedFiles = false
        val kind = when (event) {
            is RuntimeEvent.SessionStarted -> {
                // A retired bridge's unresolved tools cannot be matched to a newer leg.
                pending.clear()
                lastApproval.clear()
                dedup = "start:$session"
                "session_started"
            }
            is RuntimeEvent.ToolRequested -> {
                if (lastApproval.size >= 128) lastApproval.clear()
                tool = event.request.approvalId
                lastApproval[session to event.request.toolName] = tool
                body = redactSecrets(event.request.toolName)
                dedup = "approval_requested:$session:$tool"
                "approval_requested"
            }
            is RuntimeEvent.ToolApproved -> {
                tool = event.approvalId
                dedup = "approval_decided:$session:$tool"
                "approval_granted"
            }
            is RuntimeEvent.ToolRejected -> {
                tool = event.approvalId
                dedup = "approval_decided:$session:$tool"
                "approval_denied"
            }
            is RuntimeEvent.ToolStarted -> {
                val id = lastApproval.remove(session to event.toolName) ?: UUID.randomUUID().toString()
                val queue = pending.getOrPut(session to event.toolName) { ArrayDeque() }
                if (queue.size >= 64) queue.removeFirst()
                queue.addLast(id)
                tool = id
                body = redactSecrets(event.toolName)
                "tool_started"
            }
            is RuntimeEvent.ToolCompleted -> {
                tool = pending[session to event.toolName]?.removeFirstOrNull()
                    ?: lastApproval.remove(session to event.toolName)
                    ?: UUID.randomUUID().toString()
                body = redactSecrets(event.toolName)
                dedup = "tool_completed:$session:$tool"
                "tool_completed"
            }
            is RuntimeEvent.FilesChanged -> {
                changedFiles = event.paths.isNotEmpty()
                body = JSONArray(event.paths.asSequence().take(96).map(::redactSecrets).toList()).toString()
                "files_changed"
            }
            is RuntimeEvent.SessionCompleted -> {
                terminal = "model_completed"
                dedup = "terminal"
                "model_completed"
            }
            is RuntimeEvent.SessionFailed -> {
                terminal = if (event.reason.equals("Stopped by user", ignoreCase = true)) "cancelled" else "failed"
                dedup = "terminal"
                body = redactSecrets(event.reason)
                terminal
            }
            else -> return null // No token-by-token writes, logs, reasoning, tool input or credentials.
        }
        return AgentJournalEntry(kind, body, tool, terminal, dedup, changedFiles,
            answer.takeIf { terminal != null }?.let(::safeAnswer))
    }

    companion object {
        private val extraSecrets = listOf(
            Regex("""-----BEGIN [^-\r\n]*PRIVATE KEY-----[\s\S]*?(?:-----END [^-\r\n]*PRIVATE KEY-----|$)"""),
            Regex("""\b(?:gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{25,}|AKIA[A-Z0-9]{16})\b"""),
            Regex("""https?://[^\s@/]+:[^\s@/]+@"""),
        )
        fun safeAnswer(answer: String): String {
            val limit = 120_000
            var safe = redactPersistedText(answer.takeLast(limit), limit)
            extraSecrets.forEach { safe = it.replace(safe, "[redacted]") }
            return safe
        }
    }
}

internal data class AgentJournalEntry(
    val kind: String, val payload: String, val toolCallId: String?, val terminal: String?,
    val dedup: String, val changedFiles: Boolean, val answer: String?,
)
