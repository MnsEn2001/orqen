package com.orqen.harness.companion

import org.json.JSONObject
import java.util.UUID

/** Host-owned goal; an LLM never writes a queue receipt or a completion. */
internal enum class GoalPhase { WAITING, CLAIMING, QUEUED, RUNNING, REVIEW, FINISHED_UNVERIFIED, CANCELLED }
internal enum class GoalMode { REMINDER, PROJECT_WORK, PROJECT_MONITOR }
internal enum class GoalReceipt { QUEUED, RUNNING, ENDED, FAILED, REVIEW, CANCELLED }

internal data class CompanionGoal(
    val id: String,
    val title: String,
    val instruction: String,
    val mode: GoalMode,
    val projectId: String = "",
    val chatId: String = "",
    val routeGrant: String = "",
    val dueAt: Long,
    val intervalMillis: Long = 0,
    val maxRuns: Int = 1,
    val runs: Int = 0,
    val phase: GoalPhase = GoalPhase.WAITING,
    val occurrence: Int = 0,
    val queueId: String = "",
    val detail: String = "",
    val notifiedOccurrence: Int = -1,
) {
    val operationId get() = "companion:$id:$occurrence"
    val terminal get() = phase in setOf(GoalPhase.FINISHED_UNVERIFIED, GoalPhase.CANCELLED)
    fun due(now: Long) = phase == GoalPhase.WAITING && dueAt <= now && runs < maxRuns

    fun json() = JSONObject().put("id", id).put("title", title).put("instruction", instruction)
        .put("mode", mode.name).put("project", projectId).put("chat", chatId).put("grant", routeGrant)
        .put("due", dueAt).put("interval", intervalMillis).put("max", maxRuns).put("runs", runs)
        .put("phase", phase.name).put("occurrence", occurrence).put("queue", queueId)
        .put("detail", detail).put("notified", notifiedOccurrence)

    companion object {
        const val MIN_INTERVAL = 15 * 60 * 1000L
        const val MAX_INTERVAL = 30 * 24 * 60 * 60 * 1000L
        fun new(title: String, instruction: String, mode: GoalMode, now: Long, delayMillis: Long,
                intervalMillis: Long, maxRuns: Int, projectId: String = "", chatId: String = "",
                grant: String = "", id: String = UUID.randomUUID().toString()): CompanionGoal? {
            if (title.trim().length !in 1..100 || instruction.trim().length !in 1..3000 ||
                delayMillis !in 0..MAX_INTERVAL || now <= 0 || now > Long.MAX_VALUE - MAX_INTERVAL ||
                (intervalMillis != 0L && intervalMillis !in MIN_INTERVAL..MAX_INTERVAL) ||
                maxRuns !in 1..30 || (intervalMillis == 0L && maxRuns != 1) ||
                (mode == GoalMode.PROJECT_WORK && (projectId.isBlank() || chatId.isBlank() || grant.isBlank())) ||
                (mode == GoalMode.PROJECT_MONITOR && projectId.isBlank())) return null
            return CompanionGoal(id, title.trim(), instruction.trim(), mode, projectId, chatId, grant,
                now + delayMillis, intervalMillis, maxRuns)
        }
        fun read(j: JSONObject) = CompanionGoal(
            j.getString("id"), j.getString("title"), j.getString("instruction"),
            GoalMode.valueOf(j.getString("mode")), j.getString("project"), j.getString("chat"),
            j.getString("grant"), j.getLong("due"), j.getLong("interval"), j.getInt("max"),
            j.getInt("runs"), GoalPhase.valueOf(j.getString("phase")), j.getInt("occurrence"),
            j.getString("queue"), j.getString("detail"), j.optInt("notified", -1)
        )
    }
}

/** No catch-up bursts. Unknown effects stop for review, never replay. Each new
 * occurrence has a distinct deterministic operation ID and is explicitly bounded. */
internal object CompanionGoalPolicy {
    fun claim(goal: CompanionGoal, now: Long, queueId: String): CompanionGoal? =
        if (goal.mode == GoalMode.PROJECT_WORK && goal.due(now) && queueId.isNotBlank())
            goal.copy(phase = GoalPhase.CLAIMING, queueId = queueId, detail = "") else null

    fun receipt(goal: CompanionGoal, receipt: GoalReceipt?, now: Long): CompanionGoal {
        if (goal.phase !in setOf(GoalPhase.CLAIMING, GoalPhase.QUEUED, GoalPhase.RUNNING)) return goal
        return when (receipt) {
            GoalReceipt.QUEUED -> goal.copy(phase = GoalPhase.QUEUED, detail = "")
            GoalReceipt.RUNNING -> goal.copy(phase = GoalPhase.RUNNING, detail = "")
            GoalReceipt.ENDED -> next(goal, now, "project_ended_unverified")
            GoalReceipt.FAILED -> goal.copy(phase = GoalPhase.REVIEW, detail = "project_failed")
            GoalReceipt.REVIEW -> goal.copy(phase = GoalPhase.REVIEW, detail = "queue_review")
            GoalReceipt.CANCELLED -> goal.copy(phase = GoalPhase.CANCELLED, detail = "queue_cancelled")
            null -> goal.copy(phase = GoalPhase.REVIEW, detail = "receipt_missing")
        }
    }

    fun remind(goal: CompanionGoal, now: Long): CompanionGoal? =
        if (goal.mode == GoalMode.REMINDER && goal.due(now)) next(goal, now, "reminder_delivered") else null

    /** A local registry observation, not model inference or a build verifier. */
    fun monitor(goal: CompanionGoal, state: String?, now: Long): CompanionGoal? {
        if (goal.mode != GoalMode.PROJECT_MONITOR || !goal.due(now)) return null
        if (state !in setOf("running", "building", "waiting_for_approval", "failed", "finished",
                "finished_unverified", "blocked", "interrupted", "no_current_run"))
            return goal.copy(phase = GoalPhase.REVIEW, detail = "monitor:unavailable")
        return next(goal, now, "monitor:$state")
    }

    private fun next(goal: CompanionGoal, now: Long, detail: String): CompanionGoal {
        val runs = goal.runs + 1
        return if (goal.intervalMillis > 0 && runs < goal.maxRuns && now <= Long.MAX_VALUE - goal.intervalMillis) {
            goal.copy(runs = runs, occurrence = goal.occurrence + 1, phase = GoalPhase.WAITING,
                queueId = "", dueAt = now + goal.intervalMillis, detail = detail)
        } else goal.copy(runs = runs, phase = GoalPhase.FINISHED_UNVERIFIED, detail = detail)
    }
}
