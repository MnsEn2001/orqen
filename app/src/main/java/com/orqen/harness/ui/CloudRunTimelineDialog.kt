package com.orqen.harness.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.orqen.harness.R
import com.orqen.harness.cloud.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
internal fun CloudRunTimelineDialog(
    target: CloudRunTimelineTarget?,
    waitingForRun: Boolean,
    onLoad: suspend (CloudRunTimelineTarget) -> CloudRunTimeline,
    onLoadStepLog: (suspend (CloudStepLogTarget) -> String)?,
    buildStatusText: String? = null,
    titleOverride: String? = null,
    subtitleOverride: String? = null,
    contextHint: String? = null,
    onRefreshWithoutRun: (() -> Unit)? = null,
    onOpenGitHub: (() -> Unit)? = null,
    onLinkRepository: (() -> Unit)? = null,
    onStartRemote: (() -> Unit)? = null,
    onPushProject: (() -> Unit)? = null,
    onObservedRun: ((GitHubWorkflowRun) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val load by rememberUpdatedState(onLoad)
    val observe by rememberUpdatedState(onObservedRun)
    var timeline by remember(target) { mutableStateOf<CloudRunTimeline?>(null) }
    var errorRes by remember(target) { mutableStateOf<Int?>(null) }
    var copied by remember(target) { mutableStateOf<Boolean?>(null) }
    var refresh by remember(target) { mutableIntStateOf(0) }
    var now by remember(target) { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedStep by remember(target) { mutableStateOf<CloudStepLogTarget?>(null) }

    LaunchedEffect(target, lifecycle, refresh) {
        if (target == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                try {
                    timeline = load(target).also { observe?.invoke(it.run) }
                    errorRes = null
                    if (timeline?.run?.completed == true) break
                    delay(5_000L)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    val api = error as? GitHubApiException
                    errorRes = when {
                        api?.rateLimited == true -> R.string.cloud_timeline_rate_limited
                        api?.unauthorized == true || api?.forbidden == true -> R.string.cloud_timeline_permission
                        else -> R.string.cloud_timeline_unavailable
                    }
                    if (api?.rateLimited == true || api?.unauthorized == true || api?.forbidden == true) break
                    delay(15_000L)
                }
            }
        }
    }

    val current = timeline
    val emptyReason = when {
        target == null && waitingForRun -> R.string.cloud_timeline_waiting_run
        target == null -> if (contextHint == null) R.string.cloud_timeline_no_jobs else null
        current == null && errorRes == null -> R.string.cloud_timeline_loading
        current == null -> null
        current.run.completed -> R.string.cloud_timeline_no_jobs
        else -> R.string.cloud_timeline_waiting_jobs
    }
    val hasLiveRows = current?.run?.completed == false
    LaunchedEffect(target, lifecycle, hasLiveRows) {
        if (!hasLiveRows) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                now = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }

    val stepLog = selectedStep?.takeIf { it.attempt == current?.run?.runAttempt }
    if (stepLog != null && onLoadStepLog != null) {
        CloudStepLogDialog(stepLog, onLoadStepLog) { selectedStep = null }
        return
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 12.dp).fillMaxWidth().fillMaxHeight(0.90f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 6.dp, end = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            current?.run?.workflowName?.takeIf { it.isNotBlank() }
                                ?: titleOverride ?: stringResource(R.string.cloud_timeline_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val run = current?.run
                        Text(
                            if (run != null) stringResource(
                                R.string.cloud_timeline_run_header, run.runNumber, run.runAttempt,
                                stringResource(workflowStatusLabel(workflowRowStatus(run.status, run.conclusion))),
                            ) else stringResource(R.string.cloud_timeline_title),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (target != null || onRefreshWithoutRun != null) IconButton(onClick = {
                        if (target == null) onRefreshWithoutRun?.invoke() else refresh++
                    }) {
                        Icon(Icons.Default.Refresh, stringResource(R.string.refresh))
                    }
                    IconButton(onClick = {
                        val snapshot = current
                        val capturedAt = System.currentTimeMillis()
                        val title = snapshot?.run?.workflowName?.takeIf(String::isNotBlank)
                            ?: titleOverride ?: context.getString(R.string.cloud_timeline_title)
                        val notices = listOfNotNull(
                            buildStatusText, contextHint,
                            errorRes?.let { context.getString(it) },
                            emptyReason?.takeIf { snapshot?.jobs.isNullOrEmpty() }?.let { context.getString(it) },
                        )
                        val report = formatCloudRunReport(
                            timeline = snapshot,
                            target = target,
                            title = title,
                            notices = notices,
                            runHeader = { run, state -> context.getString(
                                R.string.cloud_timeline_run_header,
                                run.runNumber, run.runAttempt, context.getString(workflowStatusLabel(state)),
                            ) },
                            rowStatus = { state, start, end ->
                                val status = context.getString(workflowStatusLabel(state))
                                val duration = workflowElapsedSeconds(state, start, end, capturedAt)
                                if (duration == null) status else {
                                    val time = if (duration >= 60) context.getString(
                                        R.string.cloud_timeline_minutes_seconds, duration / 60, duration % 60,
                                    ) else context.getString(R.string.cloud_timeline_seconds, duration)
                                    context.getString(R.string.cloud_timeline_status_duration, status, time)
                                }
                            },
                            unnamed = context.getString(R.string.cloud_timeline_unknown),
                        )
                        copied = runCatching {
                            val clipboard = requireNotNull(context.getSystemService(ClipboardManager::class.java))
                            val clip = ClipData.newPlainText(title, report)
                            clip.description.extras = PersistableBundle().apply {
                                putBoolean("android.content.extra.IS_SENSITIVE", true)
                            }
                            clipboard.setPrimaryClip(clip)
                        }.isSuccess
                    }) {
                        Icon(Icons.Default.ContentCopy, stringResource(R.string.cloud_timeline_copy_all))
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, stringResource(R.string.action_cancel))
                    }
                }
                HorizontalDivider()
                if (contextHint != null) Text(
                    contextHint, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (onOpenGitHub != null || onLinkRepository != null || onPushProject != null) {
                    Row(Modifier.padding(horizontal = 8.dp)) {
                        if (onOpenGitHub != null) TextButton(onClick = onOpenGitHub) {
                            Text(stringResource(R.string.cloud_repository_open))
                        }
                        if (onPushProject != null) TextButton(onClick = onPushProject) {
                            Text(stringResource(R.string.cloud_repository_push))
                        }
                        if (onLinkRepository != null) TextButton(onClick = onLinkRepository) {
                            Text(stringResource(R.string.cloud_repository_create_title))
                        }
                    }
                }
                if (onStartRemote != null) TextButton(onClick = onStartRemote, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.godot_build_start_remote))
                }
                copied?.let { success ->
                    Text(
                        stringResource(if (success) R.string.cloud_timeline_copied else R.string.cloud_timeline_copy_failed),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
                if (errorRes != null) Text(
                    stringResource(requireNotNull(errorRes)),
                    modifier = Modifier.padding(14.dp),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (current == null || current.jobs.isEmpty()) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (errorRes == null && (if (target == null) waitingForRun else current?.run?.completed != true)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        }
                        emptyReason?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 14.dp)) {
                        current.jobs.forEach { job ->
                            item(key = "job-${job.id}") {
                                val state = workflowRowStatus(job.status, job.conclusion)
                                Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                                    WorkflowTimelineRow(job.name, state, job.startedAt, job.completedAt, now, isJob = true)
                                }
                            }
                            items(job.steps.mapIndexed { index, step -> index to step }, key = { (index, step) ->
                                "step-${job.id}-${step.number}-$index"
                            }) { (_, step) ->
                                val status = workflowRowStatus(step.status, step.conclusion)
                                val openLog: (() -> Unit)? =
                                    if (target != null && onLoadStepLog != null && step.number > 0 &&
                                        status in setOf(WorkflowRowStatus.FAILED, WorkflowRowStatus.PASSED, WorkflowRowStatus.CANCELLED)
                                    ) {
                                        { selectedStep = CloudStepLogTarget(target, current.run.runAttempt,
                                            job.id, job.name, step.number, step.name) }
                                    } else null
                                WorkflowTimelineRow(
                                    step.name, status, step.startedAt, step.completedAt, now,
                                    onOpenLog = openLog,
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkflowTimelineRow(
    name: String,
    state: WorkflowRowStatus,
    startedAt: String?,
    endedAt: String?,
    now: Long,
    isJob: Boolean = false,
    onOpenLog: (() -> Unit)? = null,
) {
    val tint = when (state) {
        WorkflowRowStatus.PASSED -> Color(0xFF2E9E55)
        WorkflowRowStatus.QUEUED, WorkflowRowStatus.RUNNING -> Color(0xFFC18B00)
        WorkflowRowStatus.FAILED -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val elapsed = workflowElapsedSeconds(state, startedAt, endedAt, now)
    val statusText = stringResource(workflowStatusLabel(state))
    Row(
        modifier = Modifier.fillMaxWidth().then(
            if (onOpenLog == null) Modifier else Modifier.clickable(
                onClickLabel = stringResource(R.string.cloud_step_log_open),
                onClick = onOpenLog,
            ),
        ).padding(start = if (isJob) 14.dp else 20.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state == WorkflowRowStatus.RUNNING) {
            CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp, color = tint, trackColor = tint.copy(alpha = 0.20f))
        } else Icon(
            imageVector = when (state) {
                WorkflowRowStatus.PASSED -> Icons.Default.CheckCircle
                WorkflowRowStatus.QUEUED -> Icons.Default.Schedule
                WorkflowRowStatus.FAILED -> Icons.Default.ErrorOutline
                WorkflowRowStatus.CANCELLED -> Icons.Default.Close
                else -> Icons.Default.RemoveCircleOutline
            },
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                name.ifBlank { stringResource(R.string.cloud_timeline_unknown) },
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = if (isJob) FontFamily.Default else FontFamily.Monospace,
                fontWeight = if (isJob) FontWeight.SemiBold else FontWeight.Normal,
            )
            val duration = elapsed?.let {
                if (it >= 60) stringResource(R.string.cloud_timeline_minutes_seconds, it / 60, it % 60)
                else stringResource(R.string.cloud_timeline_seconds, it)
            }
            Text(
                if (duration == null) statusText else stringResource(R.string.cloud_timeline_status_duration, statusText, duration),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onOpenLog != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = tint)

    }
}

private fun workflowStatusLabel(state: WorkflowRowStatus): Int = when (state) {
    WorkflowRowStatus.PASSED -> R.string.cloud_timeline_passed
    WorkflowRowStatus.RUNNING -> R.string.cloud_timeline_running
    WorkflowRowStatus.QUEUED -> R.string.cloud_timeline_queued
    WorkflowRowStatus.FAILED -> R.string.cloud_timeline_failed
    WorkflowRowStatus.SKIPPED -> R.string.cloud_timeline_skipped
    WorkflowRowStatus.CANCELLED -> R.string.cloud_timeline_cancelled
    WorkflowRowStatus.UNKNOWN -> R.string.cloud_timeline_unknown
}
