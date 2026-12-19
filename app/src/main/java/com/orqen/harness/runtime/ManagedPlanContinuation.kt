package com.orqen.harness.runtime

/** Bound final-answer continuations independently of provider retries and the global workload budget. */
internal class ManagedPlanContinuation(
    private val maxConsecutive: Int = 3,
    private val maxTotal: Int = 32,
) {
    private var consecutive = 0
    private var total = 0

    fun tryContinue(): Boolean {
        if (consecutive >= maxConsecutive || total >= maxTotal) return false
        consecutive++
        total++
        return true
    }

    fun recordProgress() { consecutive = 0 }
}
