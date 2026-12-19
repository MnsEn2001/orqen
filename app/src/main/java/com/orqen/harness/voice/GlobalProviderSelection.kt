package com.orqen.harness.voice

import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.ProviderProtocol
import com.orqen.harness.model.isAntigravityRoute
import com.orqen.harness.model.providerProtocolForAgent
import com.orqen.harness.runtime.ManagedDshRoute
import com.orqen.harness.runtime.localServerPlaceholderKey

/** One model slot per exact provider for both Global entry points. Legacy choices are read-only fallback. */
internal fun assistantModelSelectionScopes(project: String, chat: String): List<String> =
    if (project == GLOBAL_TEXT.projectId) listOf("$project/shared-model", GLOBAL_TEXT.key, GLOBAL_CALL.key)
    else listOf("$project/$chat")

internal fun globalAccountRoute(profile: ProviderProfile, agent: AgentKind): Boolean =
    profile.isAntigravityRoute && agent == AgentKind.ANTIGRAVITY ||
        profile.kind == ProviderKind.CLAUDE && agent == AgentKind.CLAUDE_CODE

internal fun globalProviderRouteAvailable(profile: ProviderProfile, agent: AgentKind): Boolean =
    globalAccountRoute(profile, agent) || globalManagedRouteAvailable(profile, agent)

private fun globalManagedRouteAvailable(profile: ProviderProfile, agent: AgentKind): Boolean =
    agent != AgentKind.ANTIGRAVITY && !profile.isAntigravityRoute &&
        providerProtocolForAgent(profile, agent) != ProviderProtocol.CLAUDE_LOGIN &&
        profile.resolvedBaseUrl.isNotBlank()

internal fun globalManagedProviderReady(profile: ProviderProfile, agent: AgentKind): Boolean =
    globalManagedRouteAvailable(profile, agent) && ManagedDshRoute.from(profile) != null &&
        (profile.hasSecret || localServerPlaceholderKey(profile).isNotBlank())
