package com.orqen.harness.ui

import com.orqen.harness.companion.CompanionGoal
import com.orqen.harness.companion.GoalMode
import com.orqen.harness.companion.GoalPhase
import com.orqen.harness.model.Project
import com.orqen.harness.model.ProjectType
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class CompanionDashboardPolicyTest {
    private val zone = ZoneId.of("Asia/Bangkok")
    private val now = Instant.parse("2026-12-20T02:00:00Z").toEpochMilli()
    private fun goal(id: String, at: Long, phase: GoalPhase = GoalPhase.WAITING) =
        requireNotNull(CompanionGoal.new(id, "Task", GoalMode.REMINDER, now, 0L, 0L, 1, id = id))
            .copy(dueAt = at, phase = phase)

    @Test fun emptyDashboardShowsZeroRealGoals() {
        val summary = dashboardGoals(emptyList(), now, zone)
        assertEquals(0, summary.active)
        assertEquals(0, summary.today)
        assertEquals(0, summary.attention)
        assertTrue(summary.rows.isEmpty())
    }

    @Test fun localDayCountsWaitingOnlyAndReviewIsNotSuccess() {
        val start = Instant.parse("2026-12-19T17:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-12-20T17:00:00Z").toEpochMilli()
        val summary = dashboardGoals(listOf(
            goal("yesterday", start - 1),
            goal("today-first", start),
            goal("today-last", end - 1),
            goal("tomorrow", end),
            goal("review", now, GoalPhase.REVIEW),
            goal("running", now, GoalPhase.RUNNING),
            goal("finished", now, GoalPhase.FINISHED_UNVERIFIED),
            goal("cancelled", now, GoalPhase.CANCELLED),
        ), now, zone)
        assertEquals(6, summary.active)
        assertEquals(2, summary.today)
        assertEquals(3, summary.attention)
        assertEquals(listOf("review", "running", "yesterday", "today-first", "today-last", "tomorrow"), summary.rows.map { it.id })
    }

    @Test fun recentProjectsKeepIdAndDoNotInventStatusFromTimestamp() {
        val a = Project(id = "a", name = "Same", description = "", language = "", updatedAtMillis = now - 20, type = ProjectType.ANDROID)
        val b = Project(id = "b", name = "Same", description = "", language = "", updatedAtMillis = now, type = ProjectType.GAME)
        val c = Project(id = "c", name = "Web", description = "", language = "", updatedAtMillis = now - 1, type = ProjectType.WEBSITE)
        val rows = dashboardProjects(listOf(a,b,c), mapOf("a" to ProjectWorkBadge.WORKING, "not-a-project" to ProjectWorkBadge.BUILDING))
        assertEquals(listOf("a","b","c"), rows.map { it.project.id })
        assertEquals(listOf(ProjectWorkBadge.WORKING,null,null), rows.map { it.badge })
        assertEquals(listOf(ProjectType.ANDROID,ProjectType.GAME,ProjectType.WEBSITE), rows.map { it.project.type })
    }

    @Test fun trackedDoesNotDuplicateRecentOrInventWorkFromTimestamps() {
        fun row(id: String, at: Long, badge: ProjectWorkBadge?) =
            DashboardProject(Project(id = id, name = id, description = "", language = "", updatedAtMillis = at), badge)
        val sections = dashboardProjectSections(listOf(
            row("working", 1, ProjectWorkBadge.WORKING),
            row("done", 2, ProjectWorkBadge.COMPLETED),
            row("recent", 3, null),
        ))
        assertEquals(listOf("working"), sections.tracked.map { it.project.id })
        assertEquals(listOf("recent", "done"), sections.recent.map { it.project.id })
    }

    @Test fun navigationKeepsUtilitiesAndPreservesPreviousTab() {
        assertEquals(listOf(RootScreen.HOME, RootScreen.CHAT, RootScreen.PROJECTS), rootTabs)
        assertEquals(RootScreen.HOME, rootBack(RootScreen.PROJECTS, RootScreen.PROJECTS))
        assertEquals(RootScreen.CHAT, rootBack(RootScreen.COMPANION, RootScreen.CHAT))
        assertEquals(RootScreen.PROJECTS, rootBack(RootScreen.SETTINGS, RootScreen.PROJECTS))
        assertEquals(RootScreen.SETTINGS, rootBack(RootScreen.AGENT, RootScreen.HOME))
        assertEquals(RootScreen.HOME, rootBack(RootScreen.AGENT, RootScreen.HOME, RootScreen.HOME))
    }
}
