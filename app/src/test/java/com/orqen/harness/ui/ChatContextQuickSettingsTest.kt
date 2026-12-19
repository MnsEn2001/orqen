package com.orqen.harness.ui

import com.orqen.harness.intelligence.ContextLimitResolver
import com.orqen.harness.intelligence.ContextLimitSettings
import com.orqen.harness.intelligence.ContextSettingsScope
import com.orqen.harness.intelligence.ContextSettingsSnapshot
import com.orqen.harness.intelligence.ContextWindowPreset
import org.junit.Assert.*
import org.junit.Test

class ChatContextQuickSettingsTest {
    private val key = "p/c"
    private val model = "deepseek-chat"
    private val inherited = ContextLimitSettings(preset = "64k", autoCompact = false, compactThresholdPercent = 75)

    @Test fun `first chat preset only updates its chat and preserves inherited compaction`() {
        val before = ContextSettingsSnapshot(global = inherited)
        val effective = ContextLimitResolver.resolve(model, before, chatKey = key)
        val choices = ChatContextQuickSettings(key, null, effective, true, {})
        val chat = choices.withPreset(ContextWindowPreset.K8)
        val after = before.withScope(ContextSettingsScope.CHAT, key, chat)
        assertEquals(inherited, after.global)
        assertEquals(8192L, ContextLimitResolver.resolve(model, after, chatKey = key).effectiveWindowTokens)
        assertFalse(chat.autoCompact)
        assertEquals(75, chat.compactThresholdPercent)
        assertEquals(effective, ContextLimitResolver.resolve(model, after, chatKey = "p/other"))
    }

    @Test fun `preset changes replace an old hard cap but preserve other chat overrides`() {
        val override = inherited.copy(maxContextTokens = 9000, reservedOutputTokens = 2000, maxOutputTokens = 1000)
        val snapshot = ContextSettingsSnapshot(chats = mapOf(key to override))
        val settings = ChatContextQuickSettings(key, override, ContextLimitResolver.resolve(model, snapshot, chatKey = key),
            true, {})
        val changed = settings.withPreset(ContextWindowPreset.K32)
        assertEquals(32768L, changed.requestedWindowTokens())
        assertEquals(2000L, changed.reservedOutputTokens)
        assertEquals(1000L, changed.maxOutputTokens)
        assertEquals(9000L, settings.withPreset(ContextWindowPreset.CUSTOM).requestedWindowTokens())
    }
}
