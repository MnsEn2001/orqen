package com.orqen.harness.ui

import com.orqen.harness.model.ChatMessage

internal object ChatTranscriptExport {
    const val LEGACY_WELCOME = "Hi! Tell me what you want to build or change."

    data class Labels(
        val you: String, val ai: String, val welcome: String, val empty: String,
        val activity: String, val finished: String,
    )

    fun isWelcome(message: ChatMessage): Boolean =
        !message.fromUser && message.text == LEGACY_WELCOME

    /** Build a shareable copy of the visible exchange. Never use edit history, attachment paths,
     * model telemetry, or private reasoning. Keep actual timestamps and participant order. */
    fun format(messages: List<ChatMessage>, labels: Labels): String =
        messages.sortedBy { it.createdAt }.mapNotNull { message ->
            val work = message.workItems.filterNot {
                it.recoveryPlanPayload != null || it.title.equals("Think", ignoreCase = true)
            }
            if (message.text.isBlank() && work.isEmpty()) return@mapNotNull null
            buildString {
                val who = if (message.fromUser) labels.you else labels.ai
                append(who).append(" (").append(message.createdAt).append("):")
                if (message.text.isNotBlank()) {
                    append('\n').append(if (isWelcome(message)) labels.welcome else redact(message.text))
                }
                if (work.isNotEmpty()) {
                    append('\n').append(labels.activity).append(':')
                    for (item in work) {
                        append("\n- ").append(redact(item.title))
                        if (item.detail.isNotBlank()) append(": ").append(redact(item.detail))
                    }
                }
                message.completedAt?.takeIf { !message.fromUser }?.let {
                    append('\n').append(labels.finished).append(": ").append(it)
                }
            }
        }.joinToString("\n\n").ifBlank { labels.empty }

    /** Opt-in export of visible run state, without tool args, model reasoning or settings. */
    fun activeRun(active: Boolean, header: String, phase: String, status: String, elapsedSeconds: Long?): String {
        if (!active) return ""
        val safe = redact(status.replace(Regex("""[\r\n]+"""), " ").take(160))
        return buildString {
            append("\n\n").append(header)
            if (phase.isNotBlank()) append("\n- ").append(phase)
            if (elapsedSeconds != null) append(" · ").append(elapsedSeconds).append(" s")
            if (safe.isNotBlank()) append("\n- ").append(safe)
        }
    }

    private val auth = Regex("""(?im)(\b(?:authorization|x-api-key)\s*:\s*(?:(?:basic|bearer)\s+)?)[^\s'",;`]+""")
    private val assigned = Regex("""(?i)(\b(?:[A-Z0-9_]*API[_-]?KEY|[A-Z0-9_]*ACCESS[_-]?TOKEN|[A-Z0-9_]*SECRET|PASSWORD)\s*[=:]\s*)(?:"[^"\n]*"|'[^'\n]*'|[^\s<>,;`]+)""")
    private val known = Regex("""(?i)\b(?:sk-(?:(?:proj|live|ant)-)?[A-Za-z0-9_-]{12,}|oc_sk_[A-Za-z0-9_-]{10,}|gh[pousr]_[A-Za-z0-9]{16,}|github_pat_[A-Za-z0-9_]{16,})\b""")
    private val urlCredential = Regex("""(?i)(https?://)[^\s/@:]+:[^\s/@]+@""")
    private val privateKey = Regex("""(?s)-----BEGIN [A-Z ]*PRIVATE KEY-----.*?-----END [A-Z ]*PRIVATE KEY-----""")

    internal fun redact(text: String): String {
        val mask = "[REDACTED]"
        var result = privateKey.replace(text, mask)
        result = auth.replace(result) { it.groupValues[1] + mask }
        result = assigned.replace(result) { it.groupValues[1] + mask }
        result = known.replace(result, mask)
        return urlCredential.replace(result) { it.groupValues[1] + mask + "@" }
    }
}
