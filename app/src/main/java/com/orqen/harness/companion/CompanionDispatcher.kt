package com.orqen.harness.companion

import com.orqen.harness.voice.voiceQueueDigest

internal data class CompanionTarget(val projectId: String, val chatId: String, val label: String, val grant: String)

internal interface CompanionLedger {
    val readable: Boolean
    val goals: kotlinx.coroutines.flow.StateFlow<List<CompanionGoal>>
    fun replace(expected: CompanionGoal, next: CompanionGoal): Boolean
}

internal interface CompanionGoalHost {
    fun companionTarget(projectId: String, chatId: String): CompanionTarget? = null
    fun companionEnqueue(goal: CompanionGoal): Boolean = false
    fun companionReceipt(goal: CompanionGoal): GoalReceipt? = null
    fun companionCancel(goal: CompanionGoal): Boolean = false
    fun projectStatus(projectId: String): org.json.JSONObject? = null
}

/** One bridge into the existing scoped Managed queue; no independent model/tool runner. */
internal class CompanionDispatcher(private val store: CompanionLedger, private val host: CompanionGoalHost,
                                   private val outcome: (CompanionGoal) -> Unit = {}) {
    fun tick(now: Long = System.currentTimeMillis()) {
        if (!store.readable) return
        for (goal in store.goals.value) {
            if (goal.phase in setOf(GoalPhase.CLAIMING, GoalPhase.QUEUED, GoalPhase.RUNNING)) {
                val next = CompanionGoalPolicy.receipt(goal, host.companionReceipt(goal), now)
                if (next != goal && store.replace(goal, next) &&
                    (next.phase == GoalPhase.REVIEW || next.phase == GoalPhase.FINISHED_UNVERIFIED ||
                        next.detail == "project_ended_unverified" && next.runs > goal.runs)) outcome(next)
            }
        }
        val monitor = store.goals.value.firstOrNull { it.mode == GoalMode.PROJECT_MONITOR && it.due(now) }
        if (monitor != null) {
            val state = host.projectStatus(monitor.projectId)?.optString("state")
            val next = CompanionGoalPolicy.monitor(monitor, state, now)
            if (next != null && store.replace(monitor, next) &&
                (next.phase == GoalPhase.REVIEW || next.detail != monitor.detail &&
                    next.detail in setOf("monitor:failed", "monitor:interrupted", "monitor:waiting_for_approval"))) outcome(next)
        }
        // One durable new claim per tick; existing queue owns capacity and execution.
        val goal = store.goals.value.firstOrNull { it.mode == GoalMode.PROJECT_WORK && it.due(now) } ?: return
        if (host.companionTarget(goal.projectId, goal.chatId)?.grant != goal.routeGrant) {
            val blocked = goal.copy(phase = GoalPhase.REVIEW, detail = "route_changed")
            if (store.replace(goal, blocked)) outcome(blocked)
            return
        }
        val queueId = voiceQueueDigest(goal.operationId + "\u0000" + goal.projectId + "\u0000" + goal.chatId)
        val claimed = CompanionGoalPolicy.claim(goal, now, queueId) ?: return
        if (!store.replace(goal, claimed)) return
        // If interrupted in this window, the next tick reconciles the exact queue receipt.
        val accepted = runCatching { host.companionEnqueue(claimed) }.getOrDefault(false)
        val next = if (accepted) CompanionGoalPolicy.receipt(claimed, GoalReceipt.QUEUED, now)
            else CompanionGoalPolicy.receipt(claimed, host.companionReceipt(claimed), now)
        if (store.replace(claimed, next) && next.phase == GoalPhase.REVIEW) outcome(next)
    }
}
