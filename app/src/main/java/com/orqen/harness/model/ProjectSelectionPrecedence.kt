package com.orqen.harness.model

import com.orqen.harness.data.TaskCheckpoint
import com.orqen.harness.voice.voiceManagedRouteIdentity

/** A deliberate selection after the task began supersedes its old route, never a silent fallback. */
internal fun prefersLatestProjectSelection(task: TaskCheckpoint, selectedAt: Long, strictCurrent: Boolean): Boolean =
    !strictCurrent && selectedAt > 0L && selectedAt >= task.startedAtMillis

internal fun SavedTaskRoute.matchesTaskDestination(task: TaskCheckpoint): Boolean {
    if (agent.name != task.providerId || profile.model != task.model) return false
    val revision = task.projectProviderRevision
    val managed = task.managedRouteIdentity
    if (revision == null && managed == null) return false
    return (revision == null || ProjectProviderBinding.capture(profile, agent).revision == revision) &&
        (managed == null || voiceManagedRouteIdentity(profile, agent) == managed)
}

/** Only local Managed checkpoints can be handed off; no provider-native conversation is reused. */
internal fun SavedTaskRoute.repinnedManagedTask(task: TaskCheckpoint): TaskCheckpoint? {
    if (task.providerId != AgentKind.DEEPSEEK_HARNESS.name || task.managedRouteIdentity == null) return null
    if (agent != AgentKind.DEEPSEEK_HARNESS) return null // No automatic native-account handoff.
    val identity = voiceManagedRouteIdentity(profile, agent) ?: return null
    return task.copy(providerId = agent.name, model = profile.model, nativeSessionId = null,
        managedRouteIdentity = identity, projectProviderRevision = ProjectProviderBinding.capture(profile, agent).revision)
}
