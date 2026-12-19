package com.orqen.harness.network

import com.orqen.harness.intelligence.CustomModelPricing
import com.orqen.harness.intelligence.EffectiveContextLimits
import org.json.JSONArray

/** Signals influence the soft decision only; permissions, hard limits and paid reporting are unchanged. */
internal object ManagedCacheEconomics {
    data class Sample(val total: Long, val cached: Long, val observedNanos: Long) {
        fun reusable(nowNanos: Long): Sample? = takeIf {
            total > 0 && cached in 0..total && nowNanos - observedNanos in 0..120_000_000_000L
        }
    }

    fun target(limits: EffectiveContextLimits, outputReserve: Long, messages: JSONArray): Long {
        val configured = (limits.compactAtTokens - outputReserve).coerceAtLeast(1)
        if (limits.effectiveWindowTokens < 48_000 || messages.length() < 12) return configured
        val recent = (maxOf(0, messages.length() - 14) until messages.length())
            .mapNotNull(messages::optJSONObject)
        val diverseTools = recent.flatMap { row ->
            val tools = row.optJSONArray("tool_calls") ?: return@flatMap emptyList<String>()
            (0 until tools.length()).mapNotNull { tools.optJSONObject(it)?.optJSONObject("function")?.optString("name") }
        }.distinct().size
        val broadTask = diverseTools >= 3 || recent.any { it.optString("role") == "user" && it.optString("content").length > 1800 }
        // Short observational work can compact sooner. Multi-tool or high-context tasks
        // retain the full configured soft headroom; never shrink the provider hard window.
        return if (broadTask) configured else minOf(configured,
            maxOf(32_768L, limits.effectiveWindowTokens * 70 / 100 - outputReserve))
    }

    fun useful(original: Int, reduced: Int, sample: Sample?, pricing: CustomModelPricing?): Boolean {
        val minimumGain = maxOf(2048, original / 5)
        if (original - reduced < minimumGain) return false
        if (sample == null || sample.total <= 0 || sample.cached !in 0..sample.total) return true
        // Sensitivity estimate only: pessimistically assume rewritten history loses the
        // previously observed cached input. If pricing is unknown, pick prefix preservation.
        val cachedShare = minOf(sample.cached.toDouble() / sample.total, 1.0)
        val priceShare = pricing?.takeIf { it.input > 0 }?.let { (it.cacheRead / it.input).coerceIn(0.0, 1.0) } ?: 0.0
        val estimatedReusedCost = original * (1 - cachedShare * (1 - priceShare))
        return reduced <= estimatedReusedCost - minimumGain / 2
    }
}
