package com.orqen.harness.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.model.Project
import com.orqen.harness.runtime.ParallelProjectWork
import com.orqen.harness.runtime.ProjectFileRecovery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

@Composable
internal fun ProjectFileRecoveryDialog(project: Project, busy: Boolean, onRestored: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var store by remember(project.id, project.rootPath) { mutableStateOf<ProjectFileRecovery?>(null) }
    var files by remember { mutableStateOf<List<ProjectFileRecovery.Entry>?>(null) }
    var working by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(project.id, project.rootPath) {
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val workspaces = File(context.filesDir, "workspaces").canonicalFile.toPath()
                val base = workspaces.resolve(project.id)
                require(!Files.isSymbolicLink(base) && base.toRealPath().parent == workspaces)
                val root = base.resolve(project.rootPath.trim().trim('/')).toRealPath()
                require(root.startsWith(base))
                ProjectFileRecovery.forProject(context.noBackupFilesDir, project.id, root)
            }.getOrNull()
        }
        store = opened
        files = withContext(Dispatchers.IO) { runCatching { opened?.entries().orEmpty() }.getOrDefault(emptyList()) }
    }
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(stringResource(R.string.project_recovery_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(stringResource(R.string.project_recovery_desc))
                if (files?.isEmpty() == true) Text(stringResource(R.string.project_recovery_empty))
                notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                LazyColumn(Modifier.heightIn(max = 330.dp)) {
                    items(files.orEmpty(), key = { it.id }) { entry ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(entry.path, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            TextButton(enabled = !working && !busy, onClick = {
                                if (working || busy || ParallelProjectWork.owns(project.id)) return@TextButton
                                working = true
                                scope.launch {
                                    try {
                                        val restored = withContext(Dispatchers.IO) { store?.restore(entry.id) }
                                        files = withContext(Dispatchers.IO) { runCatching { store?.entries().orEmpty() }.getOrDefault(emptyList()) }
                                        notice = if (restored == null) context.getString(R.string.project_recovery_failed)
                                            else context.getString(R.string.project_recovery_restored, restored)
                                        if (restored != null) onRestored()
                                    } finally { working = false }
                                }
                            }) { Text(stringResource(R.string.project_recovery_restore)) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = !working, onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
