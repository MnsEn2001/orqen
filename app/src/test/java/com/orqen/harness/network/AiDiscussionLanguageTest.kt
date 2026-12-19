package com.orqen.harness.network

import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.ProviderProtocol
import org.junit.Assert.*
import org.junit.Test

class AiDiscussionLanguageTest {
    @Test fun transportUsesPriorityLanguageInstructionAndPreservesUserText() {
        val api = ProviderApiClient()
        val profile = ProviderProfile(ProviderKind.CUSTOM)
        val prompt = "Please explain :app:assembleDebug in English."
        for (mode in listOf(ProviderProtocol.ANTHROPIC, ProviderProtocol.ANTHROPIC_GATEWAY,
            ProviderProtocol.OPENAI_CHAT, ProviderProtocol.OPENROUTER, ProviderProtocol.OPENAI_RESPONSES)) {
            val body = api.discussionBody(profile, mode, prompt, "th")
            val (rules, text) = when (mode) {
                ProviderProtocol.OPENAI_RESPONSES -> body.getString("instructions") to body.getString("input")
                ProviderProtocol.OPENAI_CHAT, ProviderProtocol.OPENROUTER -> {
                    val messages = body.getJSONArray("messages")
                    assertEquals("system", messages.getJSONObject(0).getString("role"))
                    messages.getJSONObject(0).getString("content") to messages.getJSONObject(1).getString("content")
                }
                else -> body.getString("system") to body.getJSONArray("messages").getJSONObject(0).getString("content")
            }
            assertTrue(rules.contains("Thai (ไทย)"))
            assertTrue(rules.contains("do not translate"))
            assertEquals(prompt, text)
        }
        assertFalse(api.discussionBody(profile, ProviderProtocol.OPENAI_RESPONSES, prompt, "").toString().contains("response_language"))
    }
}
