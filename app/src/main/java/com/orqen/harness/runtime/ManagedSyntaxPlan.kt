package com.orqen.harness.runtime

/**
 * Fixed parser invocations, never a model-supplied command. Run only on a single copied file
 * outside the project with no package.json, startup scripts, task/plugin code or module imports.
 */
internal data class ManagedSyntaxPlan private constructor(val extension: String) {
    val fileName get() = "check.$extension"
    val command: List<String> get() = when (extension) {
        "js", "mjs", "cjs" -> listOf("/usr/local/bin/node", "--check", "/workspace/$fileName")
        "py" -> listOf("/usr/bin/python3", "-I", "-S", "-c",
            "import ast,sys; ast.parse(open(sys.argv[1], 'rb').read(), filename=sys.argv[1])",
            "/workspace/$fileName")
        "json" -> listOf("/usr/bin/python3", "-I", "-S", "-c",
            "import json,sys; json.load(open(sys.argv[1], 'rb'), parse_constant=lambda v: sys.exit('invalid JSON constant'))",
            "/workspace/$fileName")
        else -> error("Unsupported syntax check")
    }
    companion object {
        const val GODOT_UNAVAILABLE = "check_syntax cannot parse Godot files. Use verify_godot for a project check and real local headless evidence."
        fun isGodotPath(path: String): Boolean =
            path.endsWith(".gd", ignoreCase = true) || path.endsWith(".tscn", ignoreCase = true)

        const val KOTLIN_UNAVAILABLE = "check_syntax does not support Kotlin; use the verified Gradle/Android build."
        fun isKotlinPath(path: String): Boolean =
            path.endsWith(".kt", ignoreCase = true) || path.endsWith(".kts", ignoreCase = true)

        fun forPath(path: String): ManagedSyntaxPlan {
            val extension = path.substringAfterLast('/').substringAfterLast('.', "")
            require(extension in setOf("js", "mjs", "cjs", "py", "json")) { "No parser for this file type." }
            return ManagedSyntaxPlan(extension)
        }
    }
}
