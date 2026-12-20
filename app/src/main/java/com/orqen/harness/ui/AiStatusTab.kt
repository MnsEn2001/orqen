package com.orqen.harness.ui

import android.content.Context
import android.os.SystemClock
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class AiStatusKind { ALL, TOOL, PROBLEM, STATUS }
private enum class AiStatusSection { PLAN, ACTIVITY, PROBLEMS, RECOVERY }

internal data class AiStatusEntry(
    val key: String,
    val title: String,
    val detail: String,
    val kind: AiStatusKind,
    val pending: Boolean,
    val phase: ActivityPhaseKind,
    val toolStartedAtMillis: Long? = null,
    val toolFinishedAtMillis: Long? = null,
    val toolDurationMillis: Long? = null,
    val liveToolElapsedStartMillis: Long? = null,
    val succeeded: Boolean? = null,
) {
    val hasToolTiming: Boolean get() = toolStartedAtMillis != null || toolFinishedAtMillis != null
}

internal object AiStatusTimeline {
    private val internal = Regex("""(?i)^(?:think|thinking|reasoning|chain of thought)(?:\b|:)""")
    private val problem = Regex("""(?i)\b(?:failed|failure|error|timed out|blocked|stalled|task stopped|unrecoverable)\b|ข้อผิดพลาด|ล้มเหลว|ติดขัด|หมดเวลา|พักงาน|หยุดงาน""")
    private val tool = Regex("""(?i)^(?:running |tool |list_files|inspect_project|read_file|write_file|edit_file|delete_file|check_syntax|install_runtime_tool|browser_)""")

    private fun safe(key: String, item: ActivityItem): AiStatusEntry? {
        if (AiStatusPlan.isPlan(item) || item.recoveryPlanPayload != null) return null
        val title = ChatTranscriptExport.redact(item.title).trim()
        if (title.isBlank() || internal.containsMatchIn(title)) return null
        val detail = ChatTranscriptExport.redact(item.detail).trim()
        val kind = when {
            item.executionSucceeded == false || (item.executionSucceeded == null &&
                (problem.containsMatchIn(title) || detail.startsWith("Tool failed", ignoreCase = true))) ->
                AiStatusKind.PROBLEM
            item.toolStartedAtMillis != null || item.toolFinishedAtMillis != null ||
                item.isCommand || tool.containsMatchIn(title) -> AiStatusKind.TOOL
            else -> AiStatusKind.STATUS
        }
        val liveStart = item.toolStartedElapsedMillis.takeIf { key.startsWith("live:") && !item.isComplete }
        return AiStatusEntry(key, title, detail, kind, !item.isComplete,
            ActivityPhasePolicy.classify(title, detail, item.isCommand), item.toolStartedAtMillis,
            item.toolFinishedAtMillis, item.toolDurationMillis, liveStart, item.executionSucceeded)
    }

    fun savedEntries(messages: List<ChatMessage>): List<AiStatusEntry> = buildList {
        for (message in messages) {
            if (!message.fromUser) message.workItems.forEachIndexed { i, item ->
                safe("saved:${message.id}:$i", item)?.let(::add)
            }
        }
    }

    fun entries(messages: List<ChatMessage>, live: List<ActivityItem>, recovery: RunRecoveryState?): List<AiStatusEntry> =
        withLive(savedEntries(messages), live, recovery)

    fun withLive(saved: List<AiStatusEntry>, live: List<ActivityItem>, recovery: RunRecoveryState?): List<AiStatusEntry> {
        if (live.isEmpty() && recovery == null) return saved
        return buildList {
            addAll(saved)
            live.forEachIndexed { i, item -> safe("live:$i:${item.title.hashCode()}", item)?.let(::add) }
            if (recovery != null) {
                // The recovery card can mirror an existing activity. Add the actual error only once.
                val detail = recovery.redactedError.ifBlank { recovery.detail }
                val safeDetail = ChatTranscriptExport.redact(detail).trim()
                if (safeDetail.isNotBlank() && none { it.detail == safeDetail }) {
                    safe("recovery:${recovery.stage.name}", ActivityItem(recovery.title, detail, recovery.terminal))
                        ?.let { add(if (recovery.redactedError.isNotBlank()) it.copy(kind = AiStatusKind.PROBLEM) else it) }
                }
            }
        }
    }

    fun latestOperation(rows: List<AiStatusEntry>, runActive: Boolean): ActivityOperation? {
        val active = if (runActive) rows.asReversed().firstOrNull {
            it.key.startsWith("live:") && it.pending && it.toolStartedAtMillis != null
                && it.toolFinishedAtMillis == null
        } else null
        if (active != null) return ActivityOperation(active, true, active.toolStartedAtMillis!!)
        val latest = rows.asReversed().maxByOrNull {
            it.toolFinishedAtMillis ?: it.toolStartedAtMillis ?: 0L
        } ?: return null
        val receivedAt = latest.toolFinishedAtMillis ?: latest.toolStartedAtMillis ?: return null
        return ActivityOperation(latest, false, receivedAt)
    }

    const val LATEST_COUNT = 8
    private const val HISTORY_PAGE_SIZE = 20

    fun olderPageCount(total: Int): Int {
        val older = (total - LATEST_COUNT).coerceAtLeast(0)
        return if (older == 0) 0 else 1 + (older - 1) / HISTORY_PAGE_SIZE
    }

    /** Page 0 is the compact latest view. Pages 1..N go back in time; every page is newest-first. */
    fun page(newestFirst: List<AiStatusEntry>, requestedPage: Int): List<AiStatusEntry> {
        val page = requestedPage.coerceIn(0, olderPageCount(newestFirst.size))
        if (page == 0) return newestFirst.take(LATEST_COUNT)
        val from = LATEST_COUNT + (page - 1) * HISTORY_PAGE_SIZE
        return newestFirst.subList(from, from + (newestFirst.size - from).coerceAtMost(HISTORY_PAGE_SIZE))
    }

    fun copy(entries: List<AiStatusEntry>, selected: Set<String>? = null): String =
        entries.asSequence().filter { selected == null || it.key in selected }.joinToString("\n\n") {
            if (it.detail.isBlank()) it.title else "${it.title}\n${it.detail}"
        }
}

@Composable
internal fun AiStatusTab(
    state: AppUiState,
    onViewChanges: () -> Unit,
    onShareLarge: suspend (Context, String) -> Unit,
    approvalContent: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val project = state.activeProject?.id
    val chat = state.activeChatId
    var section by remember(project, chat) { mutableStateOf(AiStatusSection.PLAN) }
    var filter by remember(project, chat) { mutableStateOf(AiStatusKind.ALL) }
    var selected by remember(project, chat) { mutableStateOf(emptySet<String>()) }
    var expandedDetail by remember(project, chat) { mutableStateOf<String?>(null) }
    var requestedPage by remember(project, chat) { mutableIntStateOf(0) }
    val scrollState = rememberLazyListState()
    // A new live status must not run credential redaction on the whole saved chat again.
    var saved by remember(project, chat) { mutableStateOf(emptyList<AiStatusEntry>()) }
    var savedPlans by remember(project, chat) { mutableStateOf(AiPlanHistory(null, emptyList())) }
    var savedRecoveries by remember(project, chat) { mutableStateOf(emptyList<RecoveryPlan>()) }
    LaunchedEffect(project, chat, state.messages) {
        val history = state.messages
        val (entries, plans, recoveries) = withContext(Dispatchers.Default) {
            Triple(AiStatusTimeline.savedEntries(history), AiStatusPlan.saved(history), AiStatusRecovery.collect(history))
        }
        saved = entries
        savedPlans = plans
        savedRecoveries = recoveries
    }
    val rows = remember(saved, state.liveProcess, state.recovery) {
        AiStatusTimeline.withLive(saved, state.liveProcess, state.recovery)
    }
    val livePlan = remember(state.activeSessionId, state.liveProcess, state.messages) {
        val item = state.activeSessionId?.let { AiStatusPlan.lastForSession(state.liveProcess, state.messages, it) }
            ?: state.liveProcess.lastOrNull(AiStatusPlan::isPlan)
        item?.let { AiStatusPlan.fromItem("current", it) }
    }
    val plan = livePlan ?: savedPlans.current
    val planBlocked = plan?.steps.orEmpty().filter { it.state == AiPlanStepState.BLOCKED }
    val currentAction = if (state.isRunning) {
        state.liveProcess.lastOrNull { !it.isComplete && (it.toolStartedAtMillis != null || it.isCommand) }
            ?.let { listOf(it.title, it.detail.take(140)).filter(String::isNotBlank).joinToString(" · ") }
            ?: state.statusRowTitle
    } else null
    val recoveryPlans = remember(savedRecoveries, state.liveProcess) {
        AiStatusRecovery.merge(savedRecoveries, state.liveProcess)
    }
    val scoped = remember(rows, section) {
        if (section == AiStatusSection.PROBLEMS) rows.filter { it.kind == AiStatusKind.PROBLEM } else rows
    }
    var showOlderPlans by remember(project, chat) { mutableStateOf(false) }
    val validSelection = remember(scoped, selected) {
        if (selected.isEmpty()) emptySet() else scoped.asSequence().map { it.key }.filter { it in selected }.toSet()
    }
    val newestFirst = remember(scoped, section, filter) {
        (if (section == AiStatusSection.ACTIVITY && filter == AiStatusKind.TOOL)
            scoped.filter { it.kind == AiStatusKind.TOOL || it.hasToolTiming } else scoped).asReversed()
    }
    val olderPages = AiStatusTimeline.olderPageCount(newestFirst.size)
    val page = requestedPage.coerceIn(0, olderPages)
    val visible = remember(newestFirst, page) { AiStatusTimeline.page(newestFirst, page) }
    LaunchedEffect(project, chat, section, filter, page) { scrollState.scrollToItem(0) }

    fun copy(entries: List<AiStatusEntry>, keys: Set<String>? = null) {
        scope.launch {
            // Full export stays independent of the current page and off the UI thread.
            val (text, large) = withContext(Dispatchers.Default) {
                val result = AiStatusTimeline.copy(entries, keys)
                result to (result.toByteArray().size > 190_000)
            }
            if (text.isBlank()) return@launch
            if (large) {
                Toast.makeText(context, AppStrings.get(context, R.string.ai_status_large), Toast.LENGTH_SHORT).show()
                runCatching { onShareLarge(context, text) }.onFailure {
                    Toast.makeText(context, AppStrings.get(context, R.string.chat_export_failed), Toast.LENGTH_SHORT).show()
                }
            } else {
                clipboard.setText(AnnotatedString(text))
                Toast.makeText(context, AppStrings.get(context, R.string.ai_status_copied), Toast.LENGTH_SHORT).show()
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        val issueCount = remember(rows, planBlocked) { rows.count { it.kind == AiStatusKind.PROBLEM } + planBlocked.size }
        val labels = listOf(R.string.ai_status_work_plan, R.string.ai_status_section_activity,
            R.string.ai_status_problems, R.string.ai_status_recovery)
        TabRow(selectedTabIndex = section.ordinal) {
            AiStatusSection.entries.forEachIndexed { index, tab ->
                Tab(selected = section == tab, onClick = {
                    if (section != tab) {
                        section = tab
                        filter = AiStatusKind.ALL
                        selected = emptySet()
                        requestedPage = 0
                        expandedDetail = null
                    }
                }, text = {
                    val label = stringResource(labels[index])
                    Text(if (tab == AiStatusSection.PROBLEMS && issueCount > 0) "$label ($issueCount)" else label,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (tab == AiStatusSection.PROBLEMS && issueCount > 0) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface)
                })
            }
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 12.dp),
            state = scrollState, contentPadding = PaddingValues(vertical = 6.dp),
        ) {
        item(key = "approval") { approvalContent() }
        if (section == AiStatusSection.PLAN) {
            item(key = "plan") { AiPlanCard(plan, state.isRunning && livePlan != null, currentAction) }
        }
        if (section == AiStatusSection.PLAN && savedPlans.older.isNotEmpty()) {
            item(key = "plan-history-toggle") {
                TextButton(onClick = { showOlderPlans = !showOlderPlans }) {
                    Text(stringResource(if (showOlderPlans) R.string.ai_status_less else R.string.ai_status_previous_plans))
                }
            }
            if (showOlderPlans) {
                items(savedPlans.older, key = { "plan-history:${it.key}" }) { AiPlanCard(it) }
            }
        }
        if (section == AiStatusSection.PROBLEMS) {
            items(planBlocked, key = { "blocked-step:${it.number}" }) { step ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(stringResource(R.string.ai_status_plan_blocked), color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.labelMedium)
                        Text("${step.number}. ${ChatTranscriptExport.redact(step.title)}",
                            color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }
        if (section == AiStatusSection.RECOVERY) {
            if (recoveryPlans.isEmpty()) {
                item(key = "recovery-empty") {
                    Text(stringResource(R.string.ai_status_recovery_empty), Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(recoveryPlans, key = { "recovery:${it.key}" }) { RecoveryPlanCard(it, state.isRunning && state.activeSessionId == it.sessionId) }
            }
        }
        if (section == AiStatusSection.ACTIVITY || section == AiStatusSection.PROBLEMS) {
        if (section == AiStatusSection.ACTIVITY) {
            val current = AiStatusTimeline.latestOperation(rows, state.isRunning)
            if (current != null) item(key = "latest-operation") { LatestOperationCard(current) }
        }
        item(key = "activity-controls") {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ai_status_this_chat), modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = onViewChanges) { Text(stringResource(R.string.ws_tab_changed_files_short)) }
                }
                if (state.isRunning && state.statusRowTitle.isNotBlank()) {
                    Text(ChatTranscriptExport.redact(state.statusRowTitle),
                        modifier = Modifier.padding(vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (section == AiStatusSection.ACTIVITY) Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    listOf(AiStatusKind.ALL to R.string.ai_status_all, AiStatusKind.TOOL to R.string.ai_status_tools).forEach { (kind, label) ->
                        FilterChip(selected = filter == kind, onClick = {
                            if (filter != kind) {
                                filter = kind
                                requestedPage = 0
                                expandedDetail = null
                            }
                        }, label = { Text(stringResource(label)) })
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { copy(scoped, validSelection) }, enabled = validSelection.isNotEmpty()) {
                        Text(stringResource(R.string.ai_status_copy_selected, validSelection.size))
                    }
                    TextButton(onClick = { copy(scoped) }, enabled = scoped.isNotEmpty()) {
                        Text(stringResource(R.string.ai_status_copy_all))
                    }
                }
                HorizontalDivider()
                if (visible.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (page == 0) stringResource(R.string.ai_status_latest)
                                else stringResource(R.string.ai_status_history_page, page, olderPages),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                if (page == 0) stringResource(R.string.ai_status_latest_count, visible.size, newestFirst.size)
                                else stringResource(R.string.ai_status_newest_first),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (olderPages > 0) {
                            TextButton(onClick = {
                                expandedDetail = null
                                requestedPage = if (page == 0) 1 else 0
                            }) {
                                Text(stringResource(if (page == 0) R.string.ai_status_open_history else R.string.ai_status_close_history))
                            }
                        }
                    }
                    if (page > 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(enabled = page > 1, onClick = { expandedDetail = null; requestedPage = page - 1 }) {
                                Text(stringResource(R.string.ai_status_newer_page))
                            }
                            TextButton(enabled = page < olderPages, onClick = { expandedDetail = null; requestedPage = page + 1 }) {
                                Text(stringResource(R.string.ai_status_older_page))
                            }
                        }
                    }
                }
                if (visible.isEmpty() && (section != AiStatusSection.PROBLEMS || planBlocked.isEmpty())) {
                    Text(stringResource(if (section == AiStatusSection.PROBLEMS) R.string.ai_status_no_problems else R.string.ai_status_empty), modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(visible, key = { it.key }) { entry ->
            val failed = entry.kind == AiStatusKind.PROBLEM
            val rowColor = if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface
            val textColor = if (failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            Surface(color = rowColor, shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            val checked = entry.key in validSelection
            val toggle = { selected = if (checked) selected - entry.key else selected + entry.key }
            Row(
                Modifier.fillMaxWidth().clickable(onClick = toggle).padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = checked, onCheckedChange = { toggle() })
                val icon = when {
                    entry.kind == AiStatusKind.PROBLEM -> Icons.Default.Warning
                    entry.kind == AiStatusKind.STATUS && entry.phase == ActivityPhaseKind.TOOL -> Icons.Default.Info
                    else -> entry.phase.glyph()
                }
                Icon(icon, null, Modifier.size(17.dp),
                    tint = if (entry.kind == AiStatusKind.PROBLEM) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(horizontal = 7.dp)) {
                    val open = entry.key == expandedDetail
                    var titleOverflow by remember(entry.title) { mutableStateOf(false) }
                    var detailOverflow by remember(entry.detail) { mutableStateOf(false) }
                    Text(entry.title, style = MaterialTheme.typography.bodyMedium, color = textColor,
                        maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                        onTextLayout = { if (!open) titleOverflow = it.hasVisualOverflow })
                    if (failed || entry.succeeded == true) {
                        Text(stringResource(if (failed) R.string.ai_status_problem_badge else R.string.md_tool_completed_successfully),
                            style = MaterialTheme.typography.labelSmall, color = textColor)
                    }
                    if (entry.detail.isNotBlank()) {
                        Text(entry.detail, color = textColor,
                            style = MaterialTheme.typography.bodySmall, maxLines = if (open) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            onTextLayout = { if (!open) detailOverflow = it.hasVisualOverflow })
                    }
                    if (open && entry.hasToolTiming) ToolTimingDetail(entry)
                    if (open || titleOverflow || detailOverflow || entry.hasToolTiming) {
                        TextButton(onClick = { expandedDetail = if (open) null else entry.key }) {
                            Text(stringResource(if (open) R.string.ai_status_less else R.string.ai_status_more))
                        }
                    }
                    if (entry.pending && state.isRunning && entry.key.startsWith("live:")) Text(stringResource(R.string.ai_status_active),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { copy(listOf(entry)) }) {
                    Icon(Icons.Default.ContentCopy, stringResource(R.string.ai_status_copy_one), Modifier.size(18.dp))
                }
            }
            }
        }
        }
        }
    }
}

@Composable
private fun ToolTimingDetail(entry: AiStatusEntry) {
    val locale = LocalConfiguration.current.locales[0]
    val clock = remember(locale) { SimpleDateFormat("HH:mm:ss", locale) }
    val liveStart = entry.liveToolElapsedStartMillis
    val duration by produceState(entry.toolDurationMillis, entry.key, liveStart, entry.toolDurationMillis) {
        value = entry.toolDurationMillis
        if (liveStart != null) {
            while (true) {
                value = elapsedToolMillis(liveStart, SystemClock.elapsedRealtime())
                delay(1000L)
            }
        }
    }
    val unknown = stringResource(R.string.tool_timing_unknown)
    val started = entry.toolStartedAtMillis?.let { clock.format(Date(it)) } ?: unknown
    val ended = entry.toolFinishedAtMillis?.let { clock.format(Date(it)) }
        ?: if (liveStart != null) stringResource(R.string.ai_status_active) else unknown
    val timeSpent = duration?.let { android.text.format.DateUtils.formatElapsedTime(it / 1000L) } ?: unknown
    val durationLabel = stringResource(R.string.tool_timing_duration, timeSpent)
    val range = when {
        entry.toolStartedAtMillis == null -> stringResource(R.string.tool_timing_finish, ended)
        entry.toolFinishedAtMillis == null && liveStart == null -> stringResource(R.string.tool_timing_start, started)
        else -> "$started – $ended"
    }
    Text("$range | $durationLabel", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AiPlanCard(plan: AiPlanSnapshot?, active: Boolean = false, currentAction: String? = null) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.4f
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ai_status_work_plan), style = MaterialTheme.typography.titleSmall)
            if (plan == null) {
                Text(stringResource(R.string.ai_status_no_work_plan),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (plan != null) {
                val done = plan.steps.count { it.state == AiPlanStepState.DONE }
                val total = plan.steps.size
                Text(stringResource(R.string.ai_status_steps_done, done, total), style = MaterialTheme.typography.labelLarge)
                LinearProgressIndicator(progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
            }
            if (!currentAction.isNullOrBlank()) {
                Text(ChatTranscriptExport.redact(currentAction), style = MaterialTheme.typography.bodySmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            plan?.steps?.forEach { step ->
                val (label, tint) = when (step.state) {
                    AiPlanStepState.QUEUED -> R.string.sw_task_queued to MaterialTheme.colorScheme.onSurfaceVariant
                    AiPlanStepState.WORKING -> (if (active) R.string.sw_task_running else R.string.ai_status_last_active_step) to
                        (if (dark) Color(0xFFF5C85B) else Color(0xFF765200))
                    AiPlanStepState.DONE -> R.string.sw_task_done to
                        (if (dark) Color(0xFF83D298) else Color(0xFF216938))
                    AiPlanStepState.DEFERRED -> R.string.managed_plan_step_deferred to MaterialTheme.colorScheme.tertiary
                    AiPlanStepState.CANCELLED -> R.string.sw_status_cancelled to MaterialTheme.colorScheme.onSurfaceVariant
                    AiPlanStepState.WAITING_EXTERNAL -> R.string.godot_build_waiting_label to MaterialTheme.colorScheme.tertiary
                    AiPlanStepState.BLOCKED -> R.string.ai_status_plan_blocked to MaterialTheme.colorScheme.error
                }
                val running = active && plan.working?.number == step.number
                Surface(color = when {
                    step.state == AiPlanStepState.BLOCKED -> MaterialTheme.colorScheme.errorContainer
                    running -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surface
                }, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${step.number}.", style = MaterialTheme.typography.labelMedium, color = tint)
                    Column {
                        Text(ChatTranscriptExport.redact(step.title), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = tint)
                        PlanStepElapsed(plan.elapsedMillis[step.number], plan.runningSince.takeIf { running })
                    }
                }
                }
            }
        }
    }
}


@Composable
private fun PlanStepElapsed(recorded: Long?, since: Long?) {
    if (recorded == null && since == null) return
    val base = recorded ?: 0L
    val millis by produceState(base, base, since) {
        value = base
        if (since != null) while (true) {
            value = base + (SystemClock.elapsedRealtime() - since).coerceAtLeast(0L)
            delay(1000)
        }
    }
    Text(stringResource(R.string.tool_timing_duration, android.text.format.DateUtils.formatElapsedTime(millis / 1000L)),
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
