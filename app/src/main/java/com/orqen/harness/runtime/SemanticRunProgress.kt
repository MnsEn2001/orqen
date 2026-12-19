package com.orqen.harness.runtime

import com.orqen.harness.model.RuntimeEvent
import java.security.MessageDigest
import java.util.Locale

/** Run-local monotonic evidence; the UI transcript is presentation, not a retry counter. */
internal class SemanticRunProgress {
    enum class Kind { TOOL_COMPLETED, FILE_CONTENT_CHANGED, GIT_DIFF_CHANGED, TEST_RESULT_CHANGED, STEP_COMPLETED, BUILD_ERROR_RESOLVED }

    private var revision = 0L
    private val seen = HashSet<String>()
    private val activeTools = mutableMapOf<String, Pair<String, String>>()
    private var requiresReview = false

    @Synchronized fun mark(): Long = revision
    @Synchronized fun hasAdvanced(mark: Long): Boolean = revision > mark

    @Synchronized fun reset() {
        revision = 0
        seen.clear()
        activeTools.clear()
        requiresReview = false
    }

    @Synchronized fun observe(kind: Kind, identity: String) {
        // Never evict entries during a run: eviction would let a repeated loop restore its budget.
        if (identity.isBlank() || seen.size >= MAX_EVIDENCE) return
        if (seen.add("${kind.name}:${digest(identity)}")) revision++
    }

    @Synchronized fun observe(event: RuntimeEvent) {
        when (event) {
            is RuntimeEvent.ToolStarted -> {
                val name = event.toolName.lowercase(Locale.ROOT)
                activeTools[event.sessionId] = name to digest(event.detail.trim())
                // A continuation from the original prompt is not a verified native resume.
                // Even a completed mutation must not be replayed from that prompt.
                if (name !in NON_MUTATING_TOOLS) requiresReview = true
            }
            is RuntimeEvent.ToolCompleted -> {
                val name = event.toolName.lowercase(Locale.ROOT)
                val target = activeTools.remove(event.sessionId)?.takeIf { it.first == name }?.second
                val summary = event.summary.trim()
                if (name !in NON_MUTATING_TOOLS) requiresReview = true
                if (summary.isBlank() || FAILURE.containsMatchIn(summary)) return
                if (name == "check_syntax" && summary.startsWith("Syntax check passed.", ignoreCase = true) && target != null) {
                    observe(Kind.TEST_RESULT_CHANGED, "$target:$summary")
                } else if (target != null && name !in OBSERVATION_TOOLS &&
                    CONFIRMED_TOOL_RESULT.containsMatchIn(summary)) {
                    observe(Kind.TOOL_COMPLETED, "$name:$target:$summary")
                }
            }
            is RuntimeEvent.FilesChanged -> if (event.changes.isNotEmpty()) {
                requiresReview = true
                val identity = event.changes.sortedBy { it.path }.joinToString("\n") { change ->
                    // Diff lines carry actual content; display-only path/counters are not sufficient.
                    takeIf { change.diffLines.isNotEmpty() || change.binary }?.let {
                        "${change.path}:${change.status}:${digest(change.diffLines.toString())}:${change.additions}:${change.deletions}"
                    }.orEmpty()
                }
                observe(Kind.FILE_CONTENT_CHANGED, identity.trim())
            }
            is RuntimeEvent.RuntimeLog -> if (event.title == ManagedWorkPlan.EVENT_TITLE) {
                event.detail.lineSequence().filter { it.startsWith("✓ ") }.forEach { row ->
                    observe(Kind.STEP_COMPLETED, row.trim())
                }
            }
            else -> Unit
        }
    }

    @Synchronized fun needsSideEffectReview(): Boolean = requiresReview

    /** Valid provider streaming is liveness only, never evidence of finished work. */
    fun provesLiveness(event: RuntimeEvent): Boolean = when (event) {
        is RuntimeEvent.AssistantDelta -> event.text.isNotBlank()
        is RuntimeEvent.ReasoningSummary -> event.summary.isNotBlank()
        is RuntimeEvent.ReasoningProgress -> event.estimatedTokens > 0
        is RuntimeEvent.RunStatus, is RuntimeEvent.RuntimeLog -> false
        else -> true
    }

    private fun digest(text: String): String = MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val MAX_EVIDENCE = 2_048
        val OBSERVATION_TOOLS = setOf("read", "glob", "grep", "read_file", "list_files", "inspect_project")
        val NON_MUTATING_TOOLS = OBSERVATION_TOOLS + setOf("check_syntax")
        val FAILURE = Regex("""\b(failed|failure|error|denied|cancelled|no changes?|not applied)\b""", RegexOption.IGNORE_CASE)
        val CONFIRMED_TOOL_RESULT = Regex("^(completed successfully|edited|wrote|saved|updated|applied)\\b", RegexOption.IGNORE_CASE)
    }
}
