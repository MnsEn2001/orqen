package com.orqen.harness.model

import com.orqen.harness.data.TaskCheckpoint
import com.orqen.harness.voice.voiceManagedRouteIdentity

/** An ephemeral run destination. It never replaces the project's current settings. */
internal data class SavedTaskRoute(val agent: AgentKind, val profile: ProviderProfile) {
    companion object {
        fun resolve(
            task: TaskCheckpoint,
            selected: SavedTaskRoute?,
            configured: List<SavedTaskRoute>,
            allowLegacyCurrent: Boolean = false,
        ): SavedTaskRoute? {
            val agent = AgentKind.entries.singleOrNull { it.name == task.providerId } ?: return null
            val revision = task.projectProviderRevision
            val managed = task.managedRouteIdentity
            if (revision == null && managed == null) {
                // Legacy records do not establish a destination. Do not search for a substitute.
                return selected?.takeIf {
                    allowLegacyCurrent && it.agent == agent && it.profile.model == task.model && it.profile.isUsableRoute(agent)
                }
            }
            return (listOfNotNull(selected) + configured).asSequence()
                .filter { it.agent == agent && it.profile.isUsableRoute(agent) }
                .map { it.copy(profile = it.profile.copy(model = task.model)) }
                .firstOrNull {
                    (revision == null || ProjectProviderBinding.capture(it.profile, agent).revision == revision) &&
                        (managed == null || voiceManagedRouteIdentity(it.profile, agent) == managed)
                }
        }

        private fun ProviderProfile.isUsableRoute(agent: AgentKind): Boolean = when {
            agent == AgentKind.ANTIGRAVITY -> isAntigravityRoute
            kind !in providersForAgent(agent) -> false
            kind == ProviderKind.CUSTOM -> customProfileId != null && customEngine == agent
            else -> true
        }
    }
}
