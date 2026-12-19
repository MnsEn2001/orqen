package com.orqen.harness.model

internal const val ANTIGRAVITY_PROJECT_SELECTION = "ANTIGRAVITY_ACCOUNT"

internal fun antigravityProjectProfile(model: String) = ProviderProfile(
    ProviderKind.CUSTOM, model = model, customProfileName = "Antigravity", customEngine = AgentKind.ANTIGRAVITY,
)

internal val ProviderProfile.isAntigravityRoute: Boolean
    get() = kind == ProviderKind.CUSTOM && customEngine == AgentKind.ANTIGRAVITY &&
        customProfileId == null && resolvedBaseUrl.isEmpty()

internal fun projectRuntimeForProvider(kind: ProviderKind, preferred: AgentKind): AgentKind? = when {
    kind == ProviderKind.CUSTOM -> null // Each saved custom profile owns its exact runtime.
    kind in providersForAgent(preferred) -> preferred
    kind in providersForAgent(AgentKind.DEEPSEEK_HARNESS) -> AgentKind.DEEPSEEK_HARNESS
    kind in providersForAgent(AgentKind.CLAUDE_CODE) -> AgentKind.CLAUDE_CODE
    else -> null
}

internal fun projectExecutionAgent(default: AgentKind, binding: ProjectProviderBinding?, global: Boolean): AgentKind =
    if (global) default else binding?.agent ?: default
