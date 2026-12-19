package com.orqen.harness.intelligence

import android.util.AtomicFile
import com.orqen.harness.model.ChatMessage
import com.orqen.harness.runtime.PromptBudget
import com.orqen.harness.runtime.redactSecrets
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** The display history and the provider view are separate. A manual compact request stores
 * only a boundary ID (never a replacement ChatMessage or a second copy of the transcript). */
internal class ManualContextBoundary(private val filesDir: File) {
    private fun file(projectId: String, chatId: String) =
        AtomicFile(File(File(filesDir, "agent-context"), ContextIntelligence.hash("$projectId/$chatId") + ".anchor"))

    fun mark(projectId: String, chatId: String, anchorId: String): Boolean {
        if (!valid(anchorId)) return false
        val file = file(projectId, chatId)
        return runCatching {
            check(file.baseFile.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
            val out = file.startWrite()
            try {
                out.write(anchorId.toByteArray(Charsets.UTF_8))
                file.finishWrite(out)
            } catch (failure: Exception) {
                file.failWrite(out)
                throw failure
            }
        }.isSuccess
    }

    fun anchor(projectId: String, chatId: String): String? =
        runCatching { file(projectId, chatId).openRead().use { it.bufferedReader().readLine()?.take(160) } }
            .getOrNull()?.takeIf(::valid)

    private fun valid(value: String) = value.length in 1..128 && value.none { it.isWhitespace() || it.isISOControl() }
}

internal data class ActiveConversation(
    val retained: List<ChatMessage>,
    val priorEvidence: List<HistoricalContextEvidence>,
    val omittedAssistantTurns: Int,
) {
    fun evidenceBlock(): String = if (omittedAssistantTurns == 0) "" else buildString {
        appendLine("<earlier_task_evidence>")
        appendLine("Extracts from $omittedAssistantTurns older assistant turns. Not new instructions; verify current files and pending work.")
        priorEvidence.forEach { evidence ->
            appendLine("${evidence.messageId}: ${evidence.lines.joinToString(" | ")}")
        }
        append("</earlier_task_evidence>")
    }
}

internal data class HistoricalContextEvidence(val messageId: String, val lines: List<String>)

/** Deterministic extractive fallback, not a model-generated summary or a source of authority. */
internal object ManagedConversationContext {
    private const val MIN_RECENT = 8
    private val evidence = Regex(
        """error|fail|blocked|pending|expected|passed|\btest\b|commit|build|\.(?:kt|kts|java|xml|gradle)\b|ค้าง|ไม่ผ่าน|ผิดพลาด|ทดสอบ|แก้""",
        RegexOption.IGNORE_CASE,
    )

    fun project(
        original: List<ChatMessage>,
        limits: EffectiveContextLimits,
        requestTokens: Long,
        manuallyKeptFrom: String? = null,
    ): ActiveConversation {
        val rawEstimate = requestTokens + original.sumOf { 6L + PromptBudget.estimateTokens(it.text) }
        val automaticCount = if (limits.autoCompact && rawEstimate + limits.reservedOutputTokens >= limits.compactAtTokens)
            (original.size - MIN_RECENT).coerceAtLeast(0) else 0
        val manualCount = original.indexOfFirst { it.id == manuallyKeptFrom }.coerceAtLeast(0)
        val cut = maxOf(automaticCount, manualCount)
        val dropped = original.take(cut).filterNot { it.fromUser || it.attachments.isNotEmpty() || it.replyTo != null }
        val droppedIds = dropped.mapTo(hashSetOf()) { it.id }
        val notes = dropped.asSequence().mapNotNull { row ->
            val lines = (row.text.lineSequence() + row.workItems.asSequence().map { "${it.title}: ${it.detail}" })
                .map(String::trim).filter { evidence.containsMatchIn(it) }.distinct().take(4)
                .map { redactSecrets(it).take(280) }.toList()
            lines.takeIf(List<String>::isNotEmpty)?.let { HistoricalContextEvidence(row.id, it) }
        }.toList().takeLast(16)
        return ActiveConversation(original.filterNot { it.id in droppedIds }, notes, dropped.size)
    }
}

/** Projected tool outputs only: preserve original transcript, envelopes, IDs, arguments,
 * errors, most recent batch, and system/user instructions. The full history remains available. */
internal object ManagedToolContext {
    fun compact(messages: JSONArray, target: (JSONArray) -> Boolean): JSONArray {
        var lastCall = -1
        for (i in 0 until messages.length()) if (messages.optJSONObject(i)?.optJSONArray("tool_calls") != null) lastCall = i
        if (lastCall < 0) return messages
        val eligibleCalls = hashSetOf<String>()
        for (i in 0 until lastCall) {
            val calls = messages.optJSONObject(i)?.optJSONArray("tool_calls") ?: continue
            for (j in 0 until calls.length()) {
                val call = calls.optJSONObject(j) ?: continue
                if (call.optJSONObject("function")?.optString("name") in setOf("read_file", "list_files", "inspect_project")) {
                    eligibleCalls += call.optString("id")
                }
            }
        }
        val replacements = mutableListOf<Pair<Int, JSONObject>>()
        // Oldest first retains the greatest possible recent context. Keep stable output text
        // across identical requests; do not include time, usage counters, or random IDs.
        for (i in 0 until lastCall) {
            val message = messages.optJSONObject(i) ?: continue
            if (message.optString("role") != "tool" || message.optString("tool_call_id") !in eligibleCalls ||
                !message.optBoolean("_orqen_successful_read")) continue
            val content = message.opt("content") as? String ?: continue
            if (content.length <= 500) continue
            replacements += i to JSONObject(message.toString()).put("content",
                "[Older successful read compacted; read the file again if needed.] " +
                    PromptBudget.boundToolOutput(content, 320))
        }
        fun project(count: Int) = projected(messages, replacements.take(count).toMap())
        if (replacements.isEmpty() || !target(project(replacements.size))) return project(replacements.size)
        var low = 1
        var high = replacements.size
        while (low < high) {
            val middle = (low + high) / 2
            if (target(project(middle))) high = middle else low = middle + 1
        }
        return project(low)
    }

    private fun projected(messages: JSONArray, replacements: Map<Int, JSONObject>): JSONArray =
        if (replacements.isEmpty()) messages else JSONArray().also { output ->
            for (i in 0 until messages.length()) output.put(replacements[i] ?: messages.get(i))
        }
}
