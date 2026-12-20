package com.orqen.harness.companion

import android.util.AtomicFile
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class CompanionDispatcherTest {
    @get:Rule val folder = TemporaryFolder()
    private val now = 1_800_000_000_000L
    private fun work() = requireNotNull(CompanionGoal.new("Goal", "Inspect project", GoalMode.PROJECT_WORK,
        now, 0, 900_000, 2, "p", "c", "grant", "g"))
    private fun store(file: File = File(folder.root, "goals.json")) = CompanionStore(AtomicFile(file))
    private class Host : CompanionGoalHost {
        var grant = "grant"
        var calls = 0
        var receipt: GoalReceipt? = null
        var saved: CompanionGoal? = null
        override fun companionTarget(projectId: String, chatId: String) = CompanionTarget(projectId, chatId, "DeepSeek", grant)
        override fun companionEnqueue(goal: CompanionGoal): Boolean {
            calls++
            saved = goal
            receipt = GoalReceipt.QUEUED
            return true
        }
        override fun companionReceipt(goal: CompanionGoal) = receipt.takeIf { saved?.queueId == goal.queueId }
        override fun projectStatus(projectId: String) = JSONObject().put("state", "failed")
    }
    @Test fun durableClaimAndSingleDispatchAcrossReopen() {
        val first = store()
        val goal = work()
        assertTrue(first.add(goal))
        val host = Host()
        CompanionDispatcher(first, host).tick(now)
        assertEquals(1, host.calls)
        assertEquals(GoalPhase.QUEUED, first.goals.value.single().phase)
        val reopened = store()
        CompanionDispatcher(reopened, host).tick(now + 10)
        assertEquals(1, host.calls)
        host.receipt = GoalReceipt.RUNNING
        CompanionDispatcher(reopened, host).tick(now + 20)
        assertEquals(GoalPhase.RUNNING, reopened.goals.value.single().phase)
        host.receipt = GoalReceipt.ENDED
        CompanionDispatcher(reopened, host).tick(now + 30)
        assertEquals(GoalPhase.WAITING, reopened.goals.value.single().phase)
        assertEquals(1, reopened.goals.value.single().runs)
        assertEquals(1, host.calls)
    }
    @Test fun staleRouteCannotDispatchAndCorruptLedgerFailsClosed() {
        val file = File(folder.root, "goals.json")
        val store = store(file)
        val old = work()
        assertTrue(store.add(old))
        val host = Host().apply { grant = "changed" }
        CompanionDispatcher(store, host).tick(now)
        assertEquals(0, host.calls)
        assertEquals(GoalPhase.REVIEW, store.goals.value.single().phase)
        assertFalse(store.replace(old, old.copy(title = "stale")))
        file.writeText("invalid")
        val broken = store(file)
        assertFalse(broken.readable)
        assertFalse(broken.add(old))
        assertEquals("invalid", file.readText())
    }
    @Test fun monitoringReportsChangeWithoutInvokingModelOrProjectRunner() {
        val store = store()
        assertTrue(store.add(requireNotNull(CompanionGoal.new("Watch", "Check", GoalMode.PROJECT_MONITOR,
            now, 0, 900_000, 2, projectId = "p"))))
        val host = Host()
        val events = mutableListOf<CompanionGoal>()
        val dispatcher = CompanionDispatcher(store, host) { events += it }
        dispatcher.tick(now)
        dispatcher.tick(now + 900_000)
        assertEquals(1, events.size)
        assertEquals(0, host.calls)
        assertEquals(GoalPhase.FINISHED_UNVERIFIED, store.goals.value.single().phase)
    }
}
