package com.orqen.harness.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.model.DevStack
import com.orqen.harness.runtime.DevStackInstallStatus
import com.orqen.harness.runtime.retryableDevStacks

@Composable
internal fun DeveloperToolsPanel(
    state: AppUiState,
    onInstall: (List<DevStack>) -> Unit,
    onRemove: (DevStack) -> Unit,
) {
    var selection by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val available = DevStack.entries.filter { it != DevStack.WEB && it !in state.installedDevStacks }
    val selected = selection.mapNotNull { name -> available.firstOrNull { it.name == name } }
    val busy = state.devStackInstalling != null || state.devStackQueue.any { it.status.active }
    val completed = state.devStackQueue.associateBy { it.stack }
    val retryable = retryableDevStacks(state.devStackQueue, state.installedDevStacks)
    val queued = state.devStackQueue.count { it.status == DevStackInstallStatus.QUEUED }
    val installing = state.devStackQueue.firstOrNull { it.status == DevStackInstallStatus.INSTALLING }

    Text(stringResource(R.string.st_tools_included_note), style = MaterialTheme.typography.bodyMedium)
    if (available.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                enabled = !busy,
                onClick = { selection = if (selected.size == available.size) arrayListOf()
                    else ArrayList(available.map { it.name }) },
            ) {
                Text(stringResource(if (selected.size == available.size) R.string.dev_install_clear else R.string.dev_install_select_all))
            }
            Button(
                enabled = selected.isNotEmpty() && !busy,
                onClick = { onInstall(selected) },
            ) {
                Text(stringResource(R.string.dev_install_selected, selected.size))
            }
        }
    }
    if (installing != null) {
        Text(stringResource(R.string.dev_install_queue_summary, installing.stack.localizedLabel(), queued),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
    if (retryable.isNotEmpty() && !busy) {
        Text(stringResource(R.string.dev_install_retry_remaining_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { onInstall(retryable) }) {
            Text(stringResource(R.string.dev_install_retry_remaining, retryable.size))
        }
    }
    DevStack.entries.forEachIndexed { index, stack ->
        val label = stack.localizedLabel()
        val row = completed[stack]
        val installed = stack in state.installedDevStacks || stack == DevStack.WEB
        val removing = state.devStackInstalling == stack && state.devStackRemoving
        val status = row?.status?.takeUnless { it == DevStackInstallStatus.INSTALLED && !installed }
        val failed = status == DevStackInstallStatus.FAILED || status == DevStackInstallStatus.INTERRUPTED
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(label, fontWeight = FontWeight.SemiBold)
                    Text(stack.localizedInstallsSummary(), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when {
                    removing -> Text(stringResource(R.string.tools_removing))
                    stack == DevStack.WEB -> Text(stringResource(R.string.tools_included))
                    installed -> TextButton(enabled = !busy, onClick = { onRemove(stack) }) {
                        Text(stringResource(R.string.action_remove), color = MaterialTheme.colorScheme.error)
                    }
                    else -> Checkbox(
                        checked = stack in selected,
                        onCheckedChange = { checked ->
                            selection = ArrayList(if (checked) selection + stack.name else selection.filterNot { it == stack.name })
                        },
                        enabled = !busy,
                        modifier = Modifier.semantics { contentDescription = label },
                    )
                }
            }
            if (removing || status == DevStackInstallStatus.INSTALLING) {
                val progress = row?.progress?.takeUnless { removing }
                if (progress == null || progress.indeterminate) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(
                        progress = { progress.fraction.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    state.devStackMessage.orEmpty().ifBlank { stringResource(R.string.dev_install_running) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!removing) state.devStackBytes?.let { (downloaded, total) ->
                    Text(stringResource(R.string.st_transfer_progress, formatTransferMb(downloaded), formatTransferMb(total)),
                        style = MaterialTheme.typography.bodySmall)
                    state.devStackBytesPerSecond?.takeIf { it > 0L }?.let { speed ->
                        Text(stringResource(R.string.st_transfer_speed_eta, formatTransferSpeed(speed), formatTransferEta(downloaded, total, speed)),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else if (status != null) {
                val label = when (status) {
                    DevStackInstallStatus.QUEUED -> R.string.dev_install_queued
                    DevStackInstallStatus.INSTALLING -> R.string.dev_install_running
                    DevStackInstallStatus.INSTALLED -> R.string.dev_install_done
                    DevStackInstallStatus.FAILED -> R.string.dev_install_failed
                    DevStackInstallStatus.INTERRUPTED -> R.string.dev_install_interrupted
                }
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                row?.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        }
        if (index != DevStack.entries.lastIndex) HorizontalDivider()
    }
    if (!busy && !state.devStackMessage.isNullOrBlank()) {
        Text(state.devStackMessage, style = MaterialTheme.typography.bodySmall)
    }
}

private fun formatTransferMb(bytes: Long): String = "%.1f MB".format(bytes.coerceAtLeast(0L) / 1_048_576.0)

private fun formatTransferSpeed(bytesPerSecond: Long): String = when {
    bytesPerSecond >= 1_048_576L -> "%.1f MB/s".format(bytesPerSecond / 1_048_576.0)
    else -> "%.0f KB/s".format(bytesPerSecond / 1_024.0)
}

private fun formatTransferEta(downloaded: Long, total: Long, bytesPerSecond: Long): String {
    val seconds = ((total - downloaded).coerceAtLeast(0L) / bytesPerSecond.coerceAtLeast(1L)).coerceAtLeast(1L)
    return if (seconds >= 60L) "${seconds / 60}m ${seconds % 60}s" else "${seconds}s"
}
