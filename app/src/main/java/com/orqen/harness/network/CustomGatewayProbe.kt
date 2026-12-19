package com.orqen.harness.network

import com.orqen.harness.model.ProviderProtocol
import org.json.JSONObject

internal enum class GatewayProblem {
    AUTHENTICATION, ACCESS, BALANCE, MODELS_UNAVAILABLE, MODEL, ENDPOINT, FORMAT, RATE_LIMIT,
    PROVIDER, REDIRECT, TIMEOUT, DNS, TLS, NETWORK, EMPTY_MODELS, UNEXPECTED_RESPONSE
}

internal sealed interface CustomGatewayProbe {
    data class Models(val items: List<DiscoveredModel>) : CustomGatewayProbe
    data object Connected : CustomGatewayProbe
    data class Failure(val problem: GatewayProblem, val httpStatus: Int? = null) : CustomGatewayProbe
}

/** Do not show an arbitrary error body. Some gateways echo keys, cookies or request headers. */
internal fun customGatewayFailure(code: Int, body: String, modelsOnly: Boolean): GatewayProblem {
    val parsed = runCatching { JSONObject(body) }.getOrNull()
    val error = parsed?.optJSONObject("error")
    val tags = listOf(error?.optString("code"), error?.optString("type"), parsed?.optString("code"))
        .mapNotNull { it?.lowercase() }
    val message = (error?.optString("message") ?: parsed?.optString("message")).orEmpty().take(1000)
    val modelProblem = !modelsOnly && (tags.any {
        it in setOf("model_not_found", "invalid_model", "unknown_model", "model_not_available", "unsupported_model")
    } || Regex("""(?:unknown model|no such model|invalid model|model.{0,70}(?:not found|does not exist|not supported|not available))""",
        RegexOption.IGNORE_CASE).containsMatchIn(message))
    return when {
        code == 401 -> GatewayProblem.AUTHENTICATION
        code == 403 -> GatewayProblem.ACCESS
        code == 402 || tags.any { it in setOf("insufficient_balance", "insufficient_quota") } -> GatewayProblem.BALANCE
        code == 429 -> GatewayProblem.RATE_LIMIT
        code == 501 && modelsOnly -> GatewayProblem.MODELS_UNAVAILABLE
        code in 500..599 -> GatewayProblem.PROVIDER
        code in 300..399 -> GatewayProblem.REDIRECT
        code in setOf(400, 404, 422) && modelProblem -> GatewayProblem.MODEL
        code in setOf(404, 405, 501) && modelsOnly -> GatewayProblem.MODELS_UNAVAILABLE
        code in setOf(404, 405) -> GatewayProblem.ENDPOINT
        code in setOf(400, 415, 422) -> GatewayProblem.FORMAT
        else -> GatewayProblem.UNEXPECTED_RESPONSE
    }
}

internal fun recognizesCompletion(body: String, protocol: ProviderProtocol): Boolean {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return false
    if (json.has("error") && !json.isNull("error")) return false
    return when (protocol) {
        ProviderProtocol.OPENAI_CHAT, ProviderProtocol.OPENROUTER ->
            json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message") != null
        ProviderProtocol.OPENAI_RESPONSES -> (json.optJSONArray("output")?.length() ?: 0) > 0 &&
            json.optString("status") !in setOf("failed", "cancelled", "queued", "in_progress")
        else -> (json.optJSONArray("content")?.length() ?: 0) > 0
    }
}
