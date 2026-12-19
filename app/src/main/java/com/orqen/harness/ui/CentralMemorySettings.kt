package com.orqen.harness.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.data.*
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CentralMemorySettings() {
    val context = LocalContext.current
    val store = remember(context.applicationContext) { CentralMemoryStore(File(context.noBackupFilesDir, "central-memory/notes.json")) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var busy by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf(emptyList<MemoryNote>()) }
    var result by remember { mutableStateOf<MemoryMerge?>(null) }
    var message by remember { mutableStateOf<Int?>(null) }
    var showNotes by remember { mutableStateOf(false) }
    var browserCategory by remember { mutableStateOf<MemoryKind?>(null) }
    var editing by remember { mutableStateOf(false) }
    var existing by remember { mutableStateOf<MemoryNote?>(null) }
    var addKind by remember { mutableStateOf(MemoryKind.FIX) }
    var pendingDelete by remember { mutableStateOf<MemoryNote?>(null) }

    suspend fun reload() { notes = withContext(Dispatchers.IO) { store.list() } }
    fun operate(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        result = null
        message = null
        scope.launch {
            try { block(); reload() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { message = R.string.central_memory_io_error }
            finally { busy = false }
        }
    }
    LaunchedEffect(store) {
        try { reload() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { message = R.string.central_memory_io_error }
        finally { busy = false }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) operate {
            result = withContext(Dispatchers.IO) {
                store.importFiles(uris.map { uri -> { requireNotNull(context.contentResolver.openInputStream(uri)) } })
            }
            browserCategory = null
            showNotes = true
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) operate {
            withContext(Dispatchers.IO) {
                val dump = store.export()
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(dump) }
            }
            message = R.string.central_memory_exported
        }
    }
    var captureEnabled by remember(context) { mutableStateOf(com.orqen.harness.data.AutomaticMemory.enabled(context)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.central_memory_privacy), style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(stringResource(R.string.memory_auto_setting), modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall)
            androidx.compose.material3.Switch(checked = captureEnabled, onCheckedChange = {
                com.orqen.harness.data.AutomaticMemory.setEnabled(context, it)
                captureEnabled = it
            })
        }
        Text(stringResource(R.string.memory_auto_description), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.memory_local_commands), style = MaterialTheme.typography.bodySmall)
        MemoryDrawerHub(notes, enabled = !busy) { selected ->
            browserCategory = selected
            showNotes = true
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { browserCategory = null; showNotes = true }, enabled = !busy) { Text(stringResource(R.string.central_memory_view)) }
            OutlinedButton(onClick = { existing = null; addKind = MemoryKind.FIX; editing = true }, enabled = !busy) { Text(stringResource(R.string.central_memory_add)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, enabled = !busy) { Text(stringResource(R.string.central_memory_import)) }
            TextButton(onClick = { exporter.launch("Orqen-central-memory.json") }, enabled = !busy) { Text(stringResource(R.string.central_memory_export)) }
        }
        message?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
        result?.let { Text(stringResource(R.string.central_memory_merge, it.added, it.duplicates, it.rejected), style = MaterialTheme.typography.bodySmall) }
    }
    if (showNotes) {
        var query by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(browserCategory) }
        var aiOnly by remember { mutableStateOf(false) }
        var expandedKey by remember { mutableStateOf<String?>(null) }
        val filtered = remember(query, notes, category, aiOnly) {
            CentralMemoryRecall.search(notes, query, category).filter {
                !aiOnly || it.origin == MemoryOrigin.AI
            }
        }
        AlertDialog(
            onDismissRequest = { showNotes = false },
            title = {
                Text(stringResource(category?.let(::memoryKindLabel) ?: R.string.central_memory_title))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    result?.let { Text(stringResource(R.string.central_memory_merge, it.added, it.duplicates, it.rejected)) }
                    OutlinedTextField(
                        query, { query = it.take(96); expandedKey = null }, modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.central_memory_search)) }, singleLine = true,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MemoryCategoryPicker(category, onChange = { category = it; expandedKey = null }, includeAll = true)
                        if (query.isNotBlank() || category != null || aiOnly) {
                            TextButton(onClick = { query = ""; category = null; aiOnly = false; expandedKey = null }) {
                                Text(stringResource(R.string.memory_clear_filters))
                            }
                        }
                    }
                    Row {
                        Text(stringResource(R.string.central_memory_filter_ai), modifier = Modifier.weight(1f))
                        Switch(checked = aiOnly, onCheckedChange = { aiOnly = it; expandedKey = null })
                    }
                    if (filtered.isEmpty()) {
                        val emptyMessage = when {
                            query.isNotBlank() || aiOnly -> R.string.central_memory_empty
                            category != null -> R.string.memory_drawer_empty
                            else -> R.string.memory_no_notes_yet
                        }
                        Text(stringResource(emptyMessage))
                        if (query.isBlank() && !aiOnly && category != null) {
                            TextButton(
                                onClick = { existing = null; addKind = category ?: MemoryKind.FIX; editing = true },
                                enabled = !busy,
                            ) { Text(stringResource(R.string.central_memory_add)) }
                        }
                    } else {
                        Text(stringResource(R.string.memory_result_count, filtered.size), style = MaterialTheme.typography.labelMedium)
                    }
                    LazyColumn(Modifier.heightIn(max = 290.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = MemoryNote::key) { note ->
                            val expanded = expandedKey == note.key
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Column {
                                    Row(
                                        Modifier.fillMaxWidth().clickable {
                                            expandedKey = if (expanded) null else note.key
                                        }.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(note.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Text(stringResource(memoryKindLabel(note.kind)), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                                        }
                                        Icon(
                                            if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                            contentDescription = stringResource(if (expanded) R.string.memory_hide_note else R.string.memory_view_note),
                                        )
                                    }
                                    if (expanded) Column(
                                        Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (note.reviewRequired) Text(
                                            stringResource(R.string.central_memory_needs_review),
                                            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall,
                                        )
                                        MemoryNoteContent(note)
                                        Text(stringResource(when (note.origin) {
                                            MemoryOrigin.USER -> R.string.central_memory_origin_user
                                            MemoryOrigin.AI -> R.string.central_memory_origin_ai
                                            MemoryOrigin.IMPORTED -> R.string.central_memory_origin_imported
                                        }) + if (note.savedAtMillis > 0L) " · " +
                                            android.text.format.DateFormat.getMediumDateFormat(context).format(java.util.Date(note.savedAtMillis)) else "",
                                            style = MaterialTheme.typography.labelSmall)
                                        Row {
                                            Text(stringResource(R.string.central_memory_ai_reuse), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                            Switch(checked = note.allowAi && !note.reviewRequired,
                                                onCheckedChange = { allowed -> operate { withContext(Dispatchers.IO) { store.setAiReuse(note.key, allowed) } } },
                                                enabled = !busy && !note.reviewRequired)
                                        }
                                        Text(note.reference, style = MaterialTheme.typography.labelSmall)
                                        TextButton(onClick = { clipboard.setText(AnnotatedString(note.reference)) }) {
                                            Text(stringResource(R.string.memory_copy_reference))
                                        }
                                        Row {
                                            if (!note.reviewRequired) TextButton(onClick = { existing = note; editing = true }, enabled = !busy) {
                                                Text(stringResource(R.string.central_memory_edit))
                                            }
                                            if (note.reviewRequired) TextButton(onClick = { operate { withContext(Dispatchers.IO) { store.review(note.key) } } }, enabled = !busy) {
                                                Text(stringResource(R.string.central_memory_reviewed))
                                            }
                                            TextButton(onClick = { pendingDelete = note }, enabled = !busy) {
                                                Text(stringResource(R.string.action_remove), color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNotes = false }) { Text(stringResource(R.string.action_close)) } },
        )
    }
    if (editing) {
        var title by remember(existing?.key) { mutableStateOf(existing?.title.orEmpty()) }
        var details by remember(existing?.key) { mutableStateOf(existing?.details.orEmpty()) }
        var kind by remember(existing?.key) { mutableStateOf(existing?.kind ?: addKind) }
        val note = MemoryNote(kind, title, details)
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(if (existing == null) R.string.central_memory_add else R.string.central_memory_edit)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemoryCategoryPicker(kind, onChange = { it?.let { kind = it } }, includeAll = false)
                    OutlinedTextField(title, { title = it.take(CentralMemoryPolicy.MAX_TITLE) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.central_memory_note_title)) })
                    OutlinedTextField(details, { details = it.take(CentralMemoryPolicy.MAX_DETAIL) }, modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 5, label = { Text(stringResource(R.string.central_memory_note_detail)) })
                    Text(stringResource(R.string.central_memory_note_safety), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = {
                val key = existing?.key
                operate { result = withContext(Dispatchers.IO) { if (key == null) store.save(note) else store.replace(key, note) } }
                editing = false
            }, enabled = !busy && CentralMemoryPolicy.clean(note) != null) { Text(stringResource(R.string.action_save)) } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    pendingDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.central_memory_remove)) },
            text = { Text(note.title) },
            confirmButton = { TextButton(onClick = {
                operate { withContext(Dispatchers.IO) { store.delete(note.key) } }
                pendingDelete = null
            }, enabled = !busy) { Text(stringResource(R.string.action_remove)) } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}


@Composable
private fun MemoryCategoryPicker(selected: MemoryKind?, onChange: (MemoryKind?) -> Unit, includeAll: Boolean) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) {
            Text(stringResource(selected?.let(::memoryKindLabel) ?: R.string.central_memory_all_categories))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (includeAll) DropdownMenuItem(text = { Text(stringResource(R.string.central_memory_all_categories)) }, onClick = { open = false; onChange(null) })
            MemoryKind.entries.forEach { kind ->
                DropdownMenuItem(text = { Text(stringResource(memoryKindLabel(kind))) }, onClick = { open = false; onChange(kind) })
            }
        }
    }
}

@Composable
private fun MemoryDrawerHub(notes: List<MemoryNote>, enabled: Boolean, onOpen: (MemoryKind?) -> Unit) {
    val counts = remember(notes) { notes.groupingBy(MemoryNote::kind).eachCount() }
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val shape = RoundedCornerShape(12.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = { onOpen(null) }, enabled = enabled, shape = shape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(26.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.memory_drawer_hub_title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.central_memory_count, notes.size), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        MemoryKind.entries.chunked(2).forEach { rowKinds ->
            // Drawn branches are decorative. The accessible clickable targets are the drawers.
            Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                val mid = size.width / 2
                val bend = size.height / 2
                drawLine(lineColor, Offset(mid, 0f), Offset(mid, bend), strokeWidth = 1.5.dp.toPx())
                rowKinds.indices.forEach { index ->
                    val x = if (rowKinds.size == 1) mid else size.width * if (index == 0) .25f else .75f
                    drawLine(lineColor, Offset(mid, bend), Offset(x, bend), strokeWidth = 1.5.dp.toPx())
                    drawLine(lineColor, Offset(x, bend), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowKinds.forEach { kind ->
                    Surface(
                        onClick = { onOpen(kind) }, enabled = enabled, shape = shape,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Row(
                            Modifier.heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(memoryKindIcon(kind), contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(memoryKindLabel(kind)), style = MaterialTheme.typography.labelLarge)
                                Text(stringResource(R.string.memory_drawer_count, counts[kind] ?: 0), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        Text(
            stringResource(when {
                !enabled && notes.isEmpty() -> R.string.memory_drawer_loading
                notes.isEmpty() -> R.string.memory_drawer_hub_empty
                else -> R.string.memory_drawer_hub_hint
            }),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun memoryKindIcon(kind: MemoryKind) = when (kind) {
    MemoryKind.FIX -> Icons.Default.Build
    MemoryKind.PREFERENCE -> Icons.Default.Star
    MemoryKind.KNOWLEDGE -> Icons.Default.Description
    MemoryKind.DECISION -> Icons.Default.CheckCircle
    MemoryKind.FEELING -> Icons.Default.Favorite
    MemoryKind.EXPERIENCE -> Icons.Default.History
    MemoryKind.OTHER -> Icons.Default.Folder
}

@Composable
private fun MemoryNoteContent(note: MemoryNote) {
    val analysis = note.analysis
    if (analysis == null) {
        if (note.signature != null && !note.reviewRequired) {
            Text(stringResource(R.string.central_memory_verified), style = MaterialTheme.typography.labelSmall)
        }
        Text(note.details, style = MaterialTheme.typography.bodySmall)
        return
    }
    if (listOf(analysis.situation, analysis.action, analysis.outcome).all(String::isBlank)) {
        Text(note.details, style = MaterialTheme.typography.bodySmall)
    }
    NoteAnalysisField(R.string.memory_analysis_situation, analysis.situation)
    NoteAnalysisField(R.string.memory_analysis_action, analysis.action)
    NoteAnalysisField(R.string.memory_analysis_outcome, analysis.outcome)
    val verification = when (analysis.verification) {
        MemoryVerification.REPORTED -> R.string.memory_analysis_reported
        MemoryVerification.CONFIRMED_DECISION -> R.string.memory_analysis_confirmed
        MemoryVerification.VERIFIED_CHECK -> R.string.memory_analysis_verified
    }
    Text(stringResource(verification), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun NoteAnalysisField(label: Int, value: String) {
    if (value.isBlank()) return
    Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
    Text(value, style = MaterialTheme.typography.bodySmall)
}

private fun memoryKindLabel(kind: MemoryKind): Int = when (kind) {
    MemoryKind.FIX -> R.string.central_memory_fix
    MemoryKind.PREFERENCE -> R.string.central_memory_preference
    MemoryKind.KNOWLEDGE -> R.string.central_memory_knowledge
    MemoryKind.DECISION -> R.string.central_memory_decision
    MemoryKind.FEELING -> R.string.central_memory_feeling
    MemoryKind.EXPERIENCE -> R.string.central_memory_experience
    MemoryKind.OTHER -> R.string.central_memory_other
}
