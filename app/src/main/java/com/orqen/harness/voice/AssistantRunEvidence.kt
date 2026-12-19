package com.orqen.harness.voice

import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.ChatMessage
import org.json.JSONArray
import org.json.JSONObject

/** Reads existing exact-chat receipts; never converts provider prose into an action. */
internal object AssistantRunEvidence {
    private val toolName = Regex("^[A-Za-z][A-Za-z0-9_.:-]{0,80}")
    private val sessionName = Regex("[A-Za-z0-9_.-]{1,120}")
    private val persistedWork = Regex("^work:([A-Za-z0-9_.-]{1,120}):[0-9]{1,20}:[0-9]{1,9}$")
    private val urls = Regex("""(?i)https?://[^\s<>"']+""")
    private val detectedCodes = Regex("""\bORQEN_[A-Z0-9_]{4,64}\b""")
    private val toolExit = Regex("""(?i)\bexit(?:ed)?\s+(?:with\s+)?(?:code\s+)?(-?\d{1,6})\b""")
    private val httpError = Regex("""(?i)\bHTTP(?:/\d(?:\.\d)?)?\s+([45]\d{2})\b""")
    private val categories = listOf(
        "permission_denied" to Regex("permission denied|eacces|eperm|ไม่อนุญาต", RegexOption.IGNORE_CASE),
        "timeout" to Regex("timed out|timeout|หมดเวลา", RegexOption.IGNORE_CASE),
        "missing_dependency" to Regex("dependency (?:not found|missing)|module not found|unresolved dependency|command not found", RegexOption.IGNORE_CASE),
        "context_limit" to Regex("context length|context window|context.limit|prompt too long", RegexOption.IGNORE_CASE),
        "task_budget" to Regex("ORQEN_MANAGED_BUDGET", RegexOption.IGNORE_CASE),
        "network" to Regex("network unreachable|connection reset|disconnected|could not resolve host", RegexOption.IGNORE_CASE),
        "test" to Regex("test (?:failed|failure)|assertionerror", RegexOption.IGNORE_CASE),
        "build" to Regex("build failed|build error|compilation failed", RegexOption.IGNORE_CASE),
        "git" to Regex("git error|fatal: not a git repository", RegexOption.IGNORE_CASE),
        "mcp" to Regex("\\bmcp\\b.*(?:failed|error)", RegexOption.IGNORE_CASE),
    )
    private const val MAX_MESSAGES_SCANNED = 450
    private const val MAX_RECEIPTS_SCANNED = 1_500

    data class Filter(
        val offset: Int = 0,
        val tool: String? = null,
        val outcome: String? = null,
        val category: String? = null,
        val fromMillis: Long? = null,
        val toMillis: Long? = null,
        val runId: String? = null,
        val allSaved: Boolean = false,
        val filePath: String? = null,
    ) {
        fun valid(): Boolean = offset in 0..1000 && tool?.matches(toolName) != false &&
            outcome in setOf(null, "succeeded", "failed", "running", "unconfirmed") &&
            (category == null || category == "http" || category == "other" || categories.any { it.first == category }) &&
            (fromMillis == null || fromMillis >= 0) && (toMillis == null || toMillis >= (fromMillis ?: 0)) &&
            runId?.matches(sessionName) != false &&
            (filePath == null || filePath.length in 1..240 && filePath.none { it.isISOControl() } && !assistantHasSecretText(filePath))
    }
    private data class Receipt(val item: ActivityItem, val isLive: Boolean, val session: String?) {
        val name get() = toolName.find(item.title)?.value ?: "tool"
        val timestamp get() = item.toolStartedAtMillis ?: item.toolFinishedAtMillis
        val outcome get() = when (item.executionSucceeded) {
            true -> "succeeded"
            false -> "failed"
            null -> if (isLive && !item.isComplete && item.toolFinishedAtMillis == null) "running" else "unconfirmed"
        }
        val safeDetail get() = safe(item.detail)
        val category get() = if (outcome == "failed") {
            if (httpError.containsMatchIn(safeDetail)) "http"
            else categories.firstOrNull { it.second.containsMatchIn(safeDetail) }?.first ?: "other"
        } else null
    }

    fun latestAskAt(messages: List<ChatMessage>): Long = messages.lastOrNull { it.fromUser && !it.superseded }
        ?.createdAt?.toEpochMilli() ?: 0L

    fun snapshot(messages: List<ChatMessage>, live: List<ActivityItem>, limit: Int,
                 phase: String?, terminalFailure: String?, filter: Filter = Filter()): JSONObject {
        if (!filter.valid()) return JSONObject().put("error", "invalid_receipt_filter")
        val recentOnly = !filter.allSaved && filter.runId == null && filter.fromMillis == null && filter.toMillis == null
        val first = if (recentOnly) messages.indexOfLast { it.fromUser && !it.superseded } + 1 else 0
        val saved = messages.asReversed().asSequence().take((messages.size - first).coerceAtMost(MAX_MESSAGES_SCANNED))
            .filterNot { it.superseded || it.fromUser }
            .flatMap { msg ->
                val session = persistedWork.matchEntire(msg.id)?.groupValues?.get(1)
                msg.workItems.asReversed().asSequence()
                    .map { Receipt(it, false, it.toolSessionId?.takeIf(sessionName::matches) ?: session) }
            }
        val rows = (live.asReversed().asSequence().map { Receipt(it, true, it.toolSessionId?.takeIf(sessionName::matches)) } + saved)
            .filter { it.item.let { row -> !row.isWorkPlan && (row.toolStartedAtMillis != null ||
                row.toolFinishedAtMillis != null || row.executionSucceeded != null) } }
            .take(MAX_RECEIPTS_SCANNED + 1).toList()
        val distinct = rows.take(MAX_RECEIPTS_SCANNED).distinctBy { receipt ->
            receipt.item.let { listOf(receipt.session, it.title, it.toolStartedAtMillis, it.toolFinishedAtMillis, it.executionSucceeded) }
        }.filter {
            (filter.tool == null || it.name.equals(filter.tool, ignoreCase = true)) &&
                (filter.outcome == null || it.outcome == filter.outcome) &&
                (filter.category == null || it.category == filter.category) &&
                (filter.runId == null || it.session == filter.runId) &&
                (filter.fromMillis == null || (it.timestamp ?: -1L) >= filter.fromMillis) &&
                (filter.toMillis == null || (it.timestamp ?: Long.MAX_VALUE) <= filter.toMillis) &&
                (filter.filePath == null || it.safeDetail.contains(filter.filePath))
        }
        val pageSize = limit.coerceIn(1, 18)
        return JSONObject().put("phase", phase ?: "not_reported").put("offset", filter.offset)
            .put("partial_scan", rows.size > MAX_RECEIPTS_SCANNED || messages.size - first > MAX_MESSAGES_SCANNED)
            .apply {
                // Terminal outcome belongs to the current run, not a filtered historical run.
                if (filter.runId == null) terminalFailure?.takeIf { it.isNotBlank() }?.let { put("untrusted_terminal_failure", safe(it)) }
                val end = filter.offset + pageSize
                if (end < distinct.size && end <= 1000) put("next_offset", end)
            }
            .put("receipt_count", distinct.size).put("failed_receipts", distinct.count { it.item.executionSucceeded == false })
            .put("untrusted_latest_tool_receipts", JSONArray(distinct.drop(filter.offset).take(pageSize).asReversed().map { receipt ->
                JSONObject().put("tool", receipt.name).put("outcome", receipt.outcome).apply {
                    receipt.session?.let { put("session_id", it) }
                    receipt.item.toolStartedAtMillis?.let { put("started_at_ms", it) }
                    receipt.item.toolFinishedAtMillis?.let { put("finished_at_ms", it) }
                    receipt.item.toolDurationMillis?.let { put("duration_ms", it) }
                    if (receipt.outcome == "failed") {
                        val detail = receipt.safeDetail
                        put("untrusted_detail", detail).put("error_category_hint", receipt.category)
                        toolExit.find(detail)?.groupValues?.get(1)?.toIntOrNull()?.let { put("exit_code_in_receipt_text", it) }
                        httpError.find(detail)?.groupValues?.get(1)?.toIntOrNull()?.let { put("http_code_in_receipt_text", it) }
                    }
                }
            }))
            .put("note", "Exact-chat retained receipts only. Pages start at newest; rows within a page are chronological. Older receipts or authentic IDs may be missing. Error categories are text-derived hints, not a verified cause.")
    }

    private fun safe(value: String): String {
        val text = assistantSafeText(value.take(1800)).replace(urls, "[URL]")
            .replace(Regex("""\b[A-Za-z0-9_-]{30,}\b""")) { token ->
                if (detectedCodes.matches(token.value)) token.value else "[REDACTED]"
            }
        return text.trim().take(380)
    }
}
