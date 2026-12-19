package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Test

class RuntimeForegroundLifecycleTest {
    @Test fun providerCannotCloseOwnedPipelineOrPostLateDuplicate() {
        assertFalse(RuntimeForegroundLifecycle.acceptsLifecycle(true, false, true, terminal = true))
        assertFalse(RuntimeForegroundLifecycle.acceptsLifecycle(false, false, false, terminal = true))
        assertTrue(RuntimeForegroundLifecycle.acceptsLifecycle(true, true, true, terminal = true))
        assertTrue(RuntimeForegroundLifecycle.acceptsLifecycle(false, false, true, terminal = true))
    }

    @Test fun providerRestartCannotTakeOverAnOwnedBuild() {
        assertFalse(RuntimeForegroundLifecycle.acceptsLifecycle(true, false, true, terminal = false))
        assertTrue(RuntimeForegroundLifecycle.acceptsLifecycle(false, false, false, terminal = false))
    }

    @Test fun sharedClockDoesNotResetAcrossBuildStageOrStickyRestoration() {
        val start = RuntimeForegroundLifecycle.startWall(0L, 50L, running = false, owned = true)
        assertEquals(50L, RuntimeForegroundLifecycle.startWall(start, 9000L, running = true, owned = true))
        assertEquals(50L, RuntimeForegroundLifecycle.startWall(start, 12000L, running = false, owned = true))
        assertEquals(13000L, RuntimeForegroundLifecycle.startWall(0L, 13000L, running = false, owned = false))
    }
    @Test fun pausedCheckpointAndCachedCloudStateCannotKeepAFailedTurnRunning() {
        assertEquals(RuntimeForegroundLifecycle.AgentEnd.STOP_FAILED, RuntimeForegroundLifecycle.agentEnd(
            ownsTerminalEvent = true, failed = true, liveOwner = false,
            newBuildHandoff = false,
        ))
    }

    @Test fun failedTurnDoesNotStopALiveBuildOtherOwnerOrNewVerificationHandoff() {
        assertEquals(RuntimeForegroundLifecycle.AgentEnd.KEEP, RuntimeForegroundLifecycle.agentEnd(
            ownsTerminalEvent = true, failed = true, liveOwner = true,
            newBuildHandoff = false,
        ))
        assertEquals(RuntimeForegroundLifecycle.AgentEnd.KEEP, RuntimeForegroundLifecycle.agentEnd(
            ownsTerminalEvent = true, failed = true, liveOwner = false,
            newBuildHandoff = true,
        ))
        assertEquals(RuntimeForegroundLifecycle.AgentEnd.KEEP, RuntimeForegroundLifecycle.agentEnd(
            ownsTerminalEvent = false, failed = true, liveOwner = false,
            newBuildHandoff = false,
        ))
    }

    @Test fun successfulTurnFinalizesTranscriptUnlessARealBuildTakesOver() {
        assertEquals(RuntimeForegroundLifecycle.AgentEnd.FINALIZE_SUMMARY, RuntimeForegroundLifecycle.agentEnd(
            ownsTerminalEvent = true, failed = false, liveOwner = false,
            newBuildHandoff = false,
        ))
        assertEquals(RuntimeForegroundLifecycle.AgentEnd.KEEP, RuntimeForegroundLifecycle.agentEnd(
            ownsTerminalEvent = true, failed = false, liveOwner = false,
            newBuildHandoff = true,
        ))
    }
    @Test fun lostUiReceiptOnlyRetiresTheSettledAgentEpoch() {
        fun canRetire(agentStage: Boolean, notice: Long, settled: Long, global: Long, hostLive: Boolean) =
            RuntimeForegroundLifecycle.shouldRetireAgentNotice(true, true, agentStage, notice, settled, global, hostLive)
        assertTrue(canRetire(true, 4, 4, 4, false))
        assertFalse(canRetire(false, 4, 4, 4, false)) // CI owns the notice
        assertFalse(canRetire(true, 4, 3, 4, false)) // late receipt from a previous run
        assertFalse(canRetire(true, 4, 4, 5, false)) // new task is taking ownership
        assertFalse(canRetire(true, 4, 4, 4, true))  // real work still in flight
    }

}
