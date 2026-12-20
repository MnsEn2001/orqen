package com.orqen.harness.runtime

import android.app.Application
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import com.orqen.harness.model.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepairApprovalRoutingTest {
    private class Bridge : RuntimeBridge {
        override val events = emptyFlow<RuntimeEvent>()
        val received = CompletableDeferred<Pair<ToolRequest, Boolean>>()
        val rememberReceived = CompletableDeferred<Boolean>()
        override suspend fun startSession(projectId: String, projectSlug: String, projectKind: ProjectKind, prompt: String,
            conversationHistory: List<ChatMessage>, provider: ProviderProfile, selectedSkill: String?) = "repair"
        override suspend fun respondToApproval(request: ToolRequest, approved: Boolean) { received.complete(request to approved) }
        override suspend fun respondToProjectApproval(request: ToolRequest, approved: Boolean, remember: Boolean) {
            rememberReceived.complete(remember)
            respondToApproval(request, approved)
        }
        override suspend fun stopSession(sessionId: String) = Unit
        override suspend fun stopActiveSession() = Unit
        override suspend fun acceptLastChanges(projectId: String) = Unit
        override suspend fun loadPendingChanges(projectId: String) = emptyList<ChangeItem>()
        override suspend fun undoFileChange(projectId: String, chatId: String, path: String) = false
        override suspend fun acceptFileChange(projectId: String, path: String) = false
    }

    private fun delete(session: String) = ToolRequest(sessionId = session, toolName = "delete_file",
        explanation = "Remove the obsolete fixture.", affectedPaths = listOf("app/old.kt"), risk = RiskLevel.HIGH)

    @Test fun chatCanClaimAnExactRepairRequestOnceAndNotFromAnotherConversation() {
        val app: Application = RuntimeEnvironment.getApplication()
        AgentRunHost.install(app)
        val bridge = Bridge()
        val lease = requireNotNull(AgentRunHost.beginRepairApprovals("project", "chat", bridge))
        try {
            val request = delete("repair")
            AgentRunHost.observeRepairApproval(lease, RuntimeEvent.SessionStarted("repair"))
            AgentRunHost.observeRepairApproval(lease, RuntimeEvent.ToolRequested("repair", request))
            assertNull(AgentRunHost.liveApprovalRequest("project", "other"))
            assertEquals(request, AgentRunHost.liveApprovalRequest("project", "chat"))
            assertFalse(AgentRunHost.respondToApproval(request.copy(affectedPaths = listOf("different.kt")), true))
            assertTrue(AgentRunHost.respondToApproval(request, true))
            assertFalse(AgentRunHost.respondToApproval(request, true))
            assertEquals(request to true, runBlocking { withTimeout(3_000L) { bridge.received.await() } })
        } finally { AgentRunHost.endRepairApprovals(lease) }
    }

    @Test fun notificationActionsAreShownAndDispatchedToTheRepairThatRequestedThem() {
        val app: Application = RuntimeEnvironment.getApplication()
        AgentRunHost.install(app)
        val bridge = Bridge()
        val lease = requireNotNull(AgentRunHost.beginRepairApprovals("project", "chat", bridge))
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            service.onStartCommand(Intent(RuntimeExecutionService.ACTION_START)
                .putExtra(RuntimeExecutionService.EXTRA_COORDINATED_TASK, true)
                .putExtra(RuntimeExecutionService.EXTRA_TASK_STAGE, "CLOUD_REPAIR"), 0, 1)
            val request = delete("repair")
            AgentRunHost.observeRepairApproval(lease, RuntimeEvent.SessionStarted("repair"))
            AgentRunHost.observeRepairApproval(lease, RuntimeEvent.ToolRequested("repair", request))
            shadowOf(Looper.getMainLooper()).idle()

            val manager = shadowOf(service.getSystemService(NotificationManager::class.java))
            val notice = requireNotNull(manager.getNotification(43))
            assertEquals("runtime-approvals", notice.channelId)
            assertEquals(2, notice.actions.size)
            assertTrue(notice.actions.all { it.isAuthenticationRequired })
            // Use the exact explicit Intent emitted by the action. Robolectric does not
            // model OEM heads-up UI/SystemUI authentication or Android's PendingIntent dispatch.
            val action = shadowOf(notice.actions.first().actionIntent)
            assertTrue(action.isBroadcast)
            val intent = action.savedIntent
            assertEquals(RuntimeNotificationApprovalReceiver::class.java.name, intent.component?.className)
            val keyguard = shadowOf(app.getSystemService(KeyguardManager::class.java))
            val receiver = RuntimeNotificationApprovalReceiver()
            keyguard.setIsDeviceLocked(true)
            keyguard.setKeyguardLocked(true)
            receiver.onReceive(app, intent)
            assertFalse(bridge.received.isCompleted)
            assertEquals(request, AgentRunHost.liveApprovalRequest("project", "chat"))
            keyguard.setIsDeviceLocked(false)
            keyguard.setKeyguardLocked(false)
            receiver.onReceive(app, intent)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(request to true, runBlocking { withTimeout(3_000L) { bridge.received.await() } })
            assertNull(AgentRunHost.liveApprovalRequest("project", "chat"))
            shadowOf(Looper.getMainLooper()).idle()
            assertNull(manager.getNotification(43))
        } finally {
            AgentRunHost.endRepairApprovals(lease)
            controller.destroy()
        }
    }
    @Test fun notificationExposesAllThreeActionsForBoundedGodotEditAndRoutesRememberOnce() {
        val app: Application = RuntimeEnvironment.getApplication()
        AgentRunHost.install(app)
        val bridge = Bridge()
        val lease = requireNotNull(AgentRunHost.beginRepairApprovals("project", "chat", bridge))
        val controller = Robolectric.buildService(RuntimeExecutionService::class.java).create()
        try {
            val service = controller.get()
            service.onStartCommand(Intent(RuntimeExecutionService.ACTION_START)
                .putExtra(RuntimeExecutionService.EXTRA_COORDINATED_TASK, true)
                .putExtra(RuntimeExecutionService.EXTRA_TASK_STAGE, "CLOUD_REPAIR"), 0, 1)
            val request = ToolRequest(sessionId = "repair", toolName = "edit_file",
                explanation = "Update movement settings in one verified block.",
                affectedPaths = listOf("scripts/Player.gd"), risk = RiskLevel.REVIEW, canRememberForProject = true)
            AgentRunHost.observeRepairApproval(lease, RuntimeEvent.SessionStarted("repair"))
            AgentRunHost.observeRepairApproval(lease, RuntimeEvent.ToolRequested("repair", request))
            shadowOf(Looper.getMainLooper()).idle()
            val manager = shadowOf(service.getSystemService(NotificationManager::class.java))
            val actions = requireNotNull(manager.getNotification(43)).actions
            assertEquals(3, actions.size)
            assertTrue(actions.all { it.isAuthenticationRequired })
            val intents = actions.map { shadowOf(it.actionIntent).savedIntent }
            assertEquals(3, intents.map { it.action }.distinct().size)
            val remember = intents.single { it.action?.endsWith("ALLOW_PROJECT_EDITS") == true }
            val keyguard = shadowOf(app.getSystemService(KeyguardManager::class.java))
            keyguard.setIsDeviceLocked(false)
            keyguard.setKeyguardLocked(false)
            RuntimeNotificationApprovalReceiver().onReceive(app, remember)
            assertFalse(AgentRunHost.respondToApproval(request, false))
            assertEquals(request to true, runBlocking { withTimeout(3_000L) { bridge.received.await() } })
            assertTrue(runBlocking { withTimeout(3_000L) { bridge.rememberReceived.await() } })
        } finally {
            AgentRunHost.endRepairApprovals(lease)
            controller.destroy()
        }
    }

    @Test fun persistedProjectGrantCanBeRevokedWithoutChangingOtherProjects() {
        val app: Application = RuntimeEnvironment.getApplication()
        val scope = PermissionPolicy.MANAGED_PROJECT_EDIT_SCOPE
        val category = PermissionCategory.FILE_WRITE
        fun store() = com.orqen.harness.data.AgentSettingsStore(com.orqen.harness.data.AppPreferences(app))
        store().rememberApproval("p", category, scope)
        store().rememberApproval("other", category, scope)
        assertTrue(PermissionPolicy(PermissionMode.FULL_ACCESS, store().approvalsFor("p")).hasManagedProjectEditApproval("p"))
        assertFalse(PermissionPolicy(PermissionMode.FULL_ACCESS, store().approvalsFor("p")).hasManagedProjectEditApproval("other"))
        store().revokeApproval("p", category, scope)
        assertFalse(PermissionPolicy(PermissionMode.FULL_ACCESS, store().approvalsFor("p")).hasManagedProjectEditApproval("p"))
        assertTrue(PermissionPolicy(PermissionMode.FULL_ACCESS, store().approvalsFor("other")).hasManagedProjectEditApproval("other"))
    }
    @Test fun unsavedProjectDoesNotDisplayMaximumOrCreateAnExplicitGrant() {
        val store = com.orqen.harness.data.AgentSettingsStore(
            com.orqen.harness.data.AppPreferences(RuntimeEnvironment.getApplication()))
        assertEquals(PermissionMode.FULL_AUTO, store.projectPermissionMode("new-workspace"))
        assertFalse(store.explicitlyAllowsMaximumProjectAutomation("new-workspace"))
    }

    @Test fun projectPermissionChoiceDoesNotChangeAnotherProjectOrAppDefault() {
        val app: Application = RuntimeEnvironment.getApplication()
        val prefs = com.orqen.harness.data.AppPreferences(app)
        val store = com.orqen.harness.data.AgentSettingsStore(prefs)
        store.setPermissionModeForAllProjects(PermissionMode.CONFIRM_RISKY)
        store.setProjectPermissionMode("alpha", PermissionMode.CONFIRM_ALL)
        store.setProjectPermissionMode("beta", PermissionMode.FULL_AUTO)

        val reopened = com.orqen.harness.data.AgentSettingsStore(com.orqen.harness.data.AppPreferences(app))
        assertEquals(PermissionMode.CONFIRM_ALL, reopened.projectPermissionMode("alpha"))
        assertEquals(PermissionMode.FULL_AUTO, reopened.projectPermissionMode("beta"))
        assertEquals(PermissionMode.CONFIRM_RISKY, reopened.projectPermissionMode("unconfigured"))
        assertFalse(reopened.explicitlyAllowsMaximumProjectAutomation("alpha"))
    }

    @Test fun explicitAllProjectsModeReplacesOverridesAndASeparateProjectCanOptOut() {
        val app: Application = RuntimeEnvironment.getApplication()
        val prefs = com.orqen.harness.data.AppPreferences(app)
        val store = com.orqen.harness.data.AgentSettingsStore(prefs)
        store.setProjectPermissionMode("web", PermissionMode.CONFIRM_ALL)
        assertFalse(store.explicitlyAllowsMaximumProjectAutomation("new"))
        store.setPermissionModeForAllProjects(PermissionMode.FULL_ACCESS)
        assertEquals(PermissionMode.FULL_ACCESS, store.projectPermissionMode("web"))
        assertTrue(store.explicitlyAllowsMaximumProjectAutomation("new"))
        store.setProjectPermissionMode("web", PermissionMode.CONFIRM_RISKY)
        assertFalse(store.explicitlyAllowsMaximumProjectAutomation("web"))
        assertEquals(PermissionMode.CONFIRM_RISKY, store.projectPermissionMode("web"))
        assertTrue(store.explicitlyAllowsMaximumProjectAutomation("android"))
    }

    @Test fun recoverableWorkspaceModeRequiresFreshOptInAndPersistsAcrossProjects() {
        val app: Application = RuntimeEnvironment.getApplication()
        fun store() = com.orqen.harness.data.AgentSettingsStore(com.orqen.harness.data.AppPreferences(app))
        store().setPermissionModeForAllProjects(PermissionMode.FULL_ACCESS)
        assertFalse(store().allowsRecoverableWorkspaceEdits("game"))
        store().setPermissionModeForAllProjects(PermissionMode.FULL_ACCESS, recoverableEdits = true)
        assertTrue(store().allowsRecoverableWorkspaceEdits("fresh-game"))
        assertTrue(store().allowsRecoverableWorkspaceEdits("existing-web"))
        store().setProjectPermissionMode("existing-web", PermissionMode.CONFIRM_ALL)
        assertFalse(store().allowsRecoverableWorkspaceEdits("existing-web"))
        assertTrue(store().allowsRecoverableWorkspaceEdits("fresh-game"))
        store().setPermissionModeForAllProjects(PermissionMode.FULL_AUTO, recoverableEdits = true)
        assertFalse(store().allowsRecoverableWorkspaceEdits("fresh-game"))
    }

    @Test fun godotTrustIsExplicitScopedPersistentAndRevocable() {
        val app: Application = RuntimeEnvironment.getApplication()
        fun store() = com.orqen.harness.data.AgentSettingsStore(com.orqen.harness.data.AppPreferences(app))
        val root = java.nio.file.Paths.get("/workspace/game")
        val otherRoot = java.nio.file.Paths.get("/workspace/other-game")
        store().setPermissionModeForAllProjects(PermissionMode.FULL_ACCESS, recoverableEdits = true)
        assertFalse(store().trustsGodotRoot("game", root))
        store().rememberGodotRoot("game", root)
        assertTrue(store().trustsGodotRoot("game", root))
        assertFalse(store().trustsGodotRoot("other", root))
        assertFalse(store().trustsGodotRoot("game", otherRoot))
        store().forgetGodotRoot("game")
        assertFalse(store().trustsGodotRoot("game", root))
        store().rememberGodotRoot("game", root)
        store().setPermissionModeForAllProjects(PermissionMode.FULL_AUTO)
        assertFalse(store().trustsGodotRoot("game", root))
        store().setPermissionModeForAllProjects(PermissionMode.FULL_ACCESS, recoverableEdits = true)
        assertFalse(store().trustsGodotRoot("game", root))
    }

}
