package com.orqen.harness.model

import java.security.MessageDigest

/** A destination pin and model, never a key or raw headers. */
internal data class ProjectProviderBinding(
    val selection: String, val agent: AgentKind, val model: String, val revision: String,
    val requireVaultCredential: Boolean = false,
) {
    fun matches(profile: ProviderProfile, runtime: AgentKind): Boolean =
        runtime == agent && profile.selectionId == selection && revision == revisionOf(profile, runtime) &&
            (!requireVaultCredential || profile.hasSecret)

    companion object {
        fun capture(profile: ProviderProfile, runtime: AgentKind) =
            ProjectProviderBinding(profile.selectionId, runtime, profile.model, revisionOf(profile, runtime), profile.hasSecret)

        private fun revisionOf(profile: ProviderProfile, runtime: AgentKind): String {
            val fields = listOf(profile.selectionId, profile.resolvedBaseUrl.trim().trimEnd('/'),
                providerProtocolForAgent(profile, runtime).name, profile.credentialScope().orEmpty(),
                profile.openRouterProviderOrder, profile.openRouterAllowFallbacks.toString(), runtime.name)
            return MessageDigest.getInstance("SHA-256").digest(fields.joinToString("\u0000").toByteArray())
                .joinToString("") { "%02x".format(it) }
        }
    }
}
