package com.orqen.harness.ui

import com.orqen.harness.network.DiscoveredModel
import com.orqen.harness.network.LocalNetwork
import java.net.URI

internal data class CustomEndpointInput(val baseUrl: String, val suggestedProtocol: String?)

/** Accept a base URL or one known API route, preserving gateways' own path prefixes and ports. */
internal fun parseCustomEndpointInput(raw: String): CustomEndpointInput? {
    val text = raw.trim().trimEnd('/')
    if (text.isBlank() || text.length > 600 || text.any(Char::isWhitespace)) return null
    val url = if ("://" in text) text else "https://$text"
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    if (uri.scheme !in setOf("https", "http") || uri.rawUserInfo != null ||
        uri.rawQuery != null || uri.rawFragment != null || !LocalNetwork.isPlainHttpAllowed(url)) return null
    val apiPath = uri.rawPath.orEmpty()
    val suffix = listOf("/chat/completions", "/responses", "/messages", "/models").find { apiPath.endsWith(it) }
    val base = if (suffix == null) url else url.removeSuffix(suffix)
    val wire = when (suffix) {
        "/chat/completions" -> "openai-completions"
        "/responses" -> "openai-responses"
        "/messages" -> "anthropic-messages"
        else -> when (host) {
            "api.apexie.online", "api.openai.com", "api.deepseek.com", "api.groq.com", "openrouter.ai" -> "openai-completions"
            "api.anthropic.com" -> "anthropic-messages"
            else -> null
        }
    }
    return CustomEndpointInput(base, wire)
}

internal fun shouldLoadCustomModels(
    endpoint: CustomEndpointInput?, credentialsReady: Boolean, urlEditing: Boolean, secretEditing: Boolean,
): Boolean = endpoint != null && credentialsReady && !urlEditing && !secretEditing

internal fun selectOnlyAvailableModel(current: String, models: List<DiscoveredModel>): String =
    current.ifBlank { models.singleOrNull()?.id.orEmpty() }
