package com.orqen.harness.runtime

import com.orqen.harness.ui.ProjectChatProse
import com.orqen.harness.ui.ToolProgressText

/** Only ordinary assistant message content can enter this presentation lane. */
internal class ManagedPublicProgress {
    private val shown = hashSetOf<String>()

    companion object { const val EVENT_TITLE = "Orqen public work update" }

    fun take(assistantContent: String?): String? {
        val visible = ToolProgressText.fromPreToolNarration(assistantContent.orEmpty()) ?: return null
        if (shown.size >= 12 || visible.startsWith("<") || visible.startsWith("{") ||
            visible.startsWith("[{") || visible.startsWith("Thinking:", true) ||
            visible.startsWith("Reasoning:", true)) return null
        val prose = redactSecrets(ProjectChatProse.filter(visible)).trim()
        return prose.takeIf { it.isNotBlank() && shown.add(it) }
    }
}
