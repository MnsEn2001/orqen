package com.orqen.harness.ui

/** Called only at an observed tool boundary, never at final answer delivery. */
internal object ToolProgressText {
    fun fromPreToolNarration(text: String): String? =
        text.trim().takeIf { prose ->
            prose.isNotEmpty() && prose.length <= 600 &&
                !prose.contains("```") &&
                prose.lineSequence().none { it.startsWith("#") || it.startsWith("|") }
        }
}
