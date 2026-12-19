package com.orqen.harness.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.text.font.FontWeight
import com.orqen.harness.R
import com.orqen.harness.voice.*
import kotlinx.coroutines.*
import java.util.Locale

private suspend fun readGrantedAssistantText(context: Context, uri: Uri): GrantedAssistantText? = withContext(Dispatchers.IO) {
    runCatching {
        require(uri.scheme == "content")
        val resolver = context.contentResolver
        val type = resolver.getType(uri).orEmpty()
        require(type.startsWith("text/") || type == "application/json")
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.take(120).orEmpty().ifBlank { "Document" }
        val chars = CharArray(65_536)
        val copy = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
            var size = 0
            while (size < chars.size) {
                val n = reader.read(chars, size, chars.size - size)
                if (n <= 0) break
                size += n
            }
            String(chars, 0, size)
        } ?: return@runCatching null
        GrantedAssistantText(name, copy.lineSequence().take(3000).toList())
    }.getOrNull()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlobalAssistantScreen(
    host: VoiceProjectRoute,
    onClose: () -> Unit,
    beginCall: Boolean = false,
    onCallShortcutHandled: () -> Unit = {},
    modelSettings: ComposerModelSettings? = null,
    callModelSettings: ComposerModelSettings? = null,
    providerPicker: ProjectProviderPicker? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val thai = Locale.getDefault().language == "th"
    var draft by rememberSaveable { mutableStateOf("") }
    var turn by remember { mutableStateOf<Job?>(null) }
    val busy = turn != null
    var file by remember { mutableStateOf(GlobalDocumentAccess.selected) }
    val saved = remember { VoiceCallStart("typed", GLOBAL_TEXT, if (thai) "th-TH" else "en-US") }
    val revision by VoiceCallHistory.revision.collectAsState()
    val transcript by produceState<SavedVoiceCall?>(null, revision) {
        value = VoiceCallHistory.read(context, GLOBAL_TEXT).firstOrNull()
    }
    val rows = transcript?.lines.orEmpty()
    var attachmentMenu by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val loaded = readGrantedAssistantText(context, uri)
            file = loaded
            GlobalDocumentAccess.selected = loaded
        }
    }
    val list = rememberLazyListState()
    val transcriptRows = remember(transcript) { transcript?.let(::transcriptTimeline).orEmpty() }
    LaunchedEffect(transcriptRows.size) { if (transcriptRows.isNotEmpty()) list.scrollToItem(transcriptRows.lastIndex) }

    fun send() {
        val text = draft.trim().take(3500)
        if (busy || text.isEmpty()) return
        val history = rows.takeLast(36)
        draft = ""
        val job = scope.launch(start = CoroutineStart.LAZY) {
            AssistantTypedTurns.running = true
            VoiceCallHistory.record(context, saved, true, text)
            try {
                val reply = globalAssistantLocalReply(context, GLOBAL_TEXT, host, text, thai)
                    ?: host.target(GLOBAL_TEXT, text)?.let { target ->
                        runAssistantTurn(context, saved, target, host, history, text)
                    } ?: context.getString(R.string.call_provider_failed)
                VoiceCallHistory.record(context, saved, false, reply)
            } finally {
                turn = null
                AssistantTypedTurns.running = false
            }
        }
        turn = job
        job.start()
    }

    BackHandler(onBack = onClose)
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.call_back_to_chat))
                    }
                },
                title = {
                    Column {
                        Text(stringResource(R.string.orqen_assistant_title), fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.orqen_assistant_scope), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                },
                actions = {
                    AssistantAccessButton(GLOBAL_TEXT, saved.id, compact = true)
                    Spacer(Modifier.width(8.dp))
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list,
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (transcriptRows.isEmpty() && !busy) item(key = "assistant-welcome") {
                    Text(stringResource(R.string.orqen_assistant_help), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                assistantTranscriptRows(transcriptRows, GLOBAL_TEXT.key, live = busy, projectChatStyle = true)
                if (busy) item(key = "assistant-busy") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }
            file?.let { document ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(document.name, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = { file = null; GlobalDocumentAccess.selected = null }) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
            val enabled = !busy && draft.isNotBlank()
            CompactComposerFrame(enabled, Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
                CompactComposerInput(draft, { draft = it }, stringResource(R.string.orqen_assistant_message))
                CompactComposerActions {
                    Box {
                        CompactComposerIcon(Icons.Default.Add, stringResource(R.string.chat_tools_menu),
                            MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { attachmentMenu = true })
                        DropdownMenu(attachmentMenu, onDismissRequest = { attachmentMenu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.orqen_assistant_choose_file)) },
                                leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                                onClick = {
                                    attachmentMenu = false
                                    picker.launch(arrayOf("text/*", "application/json"))
                                })
                        }
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        ComposerModelControl(modelSettings?.let { it.copy(locked = it.locked || busy) },
                            "", providerPicker?.selectedLabel ?: stringResource(R.string.orqen_assistant_title),
                            providerPicker?.copy(locked = providerPicker.locked || busy))
                    }
                    ChatCallButton(GLOBAL_CALL.key, initiallyOpen = beginCall, onShortcutHandled = onCallShortcutHandled,
                        modelSettings = callModelSettings, providerPicker = providerPicker)
                    if (busy) CompactComposerIcon(Icons.Default.Stop, stringResource(R.string.ws_stop_ai_task),
                        MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError,
                        onClick = { turn?.cancel() })
                    else CompactComposerIcon(Icons.Default.ArrowUpward, stringResource(R.string.chat_send),
                        if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        enabled = enabled, onClick = ::send)
                }
            }
        }
    }
}
