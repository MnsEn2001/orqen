package com.orqen.harness.network

import org.json.JSONObject

/** Only status and local guidance: provider bodies can echo prompts or credentials. */
internal class ManagedProviderFailure private constructor(
    message: String,
    val retryable: Boolean = false,
    val retryAfterMillis: Long? = null,
    val transport: Boolean = false,
    val rateLimited: Boolean = false,
) : IllegalStateException(message) {
    companion object {
        private val accountCodes = setOf(
            "insufficient_quota", "insufficient_balance", "insufficient_credits", "credit_balance_too_low",
            "billing_hard_limit_reached", "billing_not_active", "payment_required",
        )

        fun forStatus(status: Int, retryAfterMillis: Long? = null, body: String = ""): ManagedProviderFailure {
            val accountBlocked = status == 402 || status == 429 && hasAccountBlock(body)
            if (accountBlocked) return ManagedProviderFailure(
                "Provider HTTP $status: account quota, credits or billing require attention.",
            )
            return ManagedProviderFailure(when (status) {
                0 -> "Provider connection failed or timed out; check network and the provider URL."
                400, 405, 415, 422 -> "Provider HTTP $status: check the selected API protocol and whether the model supports tool calls."
                401, 403 -> "Provider HTTP $status: check the saved credentials and account access."
                404 -> "Provider HTTP 404: refresh the provider models and check the model and API URL."
                429 -> "Provider HTTP 429: waiting for the provider rate limit to clear."
                else -> "Provider HTTP $status."
            }, retryable = status in setOf(0, 408, 429, 500, 502, 503, 504),
                retryAfterMillis = retryAfterMillis?.coerceAtLeast(0L),
                transport = status == 0 || status == 408, rateLimited = status == 429)
        }

        private fun hasAccountBlock(body: String): Boolean {
            if (body.length > 32 * 1024) return false
            val root = runCatching { JSONObject(body) }.getOrNull() ?: return false
            val error = root.optJSONObject("error")
            return listOf(root, error, error?.optJSONObject("details")).filterNotNull().any { item ->
                item.optString("code").lowercase(java.util.Locale.ROOT) in accountCodes ||
                    item.optString("type").lowercase(java.util.Locale.ROOT) in accountCodes
            }
        }

        fun invalidReply() = ManagedProviderFailure(
            "Invalid provider tool response: check the selected API protocol and whether the model supports tool calls.",
        )
    }
}
