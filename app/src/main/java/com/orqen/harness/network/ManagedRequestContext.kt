package com.orqen.harness.network

import com.orqen.harness.intelligence.EffectiveContextLimits
import com.orqen.harness.intelligence.ManagedToolContext
import com.orqen.harness.intelligence.ManagedCompletedHistory
import com.orqen.harness.model.ProviderProtocol
import com.orqen.harness.runtime.PromptBudget
import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

/** Applies one immutable chat/provider context policy to the actual serialized route. */
internal object ManagedRequestContext {
    private val nativeModel = Regex("""(?:gpt-5\.2|gpt-6\.3-astra)(?:-\d{4}-\d{2}-\d{2})?""")

    fun nativeSupported(endpoint: String, model: String, protocol: ProviderProtocol): Boolean {
        if (protocol != ProviderProtocol.OPENAI_RESPONSES || !nativeModel.matches(model)) return false
        return runCatching {
            val uri = URI(endpoint)
            uri.scheme == "https" && uri.host == "api.openai.com" &&
                (uri.port == -1 || uri.port == 443) && uri.rawUserInfo == null &&
                uri.rawQuery == null && uri.rawFragment == null && uri.path == "/v1/responses"
        }.getOrDefault(false)
    }

    data class Request(val body: JSONObject, val estimatedInput: Int, val reservedOutput: Long, val compacted: Boolean) {
        fun exceeds(limits: EffectiveContextLimits, countedInput: Long? = null): Boolean =
            (countedInput ?: estimatedInput.toLong()) > limits.effectiveWindowTokens - reservedOutput
    }

    fun prepare(
        endpoint: String,
        model: String,
        protocol: ProviderProtocol,
        messages: JSONArray,
        tools: JSONArray,
        limits: EffectiveContextLimits,
        forceOlderReadProjection: Boolean = false,
        cacheSample: ManagedCacheEconomics.Sample? = null,
        pricing: com.orqen.harness.intelligence.CustomModelPricing? = null,
        extras: (JSONObject) -> Unit = {},
    ): Request {
        val native = nativeSupported(endpoint, model, protocol)
        val maxOutput = minOf(8192L, limits.maxOutputTokens, limits.effectiveWindowTokens / 2).coerceAtLeast(1L)
        val reserved = maxOf(limits.reservedOutputTokens, maxOutput)
        val adaptive = com.orqen.harness.intelligence.OrqenIntelligence.config.let { it.enabled && it.cacheAwareCompaction }
        val compactTarget = if (adaptive && !native) ManagedCacheEconomics.target(limits, reserved, messages)
            else (limits.compactAtTokens - reserved).coerceAtLeast(1L)
        fun build(input: JSONArray): JSONObject {
            val projected = if (native) input else com.orqen.harness.intelligence.ManagedReadReuse.project(input)
            val body = ManagedToolProtocol.request(protocol, model, projected, tools, nativeCompact = native)
            val cap = when (protocol) {
                ProviderProtocol.OPENAI_RESPONSES -> "max_output_tokens"
                else -> "max_tokens"
            }
            body.put(cap, maxOutput)
            if (native && limits.autoCompact && compactTarget >= 1024L) {
                body.put("context_management", JSONArray().put(JSONObject()
                    .put("type", "compaction").put("compact_threshold", compactTarget)))
            }
            extras(body)
            return body
        }
        var body = build(messages)
        var estimate = PromptBudget.estimateTokens(body.toString())
        // Native compaction runs on the server below its threshold; fall back to a
        // bounded local projection only when the outgoing request no longer fits.
        // Other providers compact locally at the actual configured threshold.
        val shouldCompact = limits.autoCompact && (forceOlderReadProjection || if (body.has("context_management")) {
            estimate > limits.effectiveWindowTokens - reserved
        } else {
            estimate >= compactTarget
        })
        var compacted = false
        if (shouldCompact) {
            val originalEstimate = estimate
            val overHardCeiling = forceOlderReadProjection || estimate > limits.effectiveWindowTokens - reserved
            val candidate = ManagedToolContext.compact(messages) {
                !forceOlderReadProjection && PromptBudget.estimateTokens(build(it).toString()) <= compactTarget
            }
            val ceiling = limits.effectiveWindowTokens - reserved
            // Compact old large reads first; if they were not the issue, retire whole
            // completed tool exchanges instead of stopping a productive task.
            val projection = ManagedCompletedHistory.project(candidate) {
                !(forceOlderReadProjection && candidate === messages && it === candidate) &&
                    PromptBudget.estimateTokens(build(it).toString()) <= ceiling
            }
            val bounded = if (PromptBudget.estimateTokens(build(projection).toString()) > ceiling)
                ManagedCompletedHistory.boundRecentReads(projection) else projection
            if (bounded !== messages) {
                val reduced = build(bounded)
                val reducedEstimate = PromptBudget.estimateTokens(reduced.toString())
                // Near the soft target prefer reusing the exact current prefix if a
                // rewrite saves too little. Above the hard ceiling always attempt recovery.
                if (!adaptive || overHardCeiling || ManagedCacheEconomics.useful(originalEstimate, reducedEstimate, cacheSample, pricing)) {
                    body = reduced
                    estimate = reducedEstimate
                    compacted = true
                }
            }
        }
        return Request(body, estimate, reserved, compacted)
    }

    data class CountedRequest(val request: Request, val preflightInput: Long?)

    /** On the official route, compare the actual serialized input count, not source characters.
     * If the estimate missed a hard limit, try projecting old reads once before refusing.
     * Count the projected request separately; never reuse a different body's count. */
    suspend fun prepareCounted(
        endpoint: String,
        model: String,
        protocol: ProviderProtocol,
        messages: JSONArray,
        tools: JSONArray,
        limits: EffectiveContextLimits,
        counter: suspend (JSONObject) -> Long?,
        cacheSample: ManagedCacheEconomics.Sample? = null,
        pricing: com.orqen.harness.intelligence.CustomModelPricing? = null,
        extras: (JSONObject) -> Unit = {},
    ): CountedRequest {
        val original = prepare(endpoint, model, protocol, messages, tools, limits, cacheSample = cacheSample, pricing = pricing, extras = extras)
        if (!nativeSupported(endpoint, model, protocol) ||
            original.estimatedInput + original.reservedOutput < limits.compactAtTokens) {
            return CountedRequest(original, null)
        }
        val count = counter(counterBody(original.body)) ?: return CountedRequest(original, null)
        if (!limits.autoCompact || !original.exceeds(limits, count)) {
            return CountedRequest(original, count)
        }
        val moreCompact = prepare(endpoint, model, protocol, messages, tools, limits,
            forceOlderReadProjection = true, cacheSample = cacheSample, pricing = pricing, extras = extras)
        if (moreCompact.body.toString() == original.body.toString()) return CountedRequest(original, count)
        // An unavailable second count must not allow a body previously known to be over budget
        // through based solely on the same estimator that missed it.
        val newCount = counter(counterBody(moreCompact.body)) ?: return CountedRequest(original, count)
        return CountedRequest(moreCompact, newCount)
    }

    fun estimatedOutput(protocol: ProviderProtocol, raw: JSONObject): Int {
        val payload = when (protocol) {
            ProviderProtocol.OPENAI_CHAT, ProviderProtocol.OPENROUTER ->
                raw.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
            ProviderProtocol.OPENAI_RESPONSES -> raw.optJSONArray("output")
            else -> raw.optJSONArray("content")
        }
        return PromptBudget.estimateTokens(payload?.toString().orEmpty())
    }

    /** Supported fields only; a token count is not billed/actual generation telemetry. */
    fun counterBody(body: JSONObject): JSONObject = JSONObject().also { query ->
        for (field in listOf("model", "input", "instructions", "tools")) {
            body.opt(field)?.let { query.put(field, it) }
        }
    }
}
