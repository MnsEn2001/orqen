package com.orqen.harness.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orqen.harness.R
import com.orqen.harness.voice.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlobalAssistantScreen(
    conversation: GlobalAssistantConversation,
    onCompanion: () -> Unit,
    onSettings: () -> Unit,
    onCall: () -> Unit,
    modelSettings: ComposerModelSettings? = null,
    providerPicker: ProjectProviderPicker? = null,
) {
    Scaffold(
        // The root navigation scaffold already reserves max(navigation, IME) at
        // layout time. Do not put another IME consumer around the chat screen.
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DashboardBrand()
                        Column {
                            Text(stringResource(R.string.orqen_assistant_title), fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(providerPicker?.selectedLabel ?: stringResource(R.string.dashboard_global_chat),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onCompanion) {
                        Icon(Icons.Default.Assignment, stringResource(R.string.dashboard_goals))
                    }
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, stringResource(R.string.tab_settings)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            GlobalAssistantTranscript(conversation, Modifier.weight(1f).fillMaxWidth())
            GlobalAssistantComposer(conversation, modelSettings, providerPicker, onCall)
        }
    }
}

private const val GLOBAL_ASSISTANT_BUSY_KEY = "assistant-busy"

@Composable
private fun GlobalAssistantTranscript(conversation: GlobalAssistantConversation, modifier: Modifier) {
    val context = LocalContext.current.applicationContext
    val busy by conversation.busy.collectAsStateWithLifecycle(initialValue = conversation.state.value.busy)
    val revision by VoiceCallHistory.revision.collectAsStateWithLifecycle()
    val transcriptRows by produceState<List<AssistantTranscriptRow>?>(null, context, revision, busy) {
        val saved = VoiceCallHistory.read(context, GLOBAL_TEXT).firstOrNull()
        value = withContext(Dispatchers.Default) { saved?.let(::transcriptTimeline)?.asReversed().orEmpty() }
    }
    val rows = transcriptRows.orEmpty()
    val list = rememberLazyListState()
    val tolerance = with(LocalDensity.current) { 16.dp.roundToPx() }
    var previousTail by rememberSaveable { mutableStateOf<String?>(null) }
    val newest = if (busy) GLOBAL_ASSISTANT_BUSY_KEY else rows.firstOrNull()?.key
    LaunchedEffect(newest, transcriptRows != null) {
        if (transcriptRows == null) return@LaunchedEffect
        val firstIndex = list.firstVisibleItemIndex
        val firstKey = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == firstIndex }?.key
        if (shouldFollowGlobalChatTail(previousTail, newest, firstKey, list.firstVisibleItemScrollOffset,
                tolerance, list.isScrollInProgress)) {
            list.scrollToItem(0)
        }
        previousTail = newest
    }
    // Index 0 stays just above the composer when the viewport shrinks. Opening
    // the keyboard doesn't issue a scroll or rerun transcript preparation.
    LazyColumn(
        modifier = modifier.testTag("global-assistant-transcript"),
        state = list,
        reverseLayout = true,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Top),
    ) {
        if (busy) item(key = GLOBAL_ASSISTANT_BUSY_KEY) {
            Column {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.dashboard_chat_running), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        }
        assistantTranscriptRows(rows, GLOBAL_TEXT.key, live = busy, projectChatStyle = true)
        if (rows.isEmpty() && !busy) item(key = "assistant-welcome") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.dashboard_greeting), style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.orqen_assistant_help), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                // Suggestions populate a draft; they never dispatch or authorize a tool.
                listOf(R.string.dashboard_prompt_projects, R.string.dashboard_prompt_schedule, R.string.dashboard_prompt_memory)
                    .forEach { id ->
                        val prompt = stringResource(id)
                        OutlinedButton(onClick = { conversation.edit(prompt) }, modifier = Modifier.fillMaxWidth()) {
                            Text(prompt)
                        }
                    }
            }
        }
    }
}

/** Shared, real composer for the Home and Chat tabs. Home submits once, then opens the transcript. */
@Composable
internal fun GlobalAssistantComposer(
    conversation: GlobalAssistantConversation,
    modelSettings: ComposerModelSettings?,
    providerPicker: ProjectProviderPicker?,
    onCall: () -> Unit,
    onSent: () -> Unit = {},
) {
    val state by conversation.state.collectAsStateWithLifecycle()
    val thai = LocalContext.current.resources.configuration.locales[0].language == "th"
    var attachmentMenu by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(conversation::attach)
    }
    Column(Modifier.fillMaxWidth()) {
        state.file?.let { document ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(document.name, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = conversation::removeAttachment, enabled = !state.busy) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        }
        val enabled = !state.busy && state.text.isNotBlank()
        CompactComposerFrame(enabled, Modifier.padding(horizontal = 12.dp, vertical = 8.dp).testTag("global-assistant-composer")) {
            CompactComposerInput(state.text, conversation::edit, stringResource(R.string.orqen_assistant_message))
            CompactComposerActions {
                Box {
                    CompactComposerIcon(Icons.Default.Add, stringResource(R.string.chat_tools_menu),
                        MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant,
                        enabled = !state.busy, onClick = { attachmentMenu = true })
                    DropdownMenu(attachmentMenu, onDismissRequest = { attachmentMenu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.orqen_assistant_choose_file)) },
                            leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                            onClick = {
                                attachmentMenu = false
                                picker.launch(arrayOf("text/*", "application/json"))
                            })
                    }
                }
                AssistantAccessButton(GLOBAL_TEXT, GlobalAssistantConversation.TURN_ID, compact = true, showReview = false)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    ComposerModelControl(modelSettings?.let { it.copy(locked = it.locked || state.busy) },
                        "", providerPicker?.selectedLabel ?: stringResource(R.string.orqen_assistant_title),
                        providerPicker?.copy(locked = providerPicker.locked || state.busy))
                }
                CompactComposerIcon(Icons.Default.Call, stringResource(R.string.workspace_tools_global_call),
                    MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onCall)
                if (state.busy) CompactComposerIcon(Icons.Default.Stop, stringResource(R.string.ws_stop_ai_task),
                    MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError, onClick = conversation::stop)
                else CompactComposerIcon(Icons.Default.ArrowUpward, stringResource(R.string.chat_send),
                    if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    enabled = enabled, onClick = { if (conversation.send(thai)) onSent() })
            }
        }
    }
}
