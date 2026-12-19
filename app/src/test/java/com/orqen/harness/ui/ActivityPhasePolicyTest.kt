package com.orqen.harness.ui

import com.orqen.harness.model.ActivityItem
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityPhasePolicyTest {
    @Test
    fun runtimeAndThaiThinkingStayThinkingEvenWhenTheyMentionTests() {
        assertEquals(ActivityPhaseKind.THINKING, ActivityPhasePolicy.classify("Think", "run tests"))
        assertEquals(ActivityPhaseKind.THINKING, ActivityPhasePolicy.classify("กำลังคิด…", ""))
        assertEquals(ActivityPhaseKind.ANALYZING, ActivityPhasePolicy.classify("กำลังวิเคราะห์", "compile"))
    }

    @Test
    fun actionGlyphUsesActualToolRatherThanFileName() {
        assertEquals(ActivityPhaseKind.READING, ActivityPhasePolicy.classify("Read completed", "build.gradle"))
        assertEquals(ActivityPhaseKind.WRITING, ActivityPhasePolicy.classify("Running Edit", "src/test/RepoTest.kt"))
        assertEquals(ActivityPhaseKind.COMMAND, ActivityPhasePolicy.classify("Bash", "git status", true))
        assertEquals(ActivityPhaseKind.TESTING, ActivityPhasePolicy.classify("Bash", "./gradlew test", true))
        assertEquals(ActivityPhaseKind.BUILDING, ActivityPhasePolicy.classify("Bash", "./gradlew assemble", true))
    }

    @Test
    fun activityCardShowsCurrentUnfinishedPhase() {
        val items = listOf(ActivityItem("Think", "", true), ActivityItem("Edit", "README.md", false))
        assertEquals(ActivityPhaseKind.WRITING, ActivityPhasePolicy.forCard(items, true))
        assertEquals(ActivityPhaseKind.DONE, ActivityPhasePolicy.forCard(items, false))
    }
}
