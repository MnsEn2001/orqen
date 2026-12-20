package com.orqen.harness.cloud

/** Files publishing never dispatches unknown workflows. Build mode observes existing push CI. */
enum class FilesPushMode {
    PUSH_ONLY,
    PUSH_AND_BUILD;

    fun observesBuild(eligible: Boolean): Boolean = this == PUSH_AND_BUILD && eligible
}

internal fun eligibleFilesPushBuild(
    androidTarget: Boolean,
    branch: String,
    linkedBranch: String?,
    workflow: WorkflowTriggerInfo,
): Boolean = androidTarget && branch.isNotBlank() &&
    (linkedBranch == null || branch == linkedBranch) &&
    workflow.inspectionSucceeded && workflow.matchesBranch(branch)
