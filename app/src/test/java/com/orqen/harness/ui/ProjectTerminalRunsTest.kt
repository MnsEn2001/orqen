package com.orqen.harness.ui

import org.junit.Assert.*
import org.junit.Test

class ProjectTerminalRunsTest {
    @Test fun concurrentProjectsOwnIndependentHandlesAndStopFlags() {
        val runs = ProjectTerminalRuns()
        val alpha = requireNotNull(runs.start("a", "src"))
        val beta = requireNotNull(runs.start("b", "src"))
        assertNull(runs.start("a", "another"))
        assertNull(runs.matching("a", "another"))
        assertSame(alpha, runs.matching("a", "src"))
        alpha.stopRequested = true
        assertFalse(beta.stopRequested)
        assertTrue(runs.finish(alpha))
        assertSame(beta, runs.get("b"))
        assertTrue(runs.busy())
    }

    @Test fun lateCompletionCannotReleaseReplacement() {
        val runs = ProjectTerminalRuns()
        val old = requireNotNull(runs.start("same", "first"))
        assertTrue(runs.finish(old))
        val replacement = requireNotNull(runs.start("same", "second"))
        assertFalse(runs.finish(old))
        assertSame(replacement, runs.get("same"))
        assertNull(runs.matching("same", "first"))
        assertTrue(runs.finish(replacement))
        assertFalse(runs.busy())
    }
}
