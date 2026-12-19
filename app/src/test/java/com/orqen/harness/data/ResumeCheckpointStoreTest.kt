package com.orqen.harness.data

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class ResumeCheckpointStoreTest {
    private fun operation(id: String, owner: String = "run-a") =
        ResumeCheckpoint(id, CheckpointOperation.FILE_EDIT, CheckpointStatus.RUNNING, "settings.gradle.kts",
            ownerRunId = owner)

    @Test fun concurrentWritersDoNotLoseUpdatesAndCannotRepeatCallIds() {
        val backing = ConcurrentHashMap<String, String>()
        fun store() = ResumeCheckpointStore(backing::get, { key, value -> backing[key] = value })
        val pool = Executors.newFixedThreadPool(6)
        try {
            val jobs = (0 until 60).map { n ->
                pool.submit<Boolean> { store().record("p/c", operation("$n")) }
            }
            assertTrue(jobs.all { it.get(5, TimeUnit.SECONDS) })
            assertEquals(60, store().load("p/c").size)
            assertFalse(store().record("p/c", operation("12", "run-b")))
            assertFalse(store().complete("p/c", "12", CheckpointStatus.COMPLETED, ownerRunId = "run-b"))
            assertTrue(store().complete("p/c", "12", CheckpointStatus.COMPLETED, ownerRunId = "run-a"))
            assertFalse(store().complete("p/c", "12", CheckpointStatus.FAILED, ownerRunId = "run-a"))
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun ordinaryReadsNeverAlterRunningAndExplicitRecoveryChecksOwner() {
        val backing = mutableMapOf<String, String>()
        fun reopen() = ResumeCheckpointStore(backing::get, { key, value -> backing[key] = value })
        reopen().record("p/c", operation("dead"))
        reopen().record("p/c", operation("live", "run-b"))
        assertEquals(listOf(CheckpointStatus.RUNNING, CheckpointStatus.RUNNING), reopen().load("p/c").map { it.status })
        val recovered = reopen().loadForRecovery("p/c") { it.ownerRunId == "run-a" }
        assertEquals(listOf(CheckpointStatus.UNCERTAIN, CheckpointStatus.RUNNING), recovered.map { it.status })
        assertEquals(recovered, reopen().load("p/c"))
        assertFalse(reopen().resolveUncertain("p/c", "dead", true, ""))
        assertTrue(reopen().resolveUncertain("p/c", "dead", true, "verified after digest"))
        assertEquals(CheckpointStatus.COMPLETED, reopen().load("p/c").first().status)
    }
}
