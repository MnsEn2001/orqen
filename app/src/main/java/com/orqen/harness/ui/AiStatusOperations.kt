package com.orqen.harness.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import kotlinx.coroutines.delay

internal data class ActivityOperation(
    val entry: AiStatusEntry, val active: Boolean, val receivedAtMillis: Long,
) {
    fun ageMillis(now: Long, elapsedNow: Long): Long =
        (if (active && entry.liveToolElapsedStartMillis != null)
            elapsedNow - entry.liveToolElapsedStartMillis else now - receivedAtMillis).coerceAtLeast(0)
}

@Composable
internal fun LatestOperationCard(operation: ActivityOperation) {
    var age by remember(operation) { mutableLongStateOf(operation.ageMillis(System.currentTimeMillis(), SystemClock.elapsedRealtime())) }
    LaunchedEffect(operation) {
        while (true) {
            age = operation.ageMillis(System.currentTimeMillis(), SystemClock.elapsedRealtime())
            val interval = if (operation.active) 1_000L else 60_000L
            delay(interval - age % interval)
        }
    }
    val ageLabel = if (operation.active) {
        val seconds = age / 1_000
        stringResource(R.string.ai_status_operation_elapsed, seconds / 60, seconds % 60)
    } else {
        val minutes = age / 60_000
        when {
            minutes == 0L -> stringResource(R.string.ai_status_operation_just_now)
            minutes < 60L -> stringResource(R.string.ai_status_operation_minutes_ago, minutes)
            minutes < 1_440L -> stringResource(R.string.ai_status_operation_hours_ago, minutes / 60)
            else -> stringResource(R.string.ai_status_operation_days_ago, minutes / 1_440)
        }
    }
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (operation.active) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (operation.active) R.string.ai_status_operation_active else R.string.ai_status_operation_latest),
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                Text(operation.entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                if (operation.entry.detail.isNotBlank()) Text(operation.entry.detail,
                    style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(ageLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun RecoveryPlanCard(plan: RecoveryPlan, runActive: Boolean) {
    val status = when (plan.status) {
        RecoveryStatus.WAITING -> if (runActive) R.string.ai_status_recovery_waiting else R.string.ai_status_recovery_paused
        RecoveryStatus.FIXING -> if (runActive) R.string.ai_status_recovery_fixing else R.string.ai_status_recovery_paused
        RecoveryStatus.VERIFYING -> if (runActive) R.string.ai_status_recovery_verifying else R.string.ai_status_recovery_paused
        RecoveryStatus.RESOLVED -> R.string.ai_status_recovery_resolved
        RecoveryStatus.BLOCKED -> R.string.ai_status_recovery_blocked
    }
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(stringResource(status), style = MaterialTheme.typography.labelMedium,
                color = if (plan.status == RecoveryStatus.BLOCKED) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary)
            Text(plan.issue, style = MaterialTheme.typography.titleSmall)
            plan.steps.forEachIndexed { index, step ->
                val state = when (step.state) {
                    RecoveryStepState.PENDING -> R.string.ai_status_recovery_step_pending
                    RecoveryStepState.WORKING -> if (runActive) R.string.ai_status_recovery_step_working else R.string.ai_status_recovery_paused
                    RecoveryStepState.DONE -> R.string.ai_status_recovery_step_done
                    RecoveryStepState.BLOCKED -> R.string.ai_status_recovery_blocked
                }
                Text(stringResource(R.string.ai_status_recovery_step_format, index + 1, step.title, stringResource(state)),
                    style = MaterialTheme.typography.bodySmall)
            }
            if (plan.detail.isNotBlank()) {
                HorizontalDivider()
                Text(plan.detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
