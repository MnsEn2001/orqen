package com.orqen.harness.ui

/** Applies to assistant narration only, never to tool arguments or source files. */
internal object ProjectChatProse {
    const val INSTRUCTION = "Keep chat concise and in plain language. Do not paste source code or code blocks into chat. " +
        "Put implementations into project files using available tools. In read-only chat give recommendations, not code. " +
        "Briefly say what was done, checked, or remains blocked. Never claim unverified work."

    /** Execution only: answer-only chat does not receive an instruction to use tools. */
    const val WORK_STYLE = "For an authorized project task: inspect the smallest relevant area; " +
        "for multi-step work share a short checklist, then execute without waiting for another confirmation. " +
        "Use an existing approved plan if present. Keep the user's changes and avoid unrelated edits. " +
        "Incorporate new instructions into the remaining work without replaying completed actions. " +
        "Check the relevant result with available tools. If a check fails, fix the cause and rerun that check " +
        "instead of restarting the whole task. Say exactly what changed, what was verified, and what you could not verify. " +
        "Never present a plan, a partial change, or an unrun test as a completed result."

    private val opening = Regex("""^([`]{3,}|~{3,})[^\n]*""")
    private val document = Regex("""(?i)^<(!doctype\b|html\b|head\b|body\b|script\b|style\b|div\b|main\b)(?:[^>]*|>)""")
    private val sourceLine = Regex("""^(?:[ 	]{4}|	)(?:<|[{}]|import\s|(?:const|val|var|let|fun|function|class|return)\s|[A-Za-z_]\w*\s*[:=])""")

    fun filter(text: String): String {
        var fence: String? = null
        var documentEnd: String? = null
        val out = StringBuilder()
        for (line in text.lineSequence()) {
            val start = line.trimStart()
            val marker = opening.matchEntire(start)?.groupValues?.get(1)
            if (fence != null) {
                if (marker != null && marker.first() == fence.first() && marker.length >= fence.length &&
                    start.drop(marker.length).isBlank()) fence = null
                continue
            }
            if (documentEnd != null) {
                if (start.contains(documentEnd, ignoreCase = true)) documentEnd = null
                continue
            }
            if (marker != null) {
                fence = marker
                continue
            }
            val tag = document.find(start)?.groupValues?.get(1)?.lowercase()
            if (tag != null) {
                val end = "</${if (tag == "!doctype" || tag == "head" || tag == "body") "html" else tag}>"
                if (!start.contains(end, ignoreCase = true)) documentEnd = end
                continue
            }
            if (start in setOf("`", "``", "~", "~~", "<", "<!")) continue
            if (sourceLine.containsMatchIn(line)) continue
            out.appendLine(line)
        }
        return out.toString().trim().take(3200).let {
            if (text.length > 3200 && it.length == 3200) it.substringBeforeLast(' ', it).trimEnd() + "…"
            else it
        }
    }
}
