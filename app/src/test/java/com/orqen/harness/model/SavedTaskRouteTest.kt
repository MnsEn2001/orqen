package com.orqen.harness.model

import com.orqen.harness.data.TaskCheckpoint
import com.orqen.harness.voice.voiceManagedRouteIdentity
import org.junit.Assert.*
import org.junit.Test

class SavedTaskRouteTest {
    private val engine = AgentKind.DEEPSEEK_HARNESS
    private val old = ProviderProfile(ProviderKind.CUSTOM, "https://gateway.example/v1", "old-model", true,
        dshApi = "openai-completions", customProfileId = "old", customEngine = engine)
    private val task = TaskCheckpoint("task", "project", "chat", engine.name, old.model, originalPrompt = "Continue",
        managedRouteIdentity = voiceManagedRouteIdentity(old, engine),
        projectProviderRevision = ProjectProviderBinding.capture(old, engine).revision)
    private fun route(p: ProviderProfile, a: AgentKind = engine) = SavedTaskRoute(a, p)

    @Test fun resumeFindsOldConfiguredProviderAndRestoresModelWithoutChangingCurrentChoice() {
        val now = route(ProviderProfile(ProviderKind.ANTHROPIC, model = "new-model"), AgentKind.CLAUDE_CODE)
        val configured = route(old.copy(model = "different-default"))
        assertEquals(route(old), SavedTaskRoute.resolve(task, now, listOf(configured)))
        assertEquals("new-model", now.profile.model)
        assertEquals("different-default", configured.profile.model)
        assertEquals(route(old), SavedTaskRoute.resolve(task, configured, emptyList()))
    }

    @Test fun noFallbackToDifferentProfileEndpointProtocolOrEngine() {
        for (changed in listOf(
            route(old.copy(customProfileId = "other")),
            route(old.copy(baseUrl = "https://other.example/v1")),
            route(old.copy(dshApi = "anthropic-messages")),
            route(old, AgentKind.CLAUDE_CODE)
        )) {
            assertNull(SavedTaskRoute.resolve(task, changed, listOf(changed)))
        }
        assertNull(SavedTaskRoute.resolve(task, null, emptyList()))
        assertNull(SavedTaskRoute.resolve(task.copy(projectProviderRevision = null), null, listOf(route(old.copy(baseUrl = "https://other.example")))))
    }

    @Test fun legacyRecordsCanOnlyUseUnchangedCurrentChoiceWhenAllowed() {
        val legacy = task.copy(projectProviderRevision = null, managedRouteIdentity = null)
        assertNull(SavedTaskRoute.resolve(legacy, null, listOf(route(old)), allowLegacyCurrent = true))
        assertNull(SavedTaskRoute.resolve(legacy, route(old.copy(model = "changed")), listOf(route(old)), allowLegacyCurrent = true))
        assertNull(SavedTaskRoute.resolve(legacy, route(old), emptyList()))
        assertEquals(route(old), SavedTaskRoute.resolve(legacy, route(old), listOf(route(old)), allowLegacyCurrent = true))
    }
}
