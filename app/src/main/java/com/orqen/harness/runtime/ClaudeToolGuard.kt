package com.orqen.harness.runtime

import java.io.File
import org.json.JSONArray
import org.json.JSONObject

internal object ClaudeToolGuard {
    /** Canonical host checks prevent writes outside the current project's mount and to agent config. */
    fun category(
        tool: String, command: String?, paths: List<String>, guestRoot: String, workspace: File,
        writeContent: String? = null, replaces: String? = null, replacement: String? = null, replaceAll: Boolean = false,
    ): PermissionCategory? = when (tool) {
        "Bash" -> command?.takeIf { it.isNotBlank() && it.length <= 4096 }
            ?.let {
                val pathsToInspect = PermissionPolicy.inspectShellPaths(it)
                if (pathsToInspect?.any { path -> !isWorkspacePath(path, guestRoot, workspace) } == true) null
                else PermissionPolicy.categoriseCommand(it)
            }
        "Read", "Grep" -> PermissionCategory.FILE_READ.takeIf {
            // Recursive content search could read ignored credentials, so use a known source file.
            paths.size == 1 && isWorkspacePath(paths.single(), guestRoot, workspace) &&
                (tool == "Read" || workspaceTarget(paths.single(), guestRoot, workspace).isFile)
        }
        "Glob", "LS" ->
            PermissionCategory.FILE_READ.takeIf { paths.all { isWorkspacePath(it, guestRoot, workspace) } }
        "Write", "Edit", "NotebookEdit", "MultiEdit" -> when {
            paths.isEmpty() || !paths.all { isWorkspacePath(it, guestRoot, workspace) } -> null
            tool == "Write" && paths.any {
                val file = File(workspace, it.removePrefix("$guestRoot/"))
                // A wholesale overwrite can erase user data even if the replacement isn't blank.
                file.isFile && file.length() > 0L
            } -> PermissionCategory.FILE_DELETE
            tool == "MultiEdit" || tool == "NotebookEdit" || replaceAll -> PermissionCategory.FILE_DELETE
            tool == "Edit" && (replacement?.isBlank() == true ||
                replaces.orEmpty().length >= 64 && replacement.orEmpty().length * 2 < replaces.orEmpty().length) -> PermissionCategory.FILE_DELETE
            else -> PermissionCategory.FILE_WRITE
        }
        "WebSearch", "WebFetch" -> PermissionCategory.BROWSER_ACTION
        "TodoWrite", "TaskCreate", "TaskUpdate", "TaskList", "TaskGet", "TaskOutput", "AskUserQuestion" -> PermissionCategory.FILE_READ
        // Native subagents, executables and MCP servers may perform hidden follow-up effects.
        else -> null
    }

    /** Exact project-relative target and operation; no contents, terminal commands or credentials. */
    fun rememberedWriteScope(tool: String, paths: List<String>, guestRoot: String, workspace: File): String? {
        val path = paths.singleOrNull()?.takeIf { tool == "Edit" && isWorkspacePath(it, guestRoot, workspace) } ?: return null
        val root = workspace.canonicalFile.toPath()
        val target = File(workspace, path.removePrefix("$guestRoot/")).toPath().toAbsolutePath().normalize()
        val real = runCatching { File(workspace, path.removePrefix("$guestRoot/")).canonicalFile.toPath() }.getOrNull()
        if (target != real || !target.startsWith(root) || !target.toFile().isFile) return null
        val relative = root.relativize(target).toString()
        if (relative.isBlank() || relative.length > 240 || relative.any(Char::isISOControl)) return null
        return "Edit: $relative"
    }

    private fun isWorkspacePath(value: String, guestRoot: String, workspace: File): Boolean {
        val relative = if (value.startsWith('/')) {
            if (value == guestRoot) "" else value.takeIf { it.startsWith("$guestRoot/") }
                ?.removePrefix("$guestRoot/") ?: return false
        } else value
        if (relative.any { it == '\u0000' } || relative.split('/').any { it == ".." || ProtectedProjectPath.isProtected(it) }) return false
        return runCatching {
            val root = workspace.canonicalFile.toPath()
            val target = root.resolve(relative).normalize()
            val canonical = target.toFile().canonicalFile.toPath()
            target.startsWith(root) && target == canonical
        }.getOrDefault(false)
    }

    private fun workspaceTarget(path: String, guestRoot: String, workspace: File): File =
        File(workspace, if (path == guestRoot) "" else path.removePrefix("$guestRoot/"))

    fun settings(hookPath: String): JSONObject = JSONObject()
        .put("disableAllHooks", false)
        .put("allowManagedHooksOnly", true)
        .put("permissions", JSONObject().put("defaultMode", "default").put("disableBypassPermissionsMode", "disable"))
        .put("hooks", JSONObject().put("PreToolUse", JSONArray().put(JSONObject().put("matcher", "")
            .put("hooks", JSONArray().put(JSONObject()
                .put("type", "command").put("command", hookPath).put("timeout", 130))))))

    // A tool can proceed only with a per-invocation Android response. No Python or npm required.
    // Exit 2 is Claude's blocking hook status; a missing response, malformed state or timeout denies.
    val hookScript: String = """
        #!/bin/sh
        deny() { printf '%s\n' 'Orqen did not approve this tool call.' >&2; exit 2; }
        session="${'$'}{ORQEN_PERMISSION_SESSION:-}"
        case "${'$'}session" in ''|*[!a-f0-9-]*) deny ;; esac
        base=${'$'}(/bin/mktemp "/pocket-bridge/${'$'}session.XXXXXXXX") || deny
        cleanup() { /bin/rm -f -- "${'$'}base" "${'$'}base.request" "${'$'}base.response"; }
        trap cleanup EXIT
        trap deny HUP INT TERM
        /bin/cat > "${'$'}base" || deny
        /bin/mv -- "${'$'}base" "${'$'}base.request" || deny
        n=0
        while [ "${'$'}n" -lt 120 ]; do
            if [ -f "${'$'}base.response" ]; then
                answer=${'$'}(/bin/cat "${'$'}base.response") || deny
                [ "${'$'}answer" = allow ] || deny
                printf '%s\n' '{"hookSpecificOutput":{"hookEventName":"PreToolUse","permissionDecision":"allow"}}'
                exit 0
            fi
            n=${'$'}((n+1))
            /bin/sleep 1 || deny
        done
        deny
    """.trimIndent() + "\n"
}
