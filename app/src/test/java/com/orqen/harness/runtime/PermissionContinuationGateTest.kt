package com.orqen.harness.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionContinuationGateTest {
    private val gate = PermissionContinuationGate()
    private var context = PermissionContinuationGate.Context("project", "project/chat")
    private val request = PermissionRequest(PermissionCategory.SWARM_WORKER_ACTION, "project", "chat")
    private var policy: PermissionDecision = PermissionDecision.Allow
    private var approval: (() -> Unit)? = null
    private var postedMessages = 0
    private var launchedRuns = 0

    private fun startSwarm() {
        if (!gate.mayProceed(context, request, { policy }, { context }, { _, run -> approval = run }, ::startSwarm)) return
        postedMessages++
        launchedRuns++
    }

    @Test
    fun oneAllowedSendPostsAndLaunchesExactlyOnce() {
        startSwarm()
        assertEquals(1, postedMessages)
        assertEquals(1, launchedRuns)
        // A second deliberate send of the same request remains a new submission.
        startSwarm()
        assertEquals(2, postedMessages)
        assertEquals(2, launchedRuns)
    }

    @Test
    fun deferredApprovalResumesExactlyOnceEvenIfTheCallbackRepeats() {
        policy = PermissionDecision.Ask(PermissionReason.MODE_CONFIRM_ALL)
        startSwarm()
        assertEquals(0, postedMessages)
        val approve = checkNotNull(approval)
        approve()
        approve()
        assertEquals(1, postedMessages)
        assertEquals(1, launchedRuns)
        startSwarm()
        assertEquals(1, postedMessages)
    }

    @Test
    fun approvalCannotRunInADifferentConversation() {
        policy = PermissionDecision.Ask(PermissionReason.MODE_CONFIRM_ALL)
        startSwarm()
        val approve = checkNotNull(approval)
        val original = context
        context = original.copy(chatKey = "project/another")
        approve()
        context = original
        approve()
        assertEquals(0, launchedRuns)
    }

    @Test
    fun terminalApprovalCannotCrossProjectOrWorkspaceRoot() {
        val selected = PermissionContinuationGate.Context("project", "project/chat:app")
        val terminal = PermissionRequest(PermissionCategory.TERMINAL_COMMAND, "project", "echo test")
        for (other in listOf(selected.copy(chatKey = "project/chat:other"), selected.copy(projectId = "another"))) {
            var visible = selected
            var ran = false
            var deferred: (() -> Unit)? = null
            assertFalse(gate.mayProceed(selected, terminal,
                { PermissionDecision.Ask(PermissionReason.MODE_CONFIRM_ALL) },
                { visible }, { _, proceed -> deferred = proceed }, { ran = true }))
            val approve = checkNotNull(deferred)
            visible = other
            approve()
            visible = selected
            approve()
            assertFalse(ran)
        }
    }

    @Test
    fun globalSettingsToolInstallsAskAndResumeWithoutAnActiveProject() {
        val settings = PermissionContinuationGate.Context(projectId = "", chatKey = "")
        for (stack in listOf("ANDROID", "CPP", "PHP")) {
            val install = PermissionRequest(PermissionCategory.PACKAGE_INSTALL, "", scopeKey = stack)
            var approved: (() -> Unit)? = null
            var installs = 0
            fun installFromSettings() {
                if (gate.mayProceed(
                        settings,
                        install,
                        { ProjectSafetyDefaults.decide(install) },
                        { settings },
                        { reason, run ->
                            assertEquals(PermissionReason.PACKAGE_INSTALL_ALWAYS_ASKS, reason)
                            approved = run
                        },
                        ::installFromSettings,
                    )
                ) installs++
            }
            installFromSettings()
            assertEquals(0, installs)
            val approve = checkNotNull(approved)
            approve()
            approve()
            assertEquals(1, installs)
        }
    }

    @Test
    fun unusedPermitDoesNotSurviveAnEarlyReturnFromRetry() {
        val ask = { PermissionDecision.Ask(PermissionReason.MODE_CONFIRM_ALL) }
        assertFalse(gate.mayProceed(context, request, ask, { context }, { _, run -> approval = run }, {}))
        checkNotNull(approval)()
        var askedAgain = false
        assertFalse(gate.mayProceed(context, request, ask, { context }, { _, _ -> askedAgain = true }, {}))
        assertTrue(askedAgain)
    }
}
