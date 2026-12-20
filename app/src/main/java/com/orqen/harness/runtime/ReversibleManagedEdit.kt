package com.orqen.harness.runtime

import com.orqen.harness.data.CheckpointFileEffect

/** Exact edits may use explicit maximum automation only with a verified local undo copy. */
internal fun canUseReversibleManagedEdit(
    mode: PermissionMode,
    action: ManagedProjectTools.Action,
    allowBackedUpExactEdits: Boolean,
    checkpointCanRestore: (CheckpointFileEffect) -> Boolean,
): Boolean {
    val existingRestorePolicy = mode in setOf(PermissionMode.FULL_AUTO, PermissionMode.FULL_ACCESS) &&
        action.category == PermissionCategory.FILE_DELETE
    val exactEdit = mode == PermissionMode.FULL_ACCESS && allowBackedUpExactEdits &&
        action.category == PermissionCategory.FILE_WRITE && action.tool == "edit_file" && action.rememberProjectEdit
    if (!existingRestorePolicy && !exactEdit) return false
    val effect = action.fileEffect ?: return false
    return runCatching { checkpointCanRestore(effect) }.getOrDefault(false)
}


/** Checked pre-existing bytes are required before executing an automatic mutation. */
internal fun needsMaximumRecovery(action: ManagedProjectTools.Action): Boolean =
    action.tool in setOf("delete_file", "edit_file", "write_file", "copy_file") &&
        (action.alwaysAsk || action.fileEffect?.before?.let { it != "missing" } == true)

/** Expanded maximum mode still needs either a usable private copy or the previous undo proof. */
internal fun verifyManagedRecovery(
    mode: PermissionMode,
    action: ManagedProjectTools.Action,
    explicitlyMaximum: Boolean,
    checkpointCanRestore: (CheckpointFileEffect) -> Boolean,
    recovery: ProjectFileRecovery?,
    scopedFileOnly: Boolean = false,
): Boolean {
    if (mode == PermissionMode.FULL_ACCESS && explicitlyMaximum && needsMaximumRecovery(action) &&
        ManagedEditRisk.canUseWorkspaceRecovery(action.path)
    ) {
        if (action.fileEffect?.let { recovery?.capture(it) } == true) return true
    }
    // For a scoped deletion, require the private verified copy above. An unrelated
    // lane's historical checkpoint or the lower automation mode is not sufficient.
    if (scopedFileOnly && action.category == PermissionCategory.FILE_DELETE) return false
    return canUseReversibleManagedEdit(mode, action, explicitlyMaximum, checkpointCanRestore)
}
