package com.orqen.harness.ui

import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.ChatMessage
import org.json.JSONArray
import org.json.JSONObject

internal enum class RecoveryStatus { WAITING, FIXING, VERIFYING, RESOLVED, BLOCKED }
internal enum class RecoveryStepState { PENDING, WORKING, DONE, BLOCKED }
internal data class RecoveryStep(val title: String, val state: RecoveryStepState)
internal data class RecoveryPlan(
    val key: String, val sessionId: String, val issue: String, val status: RecoveryStatus,
    val steps: List<RecoveryStep>, val detail: String,
)

internal object AiStatusRecovery {
    const val EVENT_TITLE = "Orqen recovery plan"
    private const val MAX_PLANS = 20
    private const val MAX_PAYLOAD = 16_384
    private val validId = Regex("[A-Za-z0-9_.:/-]{1,160}")

    private fun clean(value: Any?, limit: Int): String =
        ChatTranscriptExport.redact((value as? String).orEmpty().take(MAX_PAYLOAD))
            .replace(Regex("[\\p{Cc}\\p{Cf}]"), " ").trim().take(limit)

    private fun decode(sessionId: String, payload: String): RecoveryPlan? {
        if (payload.length > MAX_PAYLOAD || sessionId.isBlank() || sessionId.length > 200) return null
        return runCatching {
            val json = JSONObject(payload)
            val id = json.optString("id").takeIf(validId::matches) ?: return null
            val issue = clean(json.opt("issue"), 360).takeIf(String::isNotBlank) ?: return null
            val status = RecoveryStatus.entries.firstOrNull { it.name.equals(json.optString("status"), true) } ?: return null
            val list = json.optJSONArray("steps") ?: return null
            val steps = (0 until minOf(list.length(), 12)).mapNotNull { index ->
                val step = list.optJSONObject(index) ?: return@mapNotNull null
                val title = clean(step.opt("title"), 180).takeIf(String::isNotBlank) ?: return@mapNotNull null
                val state = RecoveryStepState.entries.firstOrNull { it.name.equals(step.optString("state"), true) }
                    ?: return@mapNotNull null
                RecoveryStep(title, state)
            }
            RecoveryPlan("${sessionId.length}:$sessionId:$id", sessionId, issue, status, steps, clean(json.opt("detail"), 500))
        }.getOrNull()
    }

    fun record(sessionId: String, payload: String): ActivityItem? {
        val plan = decode(sessionId, payload) ?: return null
        // Persist only validated/redacted content in dedicated fields, never in display prose.
        val cleanPayload = JSONObject().put("id", JSONObject(payload).getString("id"))
            .put("issue", plan.issue).put("status", plan.status.name)
            .put("steps", JSONArray().apply {
                plan.steps.forEach { put(JSONObject().put("title", it.title).put("state", it.state.name)) }
            }).put("detail", plan.detail).toString()
        return ActivityItem(EVENT_TITLE, "", recoveryPlanPayload = cleanPayload, recoveryPlanSessionId = sessionId)
    }

    private fun parse(item: ActivityItem): RecoveryPlan? {
        val sessionId = item.recoveryPlanSessionId ?: return null
        return decode(sessionId, item.recoveryPlanPayload ?: return null)
    }

    fun append(items: List<ActivityItem>, item: ActivityItem): List<ActivityItem> {
        val key = parse(item)?.key ?: return items
        return items.filterNot { it.recoveryPlanSessionId != null && parse(it)?.key == key } + item
    }

    fun merge(saved: List<RecoveryPlan>, live: List<ActivityItem>): List<RecoveryPlan> =
        (live.asReversed().mapNotNull(::parse) + saved).distinctBy { it.key }.take(MAX_PLANS)

    fun collect(messages: List<ChatMessage>, live: List<ActivityItem> = emptyList()): List<RecoveryPlan> {
        val newest = linkedMapOf<String, RecoveryPlan>()
        fun add(items: List<ActivityItem>) {
            for (item in items.asReversed()) {
                if (newest.size >= MAX_PLANS) return
                parse(item)?.let { newest.putIfAbsent(it.key, it) }
            }
        }
        add(live)
        for (message in messages.asReversed()) {
            if (newest.size >= MAX_PLANS) break
            if (!message.fromUser) add(message.workItems)
        }
        return newest.values.toList()
    }
}
