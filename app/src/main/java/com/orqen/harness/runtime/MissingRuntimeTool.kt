package com.orqen.harness.runtime

/** Recognise shell diagnostics, not requests or arbitrary model narration. */
internal object MissingRuntimeTool {
    private val shellTools = setOf("bash", "shell", "terminal", "run_terminal_cmd", "exec_command")
    private val pythonMissing = Regex(
        """(?im)^\s*(?:/[^:\n ]+|bash|sh|zsh|env)(?::\s*(?:line\s+)?\d+)?\s*:\s*(?:python3|python|pip3)\s*:\s*(?:command not found|not found)(?:\s|$)""",
    )

    fun needsPython(tool: String, output: String): Boolean =
        tool.lowercase() in shellTools && pythonMissing.containsMatchIn(output.take(4096))
}
