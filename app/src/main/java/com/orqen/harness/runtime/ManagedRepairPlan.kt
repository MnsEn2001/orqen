package com.orqen.harness.runtime

import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** A bounded subplan for an observed workspace failure. It never settles the primary work journal. */
internal class ManagedRepairPlan(
    private val enabled: Boolean,
    restored: String? = null,
    private val persist: (String) -> Boolean = { true },
) {
    private data class Incident(
        val id: String,
        val tool: String,
        val target: String,
        val issue: String,
        val status: String,
        val titles: List<String> = emptyList(),
        val detail: String = "",
        val reopenedLegacySql: Boolean = false,
    )
    private var incident = if (enabled) restored?.let(::read) else null
    private var publishedPlans = 0
    val unresolved get() = incident?.status?.let { it != "resolved" } == true
    val needsPlan get() = incident?.status in setOf("waiting", "blocked")
    fun preferredGroup(): String? = incident?.takeIf { unresolved }?.let {
        when (it.status) {
            "fixing" -> "edit"
            "verifying" -> if (it.tool in CHECKS) "verify" else "edit"
            else -> null
        }
    }

    fun snapshot(): String? = incident?.wire()?.toString()

    /** Old app versions could not copy ordinary SQL. Allow one real recheck, not presumed success. */
    fun reopenLegacySqlRecovery(): Boolean {
        val prior = incident?.takeIf {
            needsPlan && it.tool in setOf("edit_file", "write_file") &&
                it.target.endsWith(".sql", ignoreCase = true) && ManagedEditRisk.canUseWorkspaceRecovery(it.target) &&
                it.issue.endsWith("No verified recovery copy for this workspace file. The original is unchanged.") &&
                !it.reopenedLegacySql
        } ?: return false
        return replace(prior.copy(status = "verifying", titles = listOf(
            "Identify the original SQL recovery restriction",
            "Use the current workspace copy policy for SQL",
            "Retry the original operation with verified bytes",
        ), detail = "Orqen enabled a verified retry. The SQL change is still unverified.", reopenedLegacySql = true))
    }

    /** Ignore unrelated diagnostic errors while resolving the original failure. */
    fun failed(tool: String, target: String, summary: String): Boolean {
        if (!enabled || tool !in ACTIONS || target.isBlank() || target.length > 400) return false
        val prior = incident
        val message = listOf(clean(tool, 40), clean(target, 150), clean(summary, 220)).joinToString(" · ").take(380)
        if (prior != null && unresolved) {
            if (needsPlan) return false
            val same = tool == prior.tool && canonicalTarget(target) == prior.target
            if (!same && tool !in MUTATIONS) return false
            return replace(prior.copy(status = "waiting", titles = emptyList(), detail = message))
        }
        val recorded = replace(Incident(
            id = UUID.randomUUID().toString(), tool = tool, target = canonicalTarget(target),
            issue = message, status = "waiting",
        ))
        if (recorded) publishedPlans = 0
        return recorded
    }

    fun beforeTool(tool: String, target: String = ""): String? {
        val state = incident ?: return null
        if (!unresolved || !needsPlan) return null
        val originalCheck = tool in CHECKS && tool == state.tool && canonicalTarget(target) == state.target
        return if (tool in MUTATIONS || originalCheck) guidance() else null
    }

    fun guidance(): String {
        val state = incident ?: return ""
        return if (needsPlan) "An actual workspace operation failed. Before another edit or retry of the same check, call repair_plan " +
            "with three concrete steps (diagnose, fix, verify). Reuse the saved main plan, allowed tools and approvals. " +
            "The operation to verify again is ${state.tool} on ${clean(state.target, 160)}. Diagnostic: ${state.detail.ifBlank { state.issue }}"
        else "The recovery plan is still open. Perform the planned repair if needed and obtain actual success from " +
            "${state.tool} on ${clean(state.target, 160)}. An unrelated check or written claim is not evidence."
    }

    fun propose(raw: String): String? {
        val prior = incident ?: return "No observed project failure needs a separate repair plan."
        if (!needsPlan) return "A recovery plan is already shown. Carry it out and recheck the actual failed operation."
        if (publishedPlans >= 3) return "Recovery attempts for this run are exhausted. Do not claim success; report the remaining problem."
        val obj = raw.takeIf { it.length in 1..900 }?.let { runCatching { JSONObject(it) }.getOrNull() }
        val keys = listOf("diagnose", "fix", "verify")
        if (obj == null || obj.keys().asSequence().toSet() != keys.toSet())
            return "Supply exactly three concrete strings: diagnose, fix and verify."
        val titles = keys.map { key ->
            val line = (obj.opt(key) as? String)?.trim()
            if (line == null || line.length !in 8..160 || line.any(Char::isISOControl) || '`' in line)
                return "Describe each recovery step in 8 to 160 plain-text characters, naming the affected component or check."
            clean(line, 160)
        }
        if (titles.distinct().size != 3) return "Use a distinct diagnosis, targeted fix and verification step."
        if (!replace(prior.copy(status = "fixing", titles = titles)))
            return "Could not save the recovery plan. No repair was started."
        publishedPlans++
        return null
    }

    /** Only matching trusted tool success resolves an incident; unrelated successes don't. */
    fun success(tool: String, target: String, changed: Boolean): Boolean {
        val state = incident?.takeIf { unresolved && !needsPlan } ?: return false
        if (state.tool == tool && state.target == canonicalTarget(target)) {
            return replace(state.copy(status = "resolved", detail =
                if (tool in CHECKS) "The same check passed on the current workspace."
                else "The original local operation succeeded on retry. This is not a build or runtime test."))
        }
        if (changed && state.status == "fixing") return replace(state.copy(status = "verifying"))
        return false
    }

    fun block(): Boolean {
        val state = incident?.takeIf { unresolved && it.status != "blocked" } ?: return false
        val note = listOf(state.detail, "The run stopped before the original problem could be verified as fixed.")
            .filter(String::isNotBlank).joinToString(" · ").take(380)
        return replace(state.copy(status = "blocked", detail = note))
    }

    private fun replace(next: Incident): Boolean {
        if (incident == next) return false
        val encoded = next.wire().put("tool", next.tool).put("target", next.target).toString()
        // Even a full disk must not let a detected failure silently bypass the gate.
        // A plan needs a successful save before edits are unlocked.
        if (!persist(encoded) && next.status != "waiting" && next.status != "blocked") return false
        incident = next
        return true
    }

    private fun Incident.wire(): JSONObject {
        val states = when (status) {
            "fixing" -> listOf("done", "working", "pending")
            "verifying" -> listOf("done", "done", "working")
            "resolved" -> listOf("done", "done", "done")
            "blocked" -> listOf("done", "blocked", "pending")
            else -> listOf("pending", "pending", "pending")
        }
        return JSONObject().put("id", id).put("issue", issue).put("status", status).put("detail", detail).put("reopenedLegacySql", reopenedLegacySql)
            .put("steps", JSONArray(titles.mapIndexed { i, title -> JSONObject().put("title", title).put("state", states[i]) }))
    }

    private fun read(raw: String): Incident? = runCatching {
        require(raw.length in 1..2800)
        val obj = JSONObject(raw)
        val id = UUID.fromString(obj.getString("id")).toString()
        val tool = obj.getString("tool").also { require(it in ACTIONS) }
        val target = obj.getString("target").also { require(it.length in 1..400) }
        val status = obj.getString("status").also { require(it in STATUSES) }
        val steps = obj.getJSONArray("steps")
        require(steps.length() in setOf(0, 3) && (status in setOf("waiting", "blocked") || steps.length() == 3))
        val titles = (0 until steps.length()).map { clean(steps.getJSONObject(it).getString("title"), 160) }
        Incident(id, tool, canonicalTarget(target), clean(obj.getString("issue"), 380),
            status, titles, clean(obj.optString("detail"), 380), obj.optBoolean("reopenedLegacySql"))
    }.getOrNull()

    private fun canonicalTarget(value: String) = value.trim().replace('\\', '/').removePrefix("./").trimEnd('/')
    private fun clean(value: String, max: Int) = redactSecrets(value.filterNot(Char::isISOControl).trim()).take(max)

    companion object {
        const val EVENT_TITLE = "Orqen recovery plan"
        const val TOOL = "repair_plan"
        val MUTATIONS = MANAGED_LAYOUT_TOOLS + setOf("write_file", "edit_file", "copy_file", "delete_file", "extract_zip")
        private val CHECKS = setOf("check_syntax", "verify_godot")
        private val ACTIONS = MUTATIONS + CHECKS
        private val STATUSES = setOf("waiting", "fixing", "verifying", "resolved", "blocked")

        fun definition(): JSONObject =
            JSONObject().put("type", "function").put("function", JSONObject()
                .put("name", TOOL)
                .put("description", "After an observed workspace failure, show a separate concrete diagnosis, fix and recheck before editing. This never replaces the original work plan.")
                .put("parameters", JSONObject().put("type", "object")
                    .put("properties", JSONObject().apply {
                        listOf("diagnose", "fix", "verify").forEach { put(it, JSONObject().put("type", "string")) }
                    }).put("required", JSONArray(listOf("diagnose", "fix", "verify")))))
    }
}
