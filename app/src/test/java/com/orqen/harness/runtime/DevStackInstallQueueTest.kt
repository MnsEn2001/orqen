package com.orqen.harness.runtime

import com.orqen.harness.model.DevStack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DevStackInstallQueueTest {
    @Test
    fun retryKeepsSuccessHistoryAndOnlyRequeuesUnfinishedSelections() {
        val saved = listOf(
            DevStackInstallItem(DevStack.PHP, DevStackInstallStatus.INSTALLED),
            DevStackInstallItem(DevStack.CPP, DevStackInstallStatus.INTERRUPTED),
            DevStackInstallItem(DevStack.ANDROID, DevStackInstallStatus.FAILED, "Network error"),
        )
        assertEquals(listOf(DevStack.CPP, DevStack.ANDROID), retryableDevStacks(saved, emptySet()))
        assertEquals(listOf(DevStack.CPP), retryableDevStacks(saved, setOf(DevStack.ANDROID)))
        val retried = nextDevStackBatch(saved, listOf(DevStack.CPP))
        assertEquals(listOf(DevStack.CPP, DevStack.PHP, DevStack.ANDROID), retried.map { it.stack })
        assertEquals(listOf(DevStackInstallStatus.QUEUED, DevStackInstallStatus.INSTALLED, DevStackInstallStatus.FAILED), retried.map { it.status })
        assertEquals("Network error", retried.last().error)
    }

    @Test
    fun sourceOrderAndFailuresDoNotSkipLaterItems() = runBlocking {
        val selection = listOf(DevStack.PHP, DevStack.WEB, DevStack.CPP, DevStack.PHP, DevStack.ANDROID)
        val executions = mutableListOf<DevStack>()
        val events = mutableListOf<DevStackInstallItem>()
        runDevStackInstalls(selection, install = { stack, progress ->
            executions += stack
            progress(RuntimeInstallProgress("Checking", 0.5f))
            if (stack == DevStack.CPP) error("No network")
        }, update = { events.add(it) })
        assertEquals(listOf(DevStack.PHP, DevStack.CPP, DevStack.ANDROID), executions)
        assertEquals(listOf(DevStackInstallStatus.INSTALLED, DevStackInstallStatus.FAILED, DevStackInstallStatus.INSTALLED),
            events.filterNot { it.status.active }.map { it.status })
        assertEquals("No network", events.first { it.status == DevStackInstallStatus.FAILED }.error)
        assertEquals(3, events.count { it.progress != null })
    }

    @Test
    fun cancelledInstallNeverStartsNextAndRecoveryOnlyMarksUnfinishedItems() = runBlocking {
        val events = mutableListOf<DevStackInstallItem>()
        val cancelled = runCatching {
            runDevStackInstalls(listOf(DevStack.CPP, DevStack.ANDROID), install = { _, _ ->
                throw CancellationException("Interrupted")
            }, update = { events.add(it) })
        }.exceptionOrNull()
        assertTrue(cancelled is CancellationException)
        assertEquals(listOf(DevStack.CPP), events.map { it.stack })
        val saved = listOf(
            DevStackInstallItem(DevStack.PHP, DevStackInstallStatus.INSTALLED),
            DevStackInstallItem(DevStack.CPP, DevStackInstallStatus.INSTALLING),
            DevStackInstallItem(DevStack.ANDROID, DevStackInstallStatus.QUEUED),
        )
        assertEquals(listOf(DevStackInstallStatus.INSTALLED, DevStackInstallStatus.INTERRUPTED, DevStackInstallStatus.INTERRUPTED),
            recoverDevStackInstalls(saved).map { it.status })
    }
}
