package com.orqen.harness.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.model.WorkspaceEntry
import com.orqen.harness.runtime.WorkspaceTransfer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal typealias WorkspaceFolderLoader = suspend (String, String, String) -> List<WorkspaceEntry>?
internal typealias WorkspaceTransferHandler =
    suspend (String, String, Set<String>, String, WorkspaceTransfer.Mode, Boolean) -> WorkspaceTransferOutcome
internal typealias WorkspaceDeleteHandler = suspend (String, String, Set<String>) -> Boolean
internal enum class WorkspaceTransferOutcome { DONE, FAILED, MERGE_REQUIRED }

internal data class FilesTransferAccess(
    val projectId: String,
    val rootPath: String,
    val enabled: Boolean,
    val listFolders: WorkspaceFolderLoader,
    val transfer: WorkspaceTransferHandler,
    val deleteSelection: WorkspaceDeleteHandler,
)

@Composable
internal fun WorkspaceTransferPicker(
    access: FilesTransferAccess,
    mode: WorkspaceTransfer.Mode,
    paths: Set<String>,
    onBusy: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onComplete: () -> Unit,
) {
    var folder by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var loadedPath by remember { mutableStateOf<String?>(null) }
    var children by remember { mutableStateOf<List<WorkspaceEntry>?>(null) }
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var mergeReview by remember { mutableStateOf(false) }
    LaunchedEffect(folder, reload) {
        loading = true
        loadedPath = null
        children = try {
            access.listFolders(access.projectId, access.rootPath, folder)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        loadedPath = folder
        loading = false
    }
    val selectedFolder = folder
    val allAlreadyHere = paths.all { it.substringBeforeLast('/', "") == selectedFolder }
    val someAlreadyHere = paths.any { it.substringBeforeLast('/', "") == selectedFolder }
    val action = stringResource(if (mode == WorkspaceTransfer.Mode.MOVE) R.string.fm_transfer_move else R.string.fm_transfer_copy)
    fun transfer(approved: Boolean) {
        if (running || !access.enabled) return
        mergeReview = false
        running = true
        onBusy(true)
        scope.launch {
            try {
                when (access.transfer(access.projectId, access.rootPath, paths, selectedFolder, mode, approved)) {
                    WorkspaceTransferOutcome.DONE -> onComplete()
                    WorkspaceTransferOutcome.MERGE_REQUIRED -> mergeReview = true
                    WorkspaceTransferOutcome.FAILED -> Unit
                }
            } finally {
                running = false
                onBusy(false)
            }
        }
    }
    if (mergeReview) {
        AlertDialog(
            onDismissRequest = { mergeReview = false },
            title = { Text(stringResource(R.string.fm_transfer_merge_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(selectedFolder.ifEmpty { stringResource(R.string.fm_transfer_root) }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.fm_transfer_merge_explain))
                    if (mode == WorkspaceTransfer.Mode.MOVE) Text(stringResource(R.string.fm_transfer_merge_move_hint))
                }
            },
            confirmButton = {
                Button(enabled = access.enabled, onClick = { transfer(true) }) {
                    Text(stringResource(R.string.fm_transfer_merge_confirm))
                }
            },
            dismissButton = { TextButton(onClick = { mergeReview = false }) { Text(stringResource(R.string.cancel)) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text(stringResource(R.string.fm_transfer_pick_title, action)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.fm_transfer_selected, paths.size), style = MaterialTheme.typography.labelLarge)
                Text(
                    selectedFolder.ifEmpty { stringResource(R.string.fm_transfer_root) },
                    style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                if (selectedFolder.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { folder = selectedFolder.substringBeforeLast('/', "") }, enabled = !running) {
                            Text(stringResource(R.string.fm_transfer_up))
                        }
                        if ('/' in selectedFolder) TextButton(onClick = { folder = "" }, enabled = !running) {
                            Text(stringResource(R.string.fm_transfer_go_root))
                        }
                    }
                }
                HorizontalDivider()
                when {
                    running || loading || loadedPath != folder -> LinearProgressIndicator(Modifier.fillMaxWidth())
                    children == null -> {
                        Text(stringResource(R.string.fm_transfer_unavailable))
                        TextButton(onClick = { reload++ }) { Text(stringResource(R.string.ws_refresh_files)) }
                    }
                    else -> {
                        val available = children.orEmpty().filter { row ->
                            paths.none { WorkspaceTransfer.contains(it, row.path) }
                        }
                        if (available.isEmpty()) {
                            Text(stringResource(R.string.fm_transfer_no_folders), style = MaterialTheme.typography.bodySmall)
                        } else {
                            LazyColumn(Modifier.heightIn(max = 208.dp)) {
                                items(available, key = { it.path }) { item ->
                                    TextButton(
                                        onClick = { folder = item.path },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Default.Folder, null, Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(item.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        if (someAlreadyHere) Text(
                            stringResource(if (allAlreadyHere) R.string.fm_transfer_same_folder else R.string.fm_transfer_skip_here),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Text(stringResource(R.string.fm_transfer_conflict_ask), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = access.enabled && !running && !loading && loadedPath == selectedFolder && children != null && !allAlreadyHere,
                onClick = { transfer(false) },
            ) { Text(stringResource(R.string.fm_transfer_here, action)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !running) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
internal fun WorkspaceBulkDeleteDialog(
    access: FilesTransferAccess,
    paths: Set<String>,
    onBusy: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onComplete: () -> Unit,
) {
    var running by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!running) onDismiss() },
        title = { Text(stringResource(R.string.fm_transfer_delete_title, paths.size)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.fm_transfer_delete_warning))
                LazyColumn(Modifier.heightIn(max = 165.dp)) {
                    items(paths.sorted(), key = { it }) { path ->
                        Text(path, modifier = Modifier.padding(vertical = 4.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !running) { Text(stringResource(R.string.cancel)) } },
        confirmButton = {
            Button(
                onClick = {
                    running = true
                    onBusy(true)
                    scope.launch {
                        try {
                            if (access.deleteSelection(access.projectId, access.rootPath, paths)) onComplete()
                        } finally {
                            running = false
                            onBusy(false)
                        }
                    }
                },
                enabled = access.enabled && !running && paths.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError),
            ) { Text(stringResource(R.string.fm_transfer_delete_confirm)) }
        },
    )
}
