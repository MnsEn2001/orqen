package com.orqen.harness.runtime

/**
 * Describes schemas registered for this run, not permission or proof a tool
 * succeeded. Smaller plan groups can temporarily hide registered tools.
 */
internal class ManagedWorkspaceCapabilities(
    names: Set<String>,
    readOnly: Boolean,
    fileOnly: Boolean,
) {
    val lane = when {
        readOnly -> "workspace survey"
        fileOnly -> "scoped workspace files"
        else -> "managed project work"
    }
    val enabled = setOf("list_files", "read_file", "search_code", "write_file", "edit_file", "copy_file",
        "move_path", "create_directory", "check_syntax", "verify_godot", "install_runtime_tool",
        ManagedNodeCheck.TOOL, "project_mcp_list", "mcp_call_tool")
        .intersect(names).filterNot { readOnly && it !in setOf("list_files", "read_file", "search_code") }
        .sorted()

    fun note(): String = "Lane: $lane. Registered tools: " +
        enabled.ifEmpty { listOf("no file tools for this run") }.joinToString() +
        ". This route has no general-purpose shell or git command. Registered tools still obey live project permissions." +
        if ("project_mcp_list" in enabled && "mcp_call_tool" in enabled)
            " Project MCP is available via the granted tool catalogue; availability is not permission or successful execution."
        else " Project MCP is not enabled for this run. Full Access does not add a server or a project grant."

    fun instructions(): String = " ${note()} A tool group request cannot grant a missing capability. " +
        (if (ManagedNodeCheck.TOOL in enabled)
            " Use run_project_check to request one approved TypeScript or Vitest check; no unrestricted shell. "
        else "") +
        if ("move_path" in enabled)
            "For a requested move or rename, use move_path and check the destination exists and the source is absent. " +
                "A written script, copied file, or plan is not evidence that anything moved. If a required move, Git, build, or test capability is unavailable, report it as blocked with the specific missing operation."
        else "For a requested move, Git command, build, or test that this lane cannot perform, explicitly report the missing capability. A written script or plan is not evidence it ran."
}
