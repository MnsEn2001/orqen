package com.orqen.harness.intelligence

import android.content.Context
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.credentialScope

/** User-entered rates, not provider billing. Tied to profile, destination, and exact model. */
internal data class CustomModelPricing(
    val input: Double, val output: Double, val cacheRead: Double, val cacheWrite: Double,
) {
    fun estimate(usage: TurnTelemetry, cacheReported: Boolean): Double? {
        if (usage.dataSource != UsageDataSource.PROVIDER_REPORTED) return null
        // With no cache detail and a discounted rate, exact bucket assignment is unknown.
        if (!cacheReported && (input != cacheRead || input != cacheWrite)) return null
        return (usage.inputTokens * input + usage.outputTokens * output +
            usage.cacheReadTokens * cacheRead + usage.cacheWriteTokens * cacheWrite) / 1_000_000
    }

    fun fields() = listOf(input, output, cacheRead, cacheWrite).map(Double::toString)

    companion object {
        fun parse(fields: List<String>): CustomModelPricing? {
            if (fields.size != 4) return null
            val rates = fields.map {
                it.trim().toDoubleOrNull()?.takeIf { n -> n.isFinite() && n in 0.0..100_000.0 } ?: return null
            }
            return CustomModelPricing(rates[0], rates[1], rates[2], rates[3])
        }

        internal fun key(profile: ProviderProfile): String? {
            if (profile.kind != ProviderKind.CUSTOM || profile.model.isBlank()) return null
            val scope = profile.credentialScope() ?: return null
            return ContextIntelligence.hash(
                org.json.JSONArray(listOf(scope, profile.model.trim(), profile.dshApi)).toString(),
            )
        }

        fun read(context: Context?, profile: ProviderProfile): CustomModelPricing? {
            if (context == null) return null
            val k = key(profile) ?: return null
            return context.getSharedPreferences("custom_model_pricing", Context.MODE_PRIVATE).getString(k, null)
                ?.split(',')?.let(::parse)
        }

        fun save(context: Context, profile: ProviderProfile, value: CustomModelPricing?) {
            val k = key(profile) ?: return
            val editor = context.getSharedPreferences("custom_model_pricing", Context.MODE_PRIVATE).edit()
            if (value == null) editor.remove(k) else editor.putString(k, value.fields().joinToString(","))
            editor.apply()
        }
    }
}
