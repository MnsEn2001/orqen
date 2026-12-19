package com.orqen.harness.runtime

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bridges a Boolean guard to a deferred approval callback. A policy Allow lets the
 * original caller proceed; it must never run the retry callback as well.
 *
 * Called by the ViewModel on the UI thread. Approval can re-enter only the same
 * request in the same conversation, and the one-shot permit cannot escape retry.
 */
internal class PermissionContinuationGate {
    data class Context(val projectId: String, val chatKey: String)

    private data class Target(val context: Context, val request: PermissionRequest)
    private var approved: Target? = null

    fun mayProceed(
        context: Context,
        request: PermissionRequest,
        decide: () -> PermissionDecision,
        currentContext: () -> Context,
        showApproval: (PermissionReason, () -> Unit) -> Unit,
        retry: () -> Unit,
    ): Boolean {
        val target = Target(context, request)
        if (approved == target) {
            approved = null
            return true
        }
        return when (val decision = decide()) {
            PermissionDecision.Allow -> true
            is PermissionDecision.Ask -> {
                val consumed = AtomicBoolean()
                showApproval(decision.reason) approve@{
                    if (!consumed.compareAndSet(false, true) || currentContext() != context) return@approve
                    val previous = approved
                    approved = target
                    try {
                        retry()
                    } finally {
                        approved = previous
                    }
                }
                false
            }
        }
    }
}
