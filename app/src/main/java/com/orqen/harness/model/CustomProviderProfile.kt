package com.orqen.harness.model

import java.net.URI
import java.security.MessageDigest
import java.util.UUID

/** A named destination, never an alias for the old provider-wide CUSTOM key pool. */
data class CustomProviderProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val baseUrl: String = "",
    val model: String = "",
    val engine: AgentKind = AgentKind.DEEPSEEK_HARNESS,
    val protocol: String = "anthropic-messages",
) {
    fun provider(hasSecret: Boolean = false, headers: String = "") = ProviderProfile(
        kind = ProviderKind.CUSTOM,
        baseUrl = baseUrl,
        model = model,
        hasSecret = hasSecret,
        dshApi = protocol,
        customHeaders = headers,
        customProfileId = id,
        customProfileName = name,
        customEngine = engine,
    )

    fun cleaned(): CustomProviderProfile? {
        val url = baseUrl.trim().trimEnd('/')
        val parsed = runCatching { URI(url) }.getOrNull() ?: return null
        if (!isCustomProviderId(id) || name.isBlank() || model.isBlank() || url.length > 600 ||
            parsed.scheme?.lowercase() !in setOf("http", "https") || parsed.host.isNullOrBlank() ||
            parsed.rawUserInfo != null || parsed.rawQuery != null || parsed.rawFragment != null ||
            engine !in setOf(AgentKind.CLAUDE_CODE, AgentKind.DEEPSEEK_HARNESS)) return null
        val wire = if (engine == AgentKind.CLAUDE_CODE) "anthropic-messages"
            else protocol.takeIf { it in setOf("anthropic-messages", "openai-completions", "openai-responses") } ?: return null
        return copy(name = name.trim().take(60), baseUrl = url, model = model.trim().take(160), protocol = wire)
    }
}

data class CustomProviderSummary(val profile: CustomProviderProfile, val hasKey: Boolean, val hasHeaders: Boolean)

internal fun isCustomProviderId(id: String): Boolean =
    id.length == 36 && runCatching { UUID.fromString(id).toString() == id }.getOrDefault(false)

internal fun ProviderProfile.credentialScope(): String? {
    if (kind != ProviderKind.CUSTOM) return kind.name
    val id = customProfileId?.takeIf(::isCustomProviderId) ?: return null
    val destination = resolvedBaseUrl.trim().trimEnd('/')
    if (destination.isBlank()) return null
    // Editing a URL, even at the same host but with a different base path, cannot carry a key.
    val digest = MessageDigest.getInstance("SHA-256").digest(destination.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 255) }
    return "custom-profile:$id:$digest"
}

internal fun ProviderProfile.customHeaderScope(): String? =
    credentialScope()?.takeIf { kind == ProviderKind.CUSTOM }?.plus(":headers")


internal val ProviderProfile.selectionId: String get() =
    when {
        isAntigravityRoute -> ANTIGRAVITY_PROJECT_SELECTION
        kind == ProviderKind.CUSTOM && customProfileId != null -> "CUSTOM@$customProfileId"
        else -> kind.name
    }

internal val ProviderProfile.connectionLabel: String get() =
    customProfileName.takeIf { kind == ProviderKind.CUSTOM && it.isNotBlank() } ?: kind.title
