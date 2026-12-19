package com.orqen.harness.voice

import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalCallReadinessTest {
    private fun target(profile: ProviderProfile) = VoiceChatTarget(GLOBAL_CALL, profile, AgentKind.DEEPSEEK_HARNESS, "Orqen", "Call")

    @Test fun configuredProfileRequiredExceptExistingKeylessCustom() {
        val remote = ProviderProfile(ProviderKind.DEEPSEEK, model = "deepseek-chat")
        assertFalse(globalCallProviderReady(target(remote)))
        assertTrue(globalCallProviderReady(target(remote.copy(hasSecret = true))))
        assertFalse(globalCallProviderReady(target(remote.copy(hasSecret = true, model = ""))))
        val local = ProviderProfile(ProviderKind.CUSTOM, baseUrl = "http://localhost:8080/v1",
            model = "test", customEngine = AgentKind.DEEPSEEK_HARNESS)
        assertTrue(globalCallProviderReady(target(local)))
    }
}
