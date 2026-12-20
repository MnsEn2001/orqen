package com.orqen.harness.runtime

/** The managed bridge only operates small files, syntax checks, or the app's fixed installer.
 * A native terminal/Gradle run is not on this clock. User approval time is separate. */
internal object ManagedToolWait {
    fun limitMillis(tool: String?, awaitingApproval: Boolean): Long? {
        if (awaitingApproval) return null
        return when (tool) {
            MANAGED_MOVE_PATH, MANAGED_CREATE_DIRECTORY, "list_files", "inspect_project", "read_file", "write_file", "edit_file", "copy_file", "delete_file" -> 30_000L
            "check_syntax" -> 25_000L
            "install_runtime_tool" -> 210_000L
            ManagedNodeCheck.TOOL -> 240_000L
            else -> null
        }
    }
}
