package com.orqen.harness.runtime

import com.orqen.harness.model.RiskLevel
import com.orqen.harness.model.RunPhase
import com.orqen.harness.model.RuntimeEvent
import com.orqen.harness.model.ToolRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Process-local status for the foreground service. It never grants a permission itself. */
internal data class RuntimeNotice(
    val generation: Int,
    val projectId: String,
    val chatId: String?,
    val startedAtMillis: Long,
    val sessionId: String = "",
    val phase: RunPhase = RunPhase.PREPARING_RUNTIME,
    val toolName: String? = null,
    val approval: ToolRequest? = null,
    val reasoningVisible: Boolean = false,
    val lastAction: RuntimeNoticeAction? = null,
    val recentTools: List<RuntimeNoticeToolResult> = emptyList(),
    val hasPlan: Boolean = false,
)

internal data class RuntimeNoticeAction(val label: String, val fileName: String?)
internal data class RuntimeNoticeToolResult(val action: RuntimeNoticeAction, val succeeded: Boolean?)

internal class RuntimeNoticeTracker {
    private val current = MutableStateFlow<RuntimeNotice?>(null)
    val changes = current.asStateFlow()
    private val settledIds = mutableSetOf<String>()


    @Synchronized fun begin(generation: Int, projectId: String, chatId: String?, startedAtMillis: Long) {
        settledIds.clear()
        current.value = RuntimeNotice(generation, projectId, chatId, startedAtMillis)
    }

    @Synchronized fun observe(generation: Int, event: RuntimeEvent, phase: RunPhase, activeTool: String?) {
        val prior = current.value?.takeIf { it.generation == generation } ?: return
        if (event is RuntimeEvent.SessionStarted) {
            if (prior.sessionId == event.sessionId) return
            settledIds.clear()
            current.value = prior.copy(sessionId = event.sessionId, phase = phase, toolName = null, approval = null, reasoningVisible = false, lastAction = null, recentTools = emptyList(), hasPlan = false)
            return
        }
        if (prior.sessionId.isBlank() || event.sessionId != prior.sessionId) return
        val completed = (event as? RuntimeEvent.ToolCompleted)?.let {
            val label = RuntimeNotificationPrivacy.toolName(it.toolName) ?: return@let null
            val actual = prior.lastAction?.takeIf { action ->
                prior.toolName != null && RuntimeNotificationPrivacy.toolName(prior.toolName) == label && action.label == label
            } ?: RuntimeNoticeAction(label, null)
            RuntimeNoticeToolResult(actual, it.succeeded)
        }
        val recentTools = completed?.let { result ->
            (listOf(result) + prior.recentTools.filterNot { it.action == result.action }).take(4)
        } ?: prior.recentTools
        current.value = prior.copy(
            phase = phase,
            recentTools = recentTools,
            hasPlan = prior.hasPlan || (event is RuntimeEvent.RuntimeLog && event.title == ManagedWorkPlan.EVENT_TITLE),
            toolName = activeTool,
            lastAction = if (event is RuntimeEvent.ToolStarted)
                RuntimeNotificationPrivacy.action(event.toolName, event.detail) else prior.lastAction,
            reasoningVisible = if (phase != RunPhase.STREAMING) false else when (event) {
                is RuntimeEvent.ReasoningProgress, is RuntimeEvent.ReasoningSummary -> true
                is RuntimeEvent.AssistantDelta -> false
                else -> prior.reasoningVisible
            },
            approval = when (event) {
                is RuntimeEvent.ToolRequested -> event.request.takeIf {
                    it.sessionId == prior.sessionId && it.approvalId !in settledIds
                } ?: prior.approval
                is RuntimeEvent.ToolApproved -> prior.approval?.takeUnless { it.approvalId == event.approvalId }
                is RuntimeEvent.ToolRejected -> prior.approval?.takeUnless { it.approvalId == event.approvalId }
                is RuntimeEvent.SessionCompleted, is RuntimeEvent.SessionFailed -> null
                else -> prior.approval
            },
        )
    }

    @Synchronized fun claim(generation: Int, projectId: String, request: ToolRequest): Boolean {
        val notice = current.value ?: return false
        if (notice.generation != generation || notice.projectId != projectId ||
            notice.sessionId != request.sessionId || notice.approval != request || notice.phase.isTerminal
        ) return false
        settledIds += request.approvalId
        current.value = notice.copy(approval = null)
        return true
    }

    @Synchronized fun recovering(generation: Int, phase: RunPhase) {
        val notice = current.value?.takeIf { it.generation == generation } ?: return
        notice.approval?.approvalId?.let(settledIds::add)
        current.value = notice.copy(phase = phase, toolName = null, approval = null, reasoningVisible = false)
    }

    @Synchronized fun clear() {
        settledIds.clear()
        current.value = null
    }
}

/** Keep command text and untrusted labels out of notifications, even when unlocked. */
internal object RuntimeNotificationPrivacy {
    private val toolLabels = mapOf(
        "read" to "Read", "read_file" to "Read", "list_files" to "List files", "inspect_project" to "Find files", "ls" to "List files",
        "glob" to "Find files", "grep" to "Search files", "edit" to "Edit",
        "edit_file" to "Edit", "write" to "Write", "write_file" to "Write", "copy_file" to "Copy", "multiedit" to "Edit",
        "bash" to "Terminal", "shell" to "Terminal", "terminal" to "Terminal",
        "check_syntax" to "Check syntax", "delete_file" to "Delete", "install_runtime_tool" to "Install tool", ManagedNodeCheck.TOOL to "Run project check", "browser_click" to "Browser", "browser_get_dom" to "Browser",
        "browser_dom_inspect" to "Browser", "browser_snapshot" to "Browser",
        "browser_open" to "Browser", "browser_scroll" to "Browser", "browser_switch_tab" to "Browser",
        "browser_tabs" to "Browser", "browser_resize" to "Browser",
    )

    fun toolName(raw: String): String? =
        toolLabels[raw.removePrefix("mcp__orqen_browser__").lowercase()]

    /** Known tool identifiers only; never expose command arguments, URLs or arbitrary MCP labels. */
    fun safeToolIdentifier(raw: String): String? {
        val name = raw.removePrefix("mcp__orqen_browser__").lowercase(java.util.Locale.ROOT)
        return name.takeIf { it in toolLabels }
    }

    fun action(rawName: String, detail: String): RuntimeNoticeAction? {
        val label = toolName(rawName) ?: return null
        val file = if (label in setOf("Read", "Write", "Edit", "Copy", "Delete", "Check syntax")) safeFileName(detail) else null
        return RuntimeNoticeAction(label, file)
    }

    // Only a single short source basename. Do not use raw tool arguments, command previews,
    // full local paths, free-form descriptions, URLs, or credential-like file names.
    private fun safeFileName(path: String): String? {
        if (path.length !in 1..240 || !path.matches(Regex("[A-Za-z0-9_./ -]+"))) return null
        if (path.split('/').withIndex().any { (index, segment) ->
                val part = segment.lowercase().replace(Regex("[^a-z0-9]"), "")
                (segment.startsWith('.') && !(index == 0 && segment == ".ai")) || listOf(
                    "secret", "token", "credential", "password", "passwd", "keystore", "apikey", "private",
                ).any(part::contains)
            }) return null
        val name = path.substringAfterLast('/')
        return name.takeIf { it.length <= 64 && it.matches(
            Regex("[A-Za-z0-9][A-Za-z0-9_.-]*[.](css|scss|html|htm|js|ts|mjs|cjs|jsx|tsx|kt|java|py|dart|vue|svelte|md|gd|tscn|tres|godot|json|kts)", RegexOption.IGNORE_CASE)
        ) }
    }

    enum class FileDecision { READ, EDIT, DELETE }
    data class ApprovalDetails(val decision: FileDecision, val target: String, val reason: String?)

    fun expandedLine(phase: String, target: String?): String =
        listOfNotNull(phase.trim().trimEnd('…'), target?.trim()?.takeIf(String::isNotBlank)).joinToString(" | ")

    /** Header/status separator for the running card; approval formatting is unchanged. */
    fun cardLine(label: String, detail: String?): String =
        listOfNotNull(label.trim().trimEnd('…'), detail?.trim()?.takeIf(String::isNotBlank)).joinToString(" • ")

    /** Touch approval requires details that fit in the unlocked notification without hiding scope. */
    fun directApprovalDetails(request: ToolRequest): ApprovalDetails? {
        directReadTarget(request)?.let { target ->
            return ApprovalDetails(FileDecision.READ, target, null)
        }
        if (request.commandPreview != null) return null
        val decision = when (request.toolName.lowercase()) {
            "edit_file", "write_file" -> FileDecision.EDIT
            "delete_file" -> FileDecision.DELETE
            else -> return null
        }
        val target = request.affectedPaths.singleOrNull()?.takeIf { path ->
            path.length in 1..104 && path.matches(Regex("[A-Za-z0-9 ./_/-]+")) &&
                path.split('/').all { part -> part.isNotBlank() && !part.startsWith('.') &&
                    listOf("secret", "token", "credential", "password", "keystore", "apikey").none { part.contains(it, true) } }
        } ?: return null
        val reason = request.explanation.trim().takeIf {
            it.length in 1..170 && it.none(Char::isISOControl) && redactSecrets(it) == it
        } ?: return null
        return ApprovalDetails(decision, target, reason)
    }

    fun approvalFingerprint(request: ToolRequest): String = com.orqen.harness.data.CentralMemoryPolicy.hash(
        org.json.JSONArray(listOf(request.sessionId, request.approvalId, request.toolName,
            request.explanation, org.json.JSONArray(request.affectedPaths), request.risk.name,
            request.commandPreview.orEmpty(), request.canRememberForProject)).toString()
    )

    /** An unlocked card can approve a bounded read only when its single target can be shown. */
    fun directReadTarget(request: ToolRequest): String? {
        if (request.risk == RiskLevel.HIGH || request.commandPreview != null) return null
        if (request.toolName.lowercase() !in setOf("read", "read_file", "list_files", "ls")) return null
        val path = request.affectedPaths.singleOrNull()?.takeIf {
            it.length in 1..160 && it.none(Char::isISOControl) &&
                it.matches(Regex("[A-Za-z0-9 ./_/-]+")) &&
                it.split('/').none { part -> part.startsWith('.') || part.contains("secret", true) ||
                    part.contains("token", true) || part.contains("credential", true) }
        } ?: return null
        return path
    }
}
