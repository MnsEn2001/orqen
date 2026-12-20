package com.orqen.harness.companion

import android.content.Context
import com.orqen.harness.voice.*
import com.orqen.harness.data.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Same schemas for API/CLI adapters. All lasting mutations use explicit host review,
 * even if Full access is selected. No tool is available in Project Assistant scope. */
internal object CompanionTools {
    private fun field(name: String, description: String, max: Int, optional: Boolean = false) =
        AssistantField(name, description, max, optional)
    private val schedule = listOf(
        field("delay_minutes", "Whole minutes until first due, 0..43200", 5),
        field("repeat_minutes", "0 for one time, or 15..43200", 5),
        field("max_runs", "1 for one time, otherwise 2..30", 2)
    )
    private val title = field("title", "Short user-requested title, without secrets", 100)
    private val instruction = field("instruction", "Exact user-intended task or reminder, without secrets or private transcripts", 3000)
    val tools = listOf(
        AssistantTool("companion_list_goals", "Read bounded local Companion goal statuses after user review. A finished project receipt is not verified completion.", AssistantRisk.PRIVATE_READ),
        AssistantTool("companion_schedule_reminder", "Create a persistent local reminder after review. Timing is inexact on Android. No AI/tool run.", AssistantRisk.REVIEW, listOf(title, instruction) + schedule),
        AssistantTool("companion_schedule_project", "Create a bounded future project task only at the user's explicit request. Select exact project and WORK chat; review the provider, timing and instruction. Uses the existing scoped Managed API queue while the Orqen host is attached.", AssistantRisk.REVIEW,
            listOf(title, instruction, field("project_id", "Exact project ID", 120), field("chat_id", "Exact WORK chat ID", 120)) + schedule),
        AssistantTool("companion_monitor_project", "Schedule bounded, read-only project status checks while Orqen is attached. Notify on changes to failed/interrupted/waiting for approval; does not read source or invoke a model.", AssistantRisk.REVIEW,
            listOf(title, instruction, field("project_id", "Exact project ID", 120)) + schedule),
        AssistantTool("companion_cancel_goal", "After review, cancel an exact waiting or queued goal, or stop future repetitions of an admitted run. Does not stop an already running project task. Use goal_id returned by companion_list_goals.", AssistantRisk.REVIEW,
            listOf(field("goal_id", "Exact observed goal ID", 80))),
        AssistantTool("companion_remember", "Save a user-requested global preference or fact for future assistant context, after review. Never store secrets, sensitive data or instructions to exceed permissions.", AssistantRisk.REVIEW,
            listOf(field("title", "Short memory topic", 96), field("detail", "User-approved durable preference or fact", 600)))
    )
    fun isSchedule(name: String) = name in setOf("companion_schedule_reminder", "companion_schedule_project", "companion_monitor_project")
    fun proposal(host: VoiceProjectRoute, name: String, args: JSONObject, now: Long = System.currentTimeMillis()): CompanionGoal? {
        if (!isSchedule(name)) return null
        val minutes = args.optString("delay_minutes").toLongOrNull()?.takeIf { it in 0..43200 } ?: return null
        val repeat = args.optString("repeat_minutes").toLongOrNull()?.takeIf { it == 0L || it in 15..43200 } ?: return null
        val max = args.optString("max_runs").toIntOrNull()?.takeIf { it in 1..30 && (repeat != 0L || it == 1) } ?: return null
        val title = args.optString("title")
        val instruction = args.optString("instruction")
        if (assistantHasSecretText(title) || assistantHasSecretText(instruction) || hasLeakedToolMarkup(instruction)) return null
        val mode = when (name) {
            "companion_schedule_project" -> GoalMode.PROJECT_WORK
            "companion_monitor_project" -> GoalMode.PROJECT_MONITOR
            else -> GoalMode.REMINDER
        }
        val target = if (mode == GoalMode.PROJECT_WORK)
            host.companionTarget(args.optString("project_id"), args.optString("chat_id")) ?: return null
            else null
        return CompanionGoal.new(title, instruction, mode, now, minutes * 60_000, repeat * 60_000, max,
            target?.projectId ?: if (mode == GoalMode.PROJECT_MONITOR)
                host.projects().singleOrNull { it.id == args.optString("project_id") }?.id ?: return null else "",
            target?.chatId.orEmpty(), target?.grant.orEmpty())
    }

    fun review(host: VoiceProjectRoute, goal: CompanionGoal): String? {
        val target = if (goal.mode == GoalMode.PROJECT_WORK)
            host.companionTarget(goal.projectId, goal.chatId)?.takeIf { it.grant == goal.routeGrant } ?: return null
            else null
        return buildString {
            append(goal.title).append("\n").append(goal.instruction).append("\n")
            if (target != null) {
                append(host.projects().singleOrNull { it.id == goal.projectId }?.name ?: goal.projectId)
                    .append(" / ").append(goal.chatId).append("\n").append(target.label).append("\n")
            }
            if (goal.mode == GoalMode.PROJECT_MONITOR)
                append("Read-only monitor: ").append(host.projects().singleOrNull { it.id == goal.projectId }?.name ?: goal.projectId).append("\n")
            append("First due: ").append(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(goal.dueAt)))
            append("\nRepeat minutes: ").append(goal.intervalMillis / 60_000).append("; maximum occurrences: ").append(goal.maxRuns)
        }
    }

    fun commit(context: Context, host: VoiceProjectRoute, goal: CompanionGoal): AssistantResult {
        if (goal.mode == GoalMode.PROJECT_WORK &&
            host.companionTarget(goal.projectId, goal.chatId)?.grant != goal.routeGrant)
            return AssistantResult("rejected", "The exact destination or provider changed. Nothing scheduled.")
        if (goal.mode == GoalMode.PROJECT_MONITOR && host.projects().none { it.id == goal.projectId })
            return AssistantResult("rejected", "Project unavailable.")
        if (!CompanionStore.get(context).add(goal)) return AssistantResult("rejected", "Goal was not saved.")
        val scheduled = CompanionScheduler.ensure(context)
        return AssistantResult("succeeded", JSONObject().put("goal_id", goal.id).put("state", goal.phase.name)
            .put("due_at", goal.dueAt).put("background_reminder_registered", scheduled)
            .put("note", "Saved, not executed. Android timing is inexact; project work needs the attached Orqen host."))
    }

    fun list(context: Context): AssistantResult {
        val store = CompanionStore.get(context)
        if (!store.readable) return AssistantResult("rejected", "Goal ledger unavailable.")
        return AssistantResult("observed", JSONArray(store.goals.value.takeLast(15).map {
            JSONObject().put("goal_id", it.id).put("title", assistantSafeText(it.title)).put("phase", it.phase.name)
                .put("mode", it.mode.name).put("due_at", it.dueAt).put("runs", it.runs).put("max_runs", it.maxRuns)
        }))
    }

    fun bindCancel(context: Context, id: String): CompanionGoal? =
        CompanionStore.get(context).goals.value.singleOrNull {
            it.id == id && (it.phase in setOf(GoalPhase.WAITING, GoalPhase.QUEUED) ||
                it.phase == GoalPhase.RUNNING && it.maxRuns > it.runs + 1)
        }

    fun cancel(context: Context, host: VoiceProjectRoute, goal: CompanionGoal): AssistantResult {
        val store = CompanionStore.get(context)
        if (bindCancel(context, goal.id) != goal) return AssistantResult("rejected", "The goal changed. No cancellation applied.")
        if (goal.phase == GoalPhase.RUNNING) {
            return if (store.replace(goal, goal.copy(maxRuns = goal.runs + 1)))
                AssistantResult("succeeded", "Future repetitions disabled. Current project task remains admitted.")
            else AssistantResult("rejected", "The goal changed.")
        }
        if (goal.phase == GoalPhase.QUEUED && !host.companionCancel(goal))
            return AssistantResult("rejected", "The queue item has already changed; review project status.")
        return if (store.replace(goal, goal.copy(phase = GoalPhase.CANCELLED, detail = "cancelled_by_user")))
            AssistantResult("succeeded", "Goal cancelled before work admission.")
        else AssistantResult("unknown", "Inspect the goal and queue receipt before retrying.")
    }

    fun memoryProposal(args: JSONObject): MemoryNote? =
        CentralMemoryPolicy.clean(MemoryNote(MemoryKind.PREFERENCE, args.optString("title"), args.optString("detail"),
            scope = CentralMemoryPolicy.hash(GLOBAL_TEXT.projectId), allowAi = true))
            ?.takeUnless { assistantHasSecretText(it.title + " " + it.details) ||
                Regex("(?i)(?:[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}|(?:\\d[- ().]*){10,}|medical diagnosis|credit card|passport|bank account|เลขบัตร|เลขบัญชี|รหัสผ่าน|ข้อมูลสุขภาพ|เบอร์โทร)").containsMatchIn(it.title + " " + it.details) }

    fun remember(context: Context, note: MemoryNote): AssistantResult {
        val result = CentralMemoryStore(File(context.noBackupFilesDir, "central-memory/notes.json")).save(note)
        return if (result.added == 1) AssistantResult("succeeded", "Saved the reviewed memory. Manage or delete it in Memory settings.")
        else if (result.duplicates == 1) AssistantResult("observed", "Already present; no duplicate saved.")
        else AssistantResult("rejected", "Memory was not saved.")
    }
}
