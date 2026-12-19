package com.orqen.harness.voice
import org.junit.Assert.*
import org.junit.Test

class VoiceCallStateTest {
    @Test fun interruptionInvalidatesPriorAudioAndProviderResult() {
        val gate = VoiceTurnGate()
        val first = gate.advance()
        val second = gate.advance()
        assertFalse(gate.accepts(first))
        assertTrue(gate.accepts(second))
        gate.end()
        assertFalse(gate.accepts(second))
        assertFalse(gate.accepts(gate.advance()))
    }

    @Test fun spokenOutputOmitsCodeEmojiAndLinks() {
        assertEquals("โอเค แก้แผนที่ อ่านคู่มือ",
            preparedCallText("โอเค 😊 แก้แผนที่\n```kotlin\nprintln(42)\n```\nอ่าน[คู่มือ](https://example.com)"))
        assertEquals("", preparedCallText("🙂🚀👍🏽"))
        assertTrue(preparedCallText("พูด ".repeat(1000)).length <= 700)
    }

    @Test fun promptHasBoundedReadOnlyContextAndLatestWords() {
        val prompt = voiceConversationPrompt(List(10) { VoiceLine(false, "project-$it") },
            List(10) { VoiceLine(true, "history-$it") }, "สรุปให้ฟัง")
        assertFalse(prompt.contains("project-0"))
        assertFalse(prompt.contains("history-0"))
        assertTrue(prompt.contains("project-9"))
        assertTrue(prompt.contains("สรุปให้ฟัง"))
        assertTrue(prompt.contains("No tools"))
    }
}
