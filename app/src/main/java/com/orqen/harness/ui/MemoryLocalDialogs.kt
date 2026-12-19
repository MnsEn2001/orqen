package com.orqen.harness.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.data.CentralMemoryPolicy
import com.orqen.harness.data.CentralMemoryStore
import com.orqen.harness.data.MemoryKind
import com.orqen.harness.data.MemoryNote
import com.orqen.harness.data.MemoryOrigin
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MemoryMatchesDialog(matches: List<Pair<String, String>>, dismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.central_memory_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.memory_local_results))
                if (matches.isEmpty()) Text(stringResource(R.string.central_memory_empty))
                LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(matches) { (title, detail) ->
                        Column {
                            Text(title, style = MaterialTheme.typography.titleSmall)
                            Text(detail, style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { clipboard.setText(AnnotatedString(detail)) }) {
                                Text(stringResource(R.string.message_menu_copy))
                            }
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_close)) } })
}

@Composable
internal fun SaveMemoryMessageDialog(message: String, fromAi: Boolean, dismiss: () -> Unit) {
    val context = LocalContext.current
    val coroutine = rememberCoroutineScope()
    var title by remember(message) { mutableStateOf(message.trim().lineSequence().first().take(CentralMemoryPolicy.MAX_TITLE)) }
    var detail by remember(message) { mutableStateOf(message.trim().take(CentralMemoryPolicy.MAX_DETAIL)) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val note = CentralMemoryPolicy.clean(MemoryNote(MemoryKind.OTHER, title, detail,
        origin = if (fromAi) MemoryOrigin.AI else MemoryOrigin.USER))
    AlertDialog(onDismissRequest = { if (!busy) dismiss() },
        title = { Text(stringResource(R.string.memory_manual_excerpt)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(CentralMemoryPolicy.MAX_TITLE); failed = false },
                    label = { Text(stringResource(R.string.central_memory_note_title)) }, singleLine = true)
                OutlinedTextField(detail, { detail = it.take(CentralMemoryPolicy.MAX_DETAIL); failed = false },
                    label = { Text(stringResource(R.string.central_memory_note_detail)) }, minLines = 3, maxLines = 5)
                Text(stringResource(if (failed || note == null) R.string.memory_local_rejected else R.string.memory_manual_private))
            }
        },
        confirmButton = { TextButton(enabled = !busy && note != null, onClick = {
            val ready = note ?: return@TextButton
            busy = true
            coroutine.launch {
                val result = withContext(Dispatchers.IO) { runCatching {
                    CentralMemoryStore(File(context.noBackupFilesDir, "central-memory/notes.json")).save(ready)
                }.getOrNull() }
                busy = false
                if (result != null && result.added + result.duplicates > 0) dismiss() else failed = true
            }
        }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = dismiss, enabled = !busy) { Text(stringResource(R.string.action_cancel)) } })
}
