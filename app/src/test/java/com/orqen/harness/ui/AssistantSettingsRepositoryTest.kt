package com.orqen.harness.ui

import android.app.Application
import android.content.Context
import com.orqen.harness.data.AppPreferences
import com.orqen.harness.ui.theme.AccentPalette
import com.orqen.harness.voice.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = com.orqen.harness.OrqenApplication::class)
class AssistantSettingsRepositoryTest {
    @Test fun assistantAndAppearancePickerShareTheLegacyPaletteAndReactiveState() {
        val app: Application = RuntimeEnvironment.getApplication()
        app.getSharedPreferences("orqen_appearance", Context.MODE_PRIVATE).edit()
            .putString("accent_pair", "225544:AAAA66").commit()
        val vm = MainViewModel(app)
        val host = vm.globalAssistantHost()
        assertEquals("#225544", host.setting("primary_color"))
        assertTrue(host.saveSetting("primary_color", "#3366CC"))
        assertEquals(AccentPalette(0x3366CC, 0xAAAA66), vm.state.value.accentPalette)
        assertTrue(host.saveSetting("accent_color", "default"))
        assertEquals(AccentPalette(0x3366CC, null), MainViewModel(app).state.value.accentPalette)
        vm.setAccentPalette(AccentPalette(0x8866AA, 0x665544))
        assertEquals("#8866AA", host.setting("primary_color"))
        assertFalse(host.saveSetting("primary_color", "#FFFF0000"))
        assertEquals("#8866AA", host.setting("primary_color"))
        assertEquals("#665544", host.setting("accent_color"))
    }

    @Test fun sharedGlobalToolDispatchedToActualRepositoryAndRejectsStaleUndo() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val vm = MainViewModel(app)
        val host = vm.globalAssistantHost()
        suspend fun tool(name: String, args: JSONObject, owner: VoiceChatOwner, id: Char) =
            assistantLocalTool(app, host, name, args, true, "เปลี่ยนสีแอป",
                id.toString().repeat(32), AssistantExecutionScope(AssistantScope.GLOBAL_ASSISTANT,
                    "test-call", owner, "test-route", null), { true })
        val key = "primary_color"
        val applied = tool("settings_update", JSONObject().put("key", key).put("value", "สีฟ้า"), GLOBAL_CALL, 'a')
        assertEquals("succeeded", applied.status)
        assertEquals(0x0EA5E9, vm.state.value.accentPalette?.primary)
        val before = host.settingRevision(key)
        val saved = vm.state.value.accentPalette
        vm.setAccentPalette(AccentPalette(0x113355, null))
        vm.setAccentPalette(saved)
        assertTrue(requireNotNull(host.settingRevision(key)) > requireNotNull(before))
        val undo = tool("settings_undo", JSONObject().put("key", key).put("operation_id", "a".repeat(32)), GLOBAL_TEXT, 'b')
        assertEquals("rejected", undo.status)
        assertEquals(saved, MainViewModel(app).state.value.accentPalette)
    }

    @Test fun exactTwoColorRequestPersistsBothColorsThroughActualGlobalCallRoute() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val vm = MainViewModel(app)
        vm.setAccentPalette(AccentPalette(0x775AC0, 0xAD79AD))
        val host = vm.globalAssistantHost()
        val args = JSONObject().put("changes", """[{"key":"primary_color","value":"#2A6FD6"},{"key":"accent_color","value":"#4FA3E3"}]""")
        val tool = requireNotNull(AssistantCatalog.find("settings_update_batch"))
        assertFalse(assistantToolNeedsApproval(VoiceAgentAccess.FULL, tool, args, false))
        val outcome = assistantLocalTool(app, host, tool.name, args, true, "เปลี่ยนสีแอป",
            "a".repeat(32), AssistantExecutionScope(AssistantScope.GLOBAL_ASSISTANT,
                "test-call", GLOBAL_CALL, "test-route", null), { true })
        assertEquals("succeeded", outcome.status)
        assertEquals(AccentPalette(0x2A6FD6, 0x4FA3E3), vm.state.value.accentPalette)
        assertEquals(AccentPalette(0x2A6FD6, 0x4FA3E3), MainViewModel(app).state.value.accentPalette)
    }

    @Test fun callRateHasBoundedPersistedValuesAndReadOnlyKeysRejectWrites() {
        val app: Application = RuntimeEnvironment.getApplication()
        val host = MainViewModel(app).globalAssistantHost()
        assertEquals("1.0", host.setting("speech_rate"))
        assertTrue(host.saveSetting("speech_rate", "0.85"))
        assertEquals(.85f, AppPreferences(app).speechRate, .0001f)
        assertEquals("0.85", MainViewModel(app).globalAssistantHost().setting("speech_rate"))
        assertFalse(host.saveSetting("speech_rate", "NaN"))
        assertFalse(host.saveSetting("speech_rate", "2.0"))
        assertFalse(host.saveSetting("app_language", "th"))
        assertNull(host.setting("api_key"))
        assertNull(host.setting("oauth_token"))
    }
}
