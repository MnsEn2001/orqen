package com.orqen.harness.ui

import android.app.Application
import android.content.Context
import com.orqen.harness.data.AppPreferences
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.voice.CallMicLevel
import com.orqen.harness.voice.GLOBAL_CALL
import com.orqen.harness.voice.GLOBAL_TEXT
import com.orqen.harness.voice.VoiceChatOwner
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = com.orqen.harness.OrqenApplication::class)
class CompactProviderComposerTest {
    @Test fun scopedModelReachesTheExactTypedVoiceAndProjectProviderTarget() {
        val app: Application = RuntimeEnvironment.getApplication()
        val agent = AgentKind.DEEPSEEK_HARNESS
        val provider = com.orqen.harness.model.CustomProviderProfile(name = "Loopback fixture",
            baseUrl = "http://localhost:8080/v1", model = "profile-default", protocol = "openai-completions")
        AppPreferences(app).apply {
            agentKind = agent.name
            check(saveCustomProvider(provider))
            saveProvider(provider.provider(), agent)
        }
        val vm = MainViewModel(app)
        vm.createProject("Scoped selector fixture")
        val state = vm.state.value
        val project = VoiceChatOwner(state.activeProject!!.id, state.activeChatId!!)
        val catalog = composerCatalogKey(state.provider, state.agentKind)
        app.getSharedPreferences("chat_model_selection", Context.MODE_PRIVATE).edit()
            .putString(composerSelectionKey(GLOBAL_TEXT.key, catalog), "typed-model")
            .putString(composerSelectionKey(GLOBAL_CALL.key, catalog), "voice-model")
            .putString(composerSelectionKey(project.key, catalog), "project-model")
            .commit()
        val host = vm.globalAssistantHost()
        listOf(GLOBAL_TEXT to "typed-model", GLOBAL_CALL to "typed-model", project to "project-model").forEach { (owner, model) ->
            val target = requireNotNull(host.target(owner, "hello"))
            assertEquals(owner, target.owner)
            assertEquals(model, target.profile.model)
            assertEquals(state.provider.kind, target.profile.kind)
            assertEquals(state.provider.resolvedBaseUrl, target.profile.resolvedBaseUrl)
        }
        assertEquals("typed-model", vm.composerModelSettings(state, GLOBAL_TEXT)?.active)
        assertEquals("typed-model", vm.composerModelSettings(state, GLOBAL_CALL)?.active)
        app.getSharedPreferences("chat_model_selection", Context.MODE_PRIVATE).edit()
            .putString(composerSelectionKey("orqen-assistant/shared-model", catalog), "shared-model").commit()
        assertEquals("shared-model", host.target(GLOBAL_TEXT, "")?.profile?.model)
        assertEquals("shared-model", host.target(GLOBAL_CALL, "")?.profile?.model)
        assertEquals("project-model", vm.composerModelSettings(state)?.active)
        assertEquals("profile-default", vm.state.value.provider.model)
    }

    @Test fun globalCallAndChatKeepTheirOwnProviderAcrossProjectChangesAndRestart() {
        val app: Application = RuntimeEnvironment.getApplication()
        val agent = AgentKind.DEEPSEEK_HARNESS
        val shared = com.orqen.harness.model.CustomProviderProfile(name = "Global endpoint",
            baseUrl = "http://localhost:8080/global/v1", model = "global-default", protocol = "openai-completions")
        val projectProfile = com.orqen.harness.model.CustomProviderProfile(name = "Project endpoint",
            baseUrl = "http://localhost:8081/project/v1", model = "project-default", protocol = "openai-completions")
        AppPreferences(app).apply {
            agentKind = agent.name
            saveProvider(ProviderProfile(ProviderKind.DEEPSEEK, model = "app-default"), agent)
            check(saveCustomProvider(shared))
            check(saveCustomProvider(projectProfile))
        }
        val vm = MainViewModel(app)
        vm.createProject("Independent provider fixture")
        val state = vm.state.value
        val project = state.activeProject!!
        val owner = VoiceChatOwner(project.id, state.activeChatId!!)
        assertTrue(vm.globalAssistantProviderPicker(state).apply("CUSTOM@${shared.id}"))
        assertTrue(vm.setProjectProvider(project.id, "CUSTOM@${projectProfile.id}"))
        val catalog = composerCatalogKey(shared.provider(), agent)
        app.getSharedPreferences("chat_model_selection", Context.MODE_PRIVATE).edit()
            .putString(composerSelectionKey(GLOBAL_TEXT.key, catalog), "global-text")
            .putString(composerSelectionKey(GLOBAL_CALL.key, catalog), "global-call").commit()
        val restored = MainViewModel(app)
        restored.openProject(project)
        val host = restored.globalAssistantHost()
        assertEquals(shared.id, host.target(GLOBAL_TEXT, "")?.profile?.customProfileId)
        assertEquals(shared.id, host.target(GLOBAL_CALL, "")?.profile?.customProfileId)
        assertEquals("global-text", host.target(GLOBAL_TEXT, "")?.profile?.model)
        assertEquals("global-text", host.target(GLOBAL_CALL, "")?.profile?.model)
        assertEquals(projectProfile.id, host.target(owner, "")?.profile?.customProfileId)
        assertEquals("project-default", host.target(owner, "")?.profile?.model)
        assertTrue(restored.globalAssistantProviderPicker(restored.state.value).apply(null))
        assertEquals(ProviderKind.DEEPSEEK.title, restored.globalAssistantProviderPicker(restored.state.value).selectedLabel)
        assertNull(host.target(GLOBAL_TEXT, "")) // no stored API key in this isolated fixture
        assertEquals(projectProfile.id, host.target(owner, "")?.profile?.customProfileId)
    }

    @Test fun providerRowsToggleOnlyOneSavedProfileAndDoNotInferSibling() {
        assertEquals("one", nextExpandedProvider(null, "one"))
        assertEquals("two", nextExpandedProvider("one", "two"))
        assertNull(nextExpandedProvider("two", "two"))
    }

    @Test fun micHistoryNeverReplaysStaleOrCrossCallMeasurements() {
        val wave = MicWaveWindow("local", 3)
        assertFalse(wave.accept(CallMicLevel("other", 1f, 1_000), 1_001))
        assertFalse(wave.accept(CallMicLevel("local", 1f, 1_000), 1_300))
        assertTrue(wave.accept(CallMicLevel("local", .25f, 1_300), 1_301))
        assertTrue(wave.accept(CallMicLevel("local", .8f, 1_350), 1_351))
        assertFalse(wave.accept(CallMicLevel("local", 1f, 1_340), 1_352))
        assertArrayEquals(floatArrayOf(0f, .25f, .8f), wave.snapshot(), .0001f)
        repeat(12) { wave.decline() }
        assertArrayEquals(FloatArray(3), wave.snapshot(), .0001f)
        wave.clear()
        assertArrayEquals(FloatArray(3), wave.snapshot(), .0001f)
    }

    @Test fun pickerSearchFiltersWithinTheProviderKindAndPreservesTheExactProfile() {
        val custom = com.orqen.harness.model.CustomProviderProfile(name = "Team Gateway",
            baseUrl = "http://localhost:8080/v1", model = "private-model", protocol = "openai-completions")
        val api = ProjectProviderChoice(ProviderProfile(ProviderKind.DEEPSEEK, model = "DeepSeek V4"), AgentKind.DEEPSEEK_HARNESS, null)
        val account = ProjectProviderChoice(ProviderProfile(ProviderKind.CLAUDE), AgentKind.DEEPSEEK_HARNESS, null)
        val saved = ProjectProviderChoice(custom.provider(), AgentKind.DEEPSEEK_HARNESS, "not configured", false)
        val choices = listOf(api, account, saved, saved)
        assertEquals(listOf(saved), filterComposerProviders(choices, " TEAM ", ProjectProviderGroup.CUSTOM))
        assertEquals(listOf(saved), filterComposerProviders(choices, "private-model", null))
        assertTrue(filterComposerProviders(choices, "team", ProjectProviderGroup.API).isEmpty())
        assertEquals(listOf(account), filterComposerProviders(choices, "", ProjectProviderGroup.ACCOUNT))
        assertFalse(filterComposerProviders(choices, "team", null).single().selectable)
    }
}
