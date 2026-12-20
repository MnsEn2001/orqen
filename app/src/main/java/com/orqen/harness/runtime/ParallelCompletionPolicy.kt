package com.orqen.harness.runtime

internal enum class ParallelCompletion(val status: String) {
    REPLIED("finished"),
    UNVERIFIED("finished_unverified"),
    BLOCKED("blocked"),
    FAILED("failed"),
    INTERRUPTED("interrupted"),
}

/** Evidence comes from the runtime journal and callbacks, never matching model prose. */
internal fun parallelCompletion(
    fileOnly: Boolean,
    workspaceChanged: Boolean,
    outstandingPlan: Boolean,
    verificationRejected: Boolean,
    failed: Boolean,
    interrupted: Boolean,
): ParallelCompletion = when {
    interrupted -> ParallelCompletion.INTERRUPTED
    outstandingPlan || fileOnly && verificationRejected -> ParallelCompletion.BLOCKED
    failed -> ParallelCompletion.FAILED
    fileOnly && workspaceChanged -> ParallelCompletion.UNVERIFIED
    else -> ParallelCompletion.REPLIED
}
