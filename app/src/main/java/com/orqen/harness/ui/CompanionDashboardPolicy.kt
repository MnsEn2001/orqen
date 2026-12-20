package com.orqen.harness.ui

import com.orqen.harness.companion.CompanionGoal
import com.orqen.harness.companion.GoalPhase
import com.orqen.harness.model.Project
import java.time.Instant
import java.time.ZoneId

internal data class DashboardGoalSummary(
    val active: Int,
    val today: Int,
    val attention: Int,
    val rows: List<CompanionGoal>,
)

/** Read-only projection of the durable goal ledger. No imaginary tasks or completion receipts. */
internal fun dashboardGoals(goals: List<CompanionGoal>, now: Long, zone: ZoneId): DashboardGoalSummary {
    val active = goals.filterNot { it.terminal }
    val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
    val until = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return DashboardGoalSummary(
        active = active.size,
        today = active.count { it.phase == GoalPhase.WAITING && it.dueAt >= start && it.dueAt < until },
        attention = active.count { it.phase == GoalPhase.REVIEW || it.due(now) },
        rows = active.sortedWith(compareBy<CompanionGoal> {
            when (it.phase) {
                GoalPhase.REVIEW -> 0
                GoalPhase.RUNNING, GoalPhase.CLAIMING, GoalPhase.QUEUED -> 1
                else -> 2
            }
        }.thenBy { it.dueAt }.thenBy { it.id }),
    )
}

internal data class DashboardProject(val project: Project, val badge: ProjectWorkBadge?)

/** Prioritize owned live work, then the actual stored update timestamp. Never infer success. */
internal fun dashboardProjects(projects: List<Project>, badges: Map<String, ProjectWorkBadge?>): List<DashboardProject> =
    projects.map { DashboardProject(it, badges[it.id]) }.sortedWith(
        compareByDescending<DashboardProject> {
            it.badge != null && it.badge != ProjectWorkBadge.COMPLETED
        }.thenByDescending { it.project.updatedAtMillis }.thenBy { it.project.id }
    )
