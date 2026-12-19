package com.orqen.harness.runtime

import java.util.concurrent.TimeUnit
import com.orqen.harness.intelligence.ManagedRunTokenLimits

/**
 * Active runtime safety clock and cumulative usage used for periodic compaction.
 * The usage watermark never stops or restarts a run.
 */
internal class ManagedWorkloadBudget(private val monotonicNanos: () -> Long) {
    private val startedAt = monotonicNanos()
    private var waitingNanos = 0L
    private var processedTokens = 0L
    private var lastCompactionAtTokens = 0L

    fun excludeSuspendedWait(startedWaitAt: Long) {
        waitingNanos += (monotonicNanos() - startedWaitAt).coerceAtLeast(0L)
    }

    fun checkTime() {
        check(monotonicNanos() - startedAt - waitingNanos < ACTIVE_NANOS) {
            "ORQEN_MANAGED_BUDGET: runtime"
        }
    }

    fun recordUsage(tokens: Long) {
        processedTokens += tokens.coerceIn(0L, Long.MAX_VALUE - processedTokens)
    }

    /** A recurring watermark, not a limit. No usage refund or replay of completed work. */
    fun takeCompactionOpportunity(interval: Long): Boolean {
        if (processedTokens - lastCompactionAtTokens < ManagedRunTokenLimits.effective(interval)) return false
        lastCompactionAtTokens = processedTokens
        return true
    }

    companion object {
        const val REPLY_USAGE = "_orqen_workload_tokens"
        val ACTIVE_NANOS = TimeUnit.HOURS.toNanos(2)
    }
}
