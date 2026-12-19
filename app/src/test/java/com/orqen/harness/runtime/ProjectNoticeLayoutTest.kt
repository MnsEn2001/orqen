package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Test

class ProjectNoticeLayoutTest {
    @Test fun eachLiveRunGetsOneIndependentNotice() {
        assertEquals(ProjectNoticeLayout("a", setOf("b")), projectNoticeLayout(null, listOf("a", "b")))
        assertEquals(ProjectNoticeLayout("a", setOf("b")), projectNoticeLayout("a", listOf("b", "a")))
    }
    @Test fun finishingEitherRunKeepsTheOtherAndNeverLeavesAStaleNotice() {
        assertEquals(ProjectNoticeLayout("b", emptySet()), projectNoticeLayout("a", listOf("b")))
        assertEquals(ProjectNoticeLayout("a", emptySet()), projectNoticeLayout("a", listOf("a")))
        assertEquals(ProjectNoticeLayout(null, emptySet()), projectNoticeLayout("a", emptyList()))
    }
}
