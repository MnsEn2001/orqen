package com.orqen.harness.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orqen.harness.R
import com.orqen.harness.model.ActivityItem
import com.orqen.harness.ui.theme.OrqenEmerald

/** Coarse phase of a running task, derived from the newest activity items. */
enum class ActivityPhaseKind { THINKING, ANALYZING, READING, WRITING, COMMAND, TOOL, CHECKING, TESTING, BUILDING, STOPPED, DONE }

/**
 * Classifies activity text into a phase.
 *
 * This reads only what the runtime already reports (tool names, file paths, commands). It never
 * infers or displays the model's private reasoning.
 */
object ActivityPhasePolicy {

    private val testWord = Regex("\\b(?:tests?|testing|pytest|junit)\\b")
    private val buildWord = Regex("\\b(?:build(?:ing)?|compile|compiling|assemble)\\b")
    private val fileReaders = setOf("read", "glob", "grep", "view", "list", "read_file", "list_files", "inspect_project")
    private val fileWriters = setOf("write", "edit", "notebookedit", "patch", "apply_patch", "write_file", "edit_file")

    fun classify(title: String, detail: String, isCommand: Boolean = false): ActivityPhaseKind {
        val label = title.lowercase().trim().removePrefix("running ").removeSuffix(" completed")
        val payload = detail.lowercase()
        // A Read of build.gradle and an Edit in test/ are still a read and an edit.
        return when {
            label.startsWith("task stopped") || label == "stopped" || label.startsWith("หยุดงาน") -> ActivityPhaseKind.STOPPED
            label == "think" || label.startsWith("thinking") || label.startsWith("กำลังคิด") -> ActivityPhaseKind.THINKING
            label.startsWith("analy") || label.startsWith("plan") || label.startsWith("understanding") ||
                label.startsWith("กำลังวิเคราะห์") || label.startsWith("กำลังทำความเข้าใจ") -> ActivityPhaseKind.ANALYZING
            label in fileReaders || label.startsWith("reading") || label.startsWith("กำลังอ่าน") || label.startsWith("อ่านไฟล์") -> ActivityPhaseKind.READING
            label in fileWriters || label.startsWith("writing") || label.startsWith("กำลังเขียน") || label.startsWith("กำลังแก้") || label.startsWith("แก้ไขไฟล์") -> ActivityPhaseKind.WRITING
            label == "check_syntax" || label.startsWith("checking") || label.startsWith("verif") || label.startsWith("กำลังตรวจ") -> ActivityPhaseKind.CHECKING
            testWord.containsMatchIn(label) || label.startsWith("กำลังทดสอบ") -> ActivityPhaseKind.TESTING
            buildWord.containsMatchIn(label) || label.contains("บิลด์") -> ActivityPhaseKind.BUILDING
            isCommand || label == "bash" || label.startsWith("command") || label.startsWith("terminal") ||
                label.startsWith("กำลังรันคำสั่ง") -> when {
                testWord.containsMatchIn(payload) -> ActivityPhaseKind.TESTING
                buildWord.containsMatchIn(payload) -> ActivityPhaseKind.BUILDING
                else -> ActivityPhaseKind.COMMAND
            }
            label.isBlank() -> ActivityPhaseKind.THINKING
            else -> ActivityPhaseKind.TOOL
        }
    }

    /** Phase of the whole card: the newest unfinished item wins, else the newest item. */
    fun forCard(items: List<ActivityItem>, isRunning: Boolean): ActivityPhaseKind {
        if (items.isEmpty()) return ActivityPhaseKind.THINKING
        if (!isRunning) {
            val stopped = items.lastOrNull()?.let { classify(it.title, it.detail, it.isCommand) }
            if (stopped == ActivityPhaseKind.STOPPED) return ActivityPhaseKind.STOPPED
            return ActivityPhaseKind.DONE
        }
        val newest = items.lastOrNull { !it.isComplete } ?: items.last()
        return classify(newest.title, newest.detail, newest.isCommand)
    }
}

/** One agent's slice of the activity card (lead or a worker) in swarms mode. */
data class ActivityAgentGroup(
    val agentId: String,
    val label: String,
    val items: List<ActivityItem>,
    val isRunning: Boolean = false,
)

/** Compact duration used on the card header. */
internal fun formatActivityDuration(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"
}

/**
 * The single, collapsible activity card for one task.
 *
 * Replaces the previous stack of per-item rows and separate tool messages: the card is collapsed
 * by default, the header keeps updating with the live phase, and expanding reveals the real
 * runtime events. Rendering is windowed so a long run cannot monopolise the UI thread.
 */
@Composable
internal fun CollapsibleActivityCard(
    taskId: String,
    items: List<ActivityItem>,
    isRunning: Boolean,
    durationMillis: Long,
    modifier: Modifier = Modifier,
    agentGroups: List<ActivityAgentGroup> = emptyList(),
    expandedByDefault: Boolean = false,
    detailsEnabled: Boolean = true,
    headline: String? = null,
    scopeKey: String = "",
    startedAtMillis: Long? = null,
    explicitStatus: List<ActivityUiStatus?> = emptyList(),
) {
    val context = LocalContext.current
    val storageKey = remember(scopeKey, taskId) { ActivityTimelineExpansion.key(scopeKey, taskId) }
    var manualExpansion by rememberSaveable(storageKey) {
        mutableStateOf(if (scopeKey.isBlank()) null else ActivityTimelineExpansion.get(context, storageKey))
    }
    val expanded = manualExpansion ?: (expandedByDefault && isRunning)
    val clock by produceState(durationMillis, startedAtMillis, isRunning, durationMillis) {
        if (isRunning && startedAtMillis != null) {
            while (true) {
                value = (System.currentTimeMillis() - startedAtMillis).coerceAtLeast(0)
                delay(1_000)
            }
        }
    }
    val grouped = agentGroups.isNotEmpty()
    val shownItems = remember(items, agentGroups) { if (grouped) agentGroups.flatMap { it.items } else items }
    val totalItems = shownItems.size
    val successes = remember(shownItems) { shownItems.count { it.executionSucceeded == true } }
    val phase = ActivityPhasePolicy.forCard(shownItems, isRunning)
    val hasFailure = remember(shownItems) { shownItems.any { it.executionSucceeded == false } }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (detailsEnabled) Modifier.clickable {
                        manualExpansion = !expanded
                        if (scopeKey.isNotBlank()) ActivityTimelineExpansion.set(context, storageKey, !expanded)
                    } else Modifier)
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (hasFailure) {
                    ActivityStatusIcon(ActivityUiStatus.FAILED)
                } else if (isRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 1.8.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(
                                color = if (phase == ActivityPhaseKind.STOPPED) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                shape = CircleShape,
                            ),
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = headline?.takeIf(String::isNotBlank) ?: phaseLabel(phase),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (detailsEnabled) Text(
                        text = stringResource(R.string.activity_verified_summary, totalItems, successes, formatActivityDuration(clock)),
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (detailsEnabled) Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(
                        if (expanded) R.string.activity_collapse else R.string.activity_expand,
                    ),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }

            AnimatedVisibility(visible = expanded && detailsEnabled) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    if (grouped) {
                        agentGroups.forEach { group ->
                            AgentActivitySection(group)
                        }
                    } else {
                        ActivityEventList(taskId = taskId, items = items, isRunning = isRunning, explicitStatus = explicitStatus)
                    }
                    Text(
                        text = stringResource(R.string.activity_no_cot_note),
                        fontSize = 9.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AgentActivitySection(group: ActivityAgentGroup) {
    var open by rememberSaveable(group.agentId) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(
                        if (group.items.any { it.executionSucceeded == false }) MaterialTheme.colorScheme.error
                        else if (group.isRunning) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        CircleShape,
                    ),
            )
            Text(
                group.label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                group.items.size.toString(),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                imageVector = if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
        AnimatedVisibility(visible = open) {
            ActivityEventList(taskId = group.agentId, items = group.items, isRunning = group.isRunning)
        }
    }
}

/**
 * Windowed event list: only a bounded slice is composed, and the window grows on demand, so a run
 * with hundreds of tool calls stays responsive.
 */
@Composable
private fun ActivityEventList(taskId: String, items: List<ActivityItem>, isRunning: Boolean, explicitStatus: List<ActivityUiStatus?> = emptyList()) {
    var window by rememberSaveable(taskId) { mutableStateOf(INITIAL_ACTIVITY_WINDOW) }
    val visible = if (items.size <= window) items else items.takeLast(window)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (items.size > window) {
            TextButton(onClick = { window += ACTIVITY_WINDOW_STEP }) {
                Text(
                    stringResource(R.string.activity_show_earlier, items.size - window),
                    fontSize = 11.sp,
                )
            }
        }
        visible.forEachIndexed { idx, item ->
            key(item.toolStartedAtMillis, item.toolFinishedAtMillis.takeIf { item.toolStartedAtMillis == null },
                idx + (items.size - visible.size)) {
                var showDetails by rememberSaveable { mutableStateOf(false) }
                val phase = ActivityPhasePolicy.classify(item.title, item.detail, item.isCommand)
                val status = explicitStatus.getOrNull(idx + (items.size - visible.size)) ?: item.timelineStatus(isRunning)
                // "Think" rows may carry bridge planning traces. Expose the process state, not its text.
                // Logs/results remain available under a deliberate details tap, with bounded redaction.
                val details = remember(item.detail, phase) {
                    item.detail.take(2_000).takeIf { phase != ActivityPhaseKind.THINKING && it.isNotBlank() }
                        ?.let(ChatTranscriptExport::redact)
                }
                val inlineDetail = details?.lineSequence()?.firstOrNull()?.take(180)
                    ?.takeUnless { it.trimStart().startsWith('{') || it.trimStart().startsWith('[') }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .then(if (details != null) Modifier.clickable { showDetails = !showDetails } else Modifier)
                            .heightIn(min = 44.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ActivityPhaseIcon(phase, item.isComplete)
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (phase == ActivityPhaseKind.TOOL && item.title.isNotBlank())
                                    item.title else phaseLabel(phase),
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                            if (inlineDetail != null) Text(
                                text = inlineDetail,
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        ActivityStatusIcon(status)
                        if (details != null) Icon(
                            if (showDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            stringResource(if (showDetails) R.string.activity_collapse else R.string.activity_expand),
                            Modifier.size(16.dp),
                        )
                    }
                    if (showDetails && details != null) {
                        Text(details, Modifier.padding(start = 24.dp, end = 12.dp, bottom = 6.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp, maxLines = 16, overflow = TextOverflow.Ellipsis)
                        item.toolDurationMillis?.let {
                            Text(formatActivityDuration(it), Modifier.padding(start = 24.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        if (isRunning && visible.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ActivityPhaseIcon(ActivityPhaseKind.THINKING, isComplete = false)
                Text(
                    phaseLabel(ActivityPhaseKind.THINKING),
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

internal fun ActivityPhaseKind.glyph() = when (this) {
        ActivityPhaseKind.THINKING -> Icons.Default.AutoAwesome
        ActivityPhaseKind.ANALYZING -> Icons.Default.Psychology
        ActivityPhaseKind.READING -> Icons.Default.Description
        ActivityPhaseKind.WRITING -> Icons.Default.Edit
        ActivityPhaseKind.COMMAND -> Icons.Default.Terminal
        ActivityPhaseKind.TOOL -> Icons.Default.Extension
        ActivityPhaseKind.CHECKING -> Icons.Default.Search
        ActivityPhaseKind.TESTING -> Icons.Default.Science
        ActivityPhaseKind.BUILDING -> Icons.Default.Build
        ActivityPhaseKind.STOPPED -> Icons.Default.StopCircle
        ActivityPhaseKind.DONE -> Icons.Default.CheckCircle
}

@Composable
private fun ActivityStatusIcon(status: ActivityUiStatus) {
    val iconLabel = when (status) {
        ActivityUiStatus.SUCCEEDED -> Triple(Icons.Default.CheckCircle, R.string.activity_phase_done, OrqenEmerald)
        ActivityUiStatus.FAILED -> Triple(Icons.Default.ErrorOutline, R.string.activity_receipt_failed, MaterialTheme.colorScheme.error)
        ActivityUiStatus.APPROVAL -> Triple(Icons.Default.LockClock, R.string.activity_receipt_approval, Color(0xFFB68922))
        ActivityUiStatus.RETRYING -> Triple(Icons.Default.Refresh, R.string.activity_receipt_retry, MaterialTheme.colorScheme.primary)
        ActivityUiStatus.CANCELLED -> Triple(Icons.Default.Cancel, R.string.activity_receipt_cancelled, MaterialTheme.colorScheme.onSurfaceVariant)
        ActivityUiStatus.INTERRUPTED -> Triple(Icons.Default.PauseCircle, R.string.activity_receipt_interrupted, MaterialTheme.colorScheme.error)
        ActivityUiStatus.PENDING -> Triple(Icons.Default.AccessTime, R.string.activity_receipt_pending, MaterialTheme.colorScheme.onSurfaceVariant)
        ActivityUiStatus.RUNNING -> {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 1.5.dp)
            return
        }
        ActivityUiStatus.RECORDED -> return
    }
    Icon(iconLabel.first, stringResource(iconLabel.second), Modifier.size(16.dp), tint = iconLabel.third)
}

@Composable
private fun ActivityPhaseIcon(phase: ActivityPhaseKind, isComplete: Boolean, modifier: Modifier = Modifier) {
    Icon(
        imageVector = phase.glyph(),
        contentDescription = null,
        tint = when {
            phase == ActivityPhaseKind.STOPPED -> MaterialTheme.colorScheme.error
            isComplete -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.primary
        },
        modifier = modifier.size(18.dp),
    )
}

@Composable
private fun phaseLabel(phase: ActivityPhaseKind): String = when (phase) {
    ActivityPhaseKind.THINKING -> stringResource(R.string.activity_phase_thinking)
    ActivityPhaseKind.ANALYZING -> stringResource(R.string.activity_phase_analyzing)
    ActivityPhaseKind.READING -> stringResource(R.string.activity_phase_reading)
    ActivityPhaseKind.WRITING -> stringResource(R.string.activity_phase_writing)
    ActivityPhaseKind.COMMAND -> stringResource(R.string.activity_phase_command)
    ActivityPhaseKind.TOOL -> stringResource(R.string.activity_phase_tool)
    ActivityPhaseKind.CHECKING -> stringResource(R.string.activity_phase_checking)
    ActivityPhaseKind.TESTING -> stringResource(R.string.activity_phase_testing)
    ActivityPhaseKind.BUILDING -> stringResource(R.string.activity_phase_building)
    ActivityPhaseKind.STOPPED -> stringResource(R.string.ws_task_stopped)
    ActivityPhaseKind.DONE -> stringResource(R.string.activity_phase_done)
}

private const val INITIAL_ACTIVITY_WINDOW = 20
private const val ACTIVITY_WINDOW_STEP = 40
