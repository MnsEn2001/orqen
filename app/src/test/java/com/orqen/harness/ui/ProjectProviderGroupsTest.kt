package com.orqen.harness.ui

import com.orqen.harness.data.AppPreferences
import com.orqen.harness.model.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = com.orqen.harness.OrqenApplication::class)
class ProjectProviderGroupsTest {
    @Test fun chooserKeepsEverySupportedProviderVisibleEvenWithAntigravityDefault() {
        val app = RuntimeEnvironment.getApplication()
        AppPreferences(app).agentKind = AgentKind.ANTIGRAVITY.name
        val vm = MainViewModel(app)
        vm.createProject("All project providers")
        val state = vm.state.value
        val rows = vm.projectProviderPicker(state, state.activeProject!!.id).choices
        val builtin = AgentKind.entries.flatMap(::providersForAgent).toSet() - ProviderKind.CUSTOM
        assertEquals(builtin, rows.filterNot { it.profile.isAntigravityRoute }.map { it.profile.kind }.toSet())
        val antigravity = rows.single { it.profile.isAntigravityRoute }
        assertEquals(ProjectProviderGroup.ACCOUNT, antigravity.group)
        assertNotNull(antigravity.issue)
        assertEquals(ProjectProviderGroup.API, rows.single { it.profile.kind == ProviderKind.LLM_ROUTER }.group)
    }

    @Test fun switchingProjectToAntigravityDoesNotSwitchTheAppOrAnotherProject() {
        val app = RuntimeEnvironment.getApplication()
        AppPreferences(app).agentKind = AgentKind.DEEPSEEK_HARNESS.name
        val vm = MainViewModel(app)
        vm.createProject("Antigravity project")
        val a = vm.state.value.activeProject!!
        assertTrue(vm.setProjectProvider(a.id, ANTIGRAVITY_PROJECT_SELECTION))
        vm.createProject("API project")
        val b = vm.state.value.activeProject!!
        assertTrue(vm.setProjectProvider(b.id, ProviderKind.LLM_ROUTER.name))
        val restored = MainViewModel(app)
        val snapshot = restored.state.value
        assertEquals(AgentKind.DEEPSEEK_HARNESS, snapshot.agentKind)
        assertEquals(AgentKind.ANTIGRAVITY, restored.projectAgentKind(snapshot, a.id))
        assertEquals(AgentKind.DEEPSEEK_HARNESS, restored.projectAgentKind(snapshot, b.id))
        assertEquals("Antigravity", restored.projectProviderPicker(snapshot, a.id).selectedLabel)
        assertEquals("OpenRouter", restored.projectProviderPicker(snapshot, b.id).selectedLabel)
    }

    @Test fun customProfilesAppearWithTheirOwnEngineInsteadOfTheCurrentAppEngine() {
        val app = RuntimeEnvironment.getApplication()
        val custom = CustomProviderProfile(name = "Private API fixture", baseUrl = "https://example.test/v1",
            model = "project-model", engine = AgentKind.CLAUDE_CODE)
        AppPreferences(app).apply {
            agentKind = AgentKind.ANTIGRAVITY.name
            assertTrue(saveCustomProvider(custom))
        }
        val vm = MainViewModel(app)
        vm.createProject("Cross-engine custom provider")
        val state = vm.state.value
        val project = state.activeProject!!.id
        val row = vm.projectProviderPicker(state, project).choices.single { it.profile.customProfileId == custom.id }
        assertEquals(ProjectProviderGroup.CUSTOM, row.group)
        assertEquals(AgentKind.CLAUDE_CODE, row.engine)
        assertTrue(vm.setProjectProvider(project, row.profile.selectionId))
        assertEquals(AgentKind.CLAUDE_CODE, vm.projectAgentKind(vm.state.value, project))
        assertEquals(AgentKind.ANTIGRAVITY, vm.state.value.agentKind)
    }

    @Test fun unavailableUpstreamRoutesDoNotBecomeCallableAndAccountIsNotAnApiProfile() {
        assertNull(projectRuntimeForProvider(ProviderKind.OPENCODE_ZEN, AgentKind.ANTIGRAVITY))
        val profile = antigravityProjectProfile("fixture-model")
        assertEquals(ANTIGRAVITY_PROJECT_SELECTION, profile.selectionId)
        val account = requireNotNull(com.orqen.harness.runtime.ManagedDshRoute.from(profile))
        assertTrue(account.accountTransport)
        assertEquals("", account.baseUrl)
        val binding = ProjectProviderBinding.capture(profile, AgentKind.ANTIGRAVITY)
        assertFalse(binding.matches(profile, AgentKind.CLAUDE_CODE))
        assertEquals(AgentKind.DEEPSEEK_HARNESS,
            projectExecutionAgent(AgentKind.DEEPSEEK_HARNESS, binding, global = true))
    }
    @Test fun choosingWhileBusyPersistsNextProviderWithoutChangingTheRunningBinding() {
        val app = RuntimeEnvironment.getApplication()
        AppPreferences(app).agentKind = AgentKind.DEEPSEEK_HARNESS.name
        val vm = MainViewModel(app)
        vm.createProject("Queued provider project")
        val state = vm.state.value
        val project = state.activeProject!!.id
        assertTrue(vm.setProjectProvider(project, ProviderKind.DEEPSEEK.name))
        @Suppress("UNCHECKED_CAST")
        val mutableState = MainViewModel::class.java.getDeclaredField("_state").apply { isAccessible = true }
            .get(vm) as kotlinx.coroutines.flow.MutableStateFlow<AppUiState>
        mutableState.value = mutableState.value.copy(isRunning = true)
        assertTrue(vm.setProjectProvider(project, ProviderKind.OPENCODE_GO.name))
        assertEquals(ProviderKind.DEEPSEEK.name, vm.projectProviderSelection(project))
        val pending = vm.projectProviderPicker(vm.state.value, project)
        assertTrue(pending.pendingProjectSelection)
        assertEquals(ProviderKind.OPENCODE_GO.name, pending.selectedProfile)
        assertFalse(vm.applyQueuedProjectProvider(project))
        mutableState.value = mutableState.value.copy(isRunning = false)
        assertTrue(vm.applyQueuedProjectProvider(project))
        assertEquals(ProviderKind.OPENCODE_GO.name, vm.projectProviderSelection(project))
        assertEquals(ProviderKind.OPENCODE_GO, vm.projectComposerProvider(vm.state.value).kind)
        assertFalse(vm.projectProviderPicker(vm.state.value, project).pendingProjectSelection)
    }
}
