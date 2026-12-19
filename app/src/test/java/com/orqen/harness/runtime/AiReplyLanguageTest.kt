package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Test

class AiReplyLanguageTest {
    @Test fun selectedLanguageSurvivesPromptTrimmingAndPreservesTechnicalText() {
        val input = "English context ".repeat(500) + "\nRun :app:assembleDebug and quote HTTP 404."
        val result = AiReplyLanguage.boundProviderPrompt(input, "th", maxChars = 2_000)
        assertTrue(result.trimmed)
        assertTrue(result.text.startsWith("<response_language>"))
        assertTrue(result.text.contains("Thai (ไทย)"))
        assertTrue(result.text.contains("Markdown heading"))
        assertTrue(result.text.contains("Run :app:assembleDebug and quote HTTP 404."))
        assertTrue(result.chars <= 2_000)
    }

    @Test fun automaticIsNotALanguageInstruction() {
        val prompt = "Explain this code. อธิบายโค้ด"
        assertEquals(prompt, AiReplyLanguage.boundProviderPrompt(prompt, "").text)
        assertEquals(prompt, AiReplyLanguage.boundProviderPrompt(prompt, "auto").text)
    }
}
