package com.orqen.harness.model

import org.junit.Assert.*
import org.junit.Test

class ProjectProviderBindingTest {
    @Test fun pinsIndependentProfilesAndRejectsEndpointOrRuntimeDrift() {
        val agent = AgentKind.DEEPSEEK_HARNESS
        val a = ProviderProfile(ProviderKind.CUSTOM, baseUrl = "https://example.test/v1", model = "a",
            customProfileId = "one", customEngine = agent)
        val b = a.copy(customProfileId = "two", model = "b")
        val first = ProjectProviderBinding.capture(a, agent)
        val second = ProjectProviderBinding.capture(b, agent)
        assertEquals("a", first.model)
        assertEquals("b", second.model)
        assertTrue(first.matches(a, agent))
        assertFalse(first.matches(b, agent))
        assertTrue(second.matches(b, agent))
        assertFalse(first.matches(a.copy(baseUrl = "https://example.test/another"), agent))
        assertFalse(first.matches(a, AgentKind.CLAUDE_CODE))
        assertFalse(first.matches(a.copy(dshApi = "openai-completions"), agent))
        val withKey = a.copy(hasSecret = true)
        val credentialBound = ProjectProviderBinding.capture(withKey, agent)
        assertTrue(credentialBound.matches(withKey, agent))
        assertFalse(credentialBound.matches(a, agent))
    }
}
