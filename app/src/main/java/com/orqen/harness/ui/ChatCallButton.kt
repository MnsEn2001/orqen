package com.orqen.harness.ui

import android.Manifest
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.os.SystemClock
import android.text.format.DateFormat
import java.util.Date
import kotlinx.coroutines.delay
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Hearing
import com.orqen.harness.model.ActivityItem
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orqen.harness.R
import com.orqen.harness.voice.*

@Composable
internal fun ChatCallButton(
    chatKey: String, initiallyOpen: Boolean = false, onShortcutHandled: () -> Unit = {},
    modelSettings: ComposerModelSettings? = null,
    showTrigger: Boolean = true, compactPanel: Boolean = false,
    revealPanel: Int = 0,
    providerPicker: ProjectProviderPicker? = null,
    projectPermissions: ComposerPermissionSettings? = null,
) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val call by VoiceCallState.view.collectAsState()
    var show by remember { mutableStateOf(initiallyOpen) }
    var showTranscript by remember { mutableStateOf(!compactPanel) }
    var pendingPermission by remember { mutableStateOf(false) }
    var startWhenReady by remember { mutableStateOf(false) }
    val lifeState by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    var error by remember { mutableStateOf<Int?>(null) }
    val setup = remember(ctx) { ctx.getSharedPreferences("orqen_call_setup", android.content.Context.MODE_PRIVATE) }
    var locale by rememberSaveable { mutableStateOf(setup.getString("speech_language", "th-TH") ?: "th-TH") }

    fun start() {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || call != null) return
        if (providerPicker?.global == true && VoiceCallState.route?.target(GLOBAL_CALL, "") == null) {
            show = true
            error = R.string.call_provider_failed
            return
        }
        if (Build.VERSION.SDK_INT < 31 || !runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) }.getOrDefault(false)) {
            show = true
            error = R.string.call_unavailable
            return
        }
        if (VoiceCallState.start(ctx, chatKey, locale)) {
            setup.edit().putBoolean("call_wake_disclosure_v3", true).putString("speech_language", locale).apply()
            error = null
            show = true
        } else {
            show = true
            error = R.string.call_unavailable
        }
    }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (pendingPermission) {
            pendingPermission = false
            if (results.isNotEmpty() && results.values.all { it }) startWhenReady = true else { show = true; error = R.string.call_permissions }
        }
    }

    LaunchedEffect(startWhenReady, lifeState) {
        if (startWhenReady && lifeState.isAtLeast(Lifecycle.State.RESUMED)) {
            startWhenReady = false
            start()
        }
    }

    fun startOrAsk() {
        if (pendingPermission) return
        if (providerPicker?.global == true && VoiceCallState.route?.target(GLOBAL_CALL, "") == null) {
            show = true
            error = R.string.call_provider_failed
            return
        }
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx,
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isEmpty()) {
            if (ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) start()
            else { show = true; error = R.string.call_permissions }
        } else {
            pendingPermission = true
            runCatching { permissions.launch(needed.toTypedArray()) }.onFailure {
                pendingPermission = false; show = true; error = R.string.call_permissions
            }
        }
    }

    LaunchedEffect(revealPanel) {
        if (revealPanel > 0 && call?.owner == GLOBAL_CALL) {
            show = true
            showTranscript = !compactPanel
            error = null
        }
    }
    LaunchedEffect(initiallyOpen) {
        // The Global shortcut opens the call panel directly, not Global Chat. The
        // provider/model must remain editable until the user starts the call.
        if (initiallyOpen) {
            show = true
            showTranscript = !compactPanel
            error = null
            if (providerPicker?.global != true && call == null && setup.getBoolean("call_wake_disclosure_v3", false) &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) startOrAsk()
            onShortcutHandled()
        }
    }

    if (showTrigger) CompactComposerIcon(icon = Icons.Default.Call, label = stringResource(R.string.call_title),
        background = if (call == null) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primary,
        foreground = if (call == null) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimary,
        onClick = { show = true; error = null })

    if (!show) return
    val active = call
    val owner = remember(chatKey) { VoiceChatOwner(chatKey.substringBefore('/'), chatKey.substringAfter('/')) }
    var historyOpen by remember(chatKey) { mutableStateOf(false) }
    var focusedCall by remember(chatKey) { mutableStateOf<String?>(null) }
    var deleteRequest by remember(chatKey) { mutableStateOf<Set<String>?>(null) }
    val revision by VoiceCallHistory.revision.collectAsState()
    val calls by produceState(emptyList<SavedVoiceCall>(), owner, revision, show) {
        value = VoiceCallHistory.read(ctx, owner)
    }
    val elapsed by produceState(0L, active?.id) {
        while (active != null) {
            value = (SystemClock.elapsedRealtime() - active.startedAt).coerceAtLeast(0) / 1000
            delay(1000)
        }
    }
    val inOrigin = active?.owner == owner
    val selectedLog = if (historyOpen) calls.firstOrNull { it.id == focusedCall }
        else calls.firstOrNull { it.id == active?.id }.takeIf { inOrigin }
    val state = callStatusLabel(active)
    Dialog(
        onDismissRequest = { pendingPermission = false; startWhenReady = false; show = false },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(.94f).widthIn(max = 550.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape) {
                        Icon(Icons.Default.Call, null, Modifier.padding(12.dp).size(24.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.call_title), style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold)
                        if (active != null) {
                            Text(listOf(active.projectName, active.chatTitle).filter(String::isNotBlank).joinToString(" · "),
                                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (active != null) Text("%02d:%02d".format(elapsed / 60, elapsed % 60),
                        style = MaterialTheme.typography.titleMedium)
                }
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                active?.notice?.takeUnless { active.phase == VoicePhase.STARTING }?.let {
                    Text(stringResource(it), color = if (it == R.string.call_mic_repeat)
                        MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                }
                if (active?.working == true) Text(stringResource(R.string.call_running_in_chat),
                    style = MaterialTheme.typography.bodySmall)
                if (active != null && !inOrigin) Text(stringResource(R.string.call_other_chat),
                    style = MaterialTheme.typography.bodySmall)
                if (active?.audioRouteIssue == true) Text(stringResource(R.string.call_output_unavailable),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (compactPanel && active != null && inOrigin) {
                    TextButton(onClick = { showTranscript = !showTranscript; historyOpen = false }) {
                        Text(stringResource(if (showTranscript) R.string.call_hide_transcript else R.string.call_show_transcript))
                    }
                }
                if (showTranscript || active == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !historyOpen, onClick = { historyOpen = false },
                        label = { Text(stringResource(R.string.call_live_tab)) })
                    FilterChip(selected = historyOpen, onClick = { historyOpen = true; focusedCall = null },
                        label = { Text(stringResource(R.string.call_history_tab)) })
                }
                if (showTranscript || active == null) when {
                    selectedLog != null -> {
                        if (historyOpen) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { focusedCall = null }) { Text(stringResource(R.string.call_history_back)) }
                            TextButton(enabled = selectedLog.id != active?.id,
                                onClick = { deleteRequest = setOf(selectedLog.id) }) {
                                Text(stringResource(R.string.call_history_delete))
                            }
                        }
                        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                        val transcriptRows = remember(selectedLog) { transcriptTimeline(selectedLog) }
                        LaunchedEffect(selectedLog.id, transcriptRows.size, historyOpen) {
                            if (!historyOpen && transcriptRows.isNotEmpty())
                                listState.scrollToItem(transcriptRows.lastIndex)
                        }
                        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            assistantTranscriptRows(transcriptRows, owner.key, live = active?.id == selectedLog.id)
                        }
                    }
                    historyOpen -> if (calls.isEmpty()) {
                        Text(stringResource(R.string.call_history_empty), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        if (!inOrigin && calls.isNotEmpty()) TextButton(onClick = {
                            deleteRequest = calls.map { it.id }.toSet()
                        }) { Text(stringResource(R.string.call_history_delete_all), color = MaterialTheme.colorScheme.error) }
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 250.dp)) {
                            items(calls, key = { it.id }) { saved ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { focusedCall = saved.id }, modifier = Modifier.weight(1f)) {
                                        Text(DateFormat.getMediumDateFormat(ctx).format(Date(saved.startedAt)) + " · " +
                                            DateFormat.getTimeFormat(ctx).format(Date(saved.startedAt)))
                                    }
                                    IconButton(enabled = saved.id != active?.id, onClick = {
                                        deleteRequest = setOf(saved.id)
                                    }) { Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.call_history_delete)) }
                                }
                            }
                        }
                    }
                    active == null -> Column(Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState())) {
                        Text(stringResource(R.string.call_disclosure), style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = locale == "th-TH", onClick = { locale = "th-TH" }, label = { Text("ไทย") })
                            FilterChip(selected = locale == "en-US", onClick = { locale = "en-US" }, label = { Text("English") })
                        }
                    }
                    active.phase == VoicePhase.STANDBY ->
                        Text(stringResource(if (active.extendedWakeListening) R.string.call_extended_wake_listening else R.string.call_standby),
                            style = MaterialTheme.typography.bodyMedium)
                    else -> Text(stringResource(R.string.call_live_hint), style = MaterialTheme.typography.bodyMedium)
                }
                if (!historyOpen && (active == null || inOrigin)) {
                    if (providerPicker != null) {
                        ComposerModelControl(modelSettings?.let { it.copy(locked = it.locked || active != null) },
                            "", providerPicker.selectedLabel, providerPicker.copy(locked = providerPicker.locked || active != null))
                    } else if (modelSettings != null) {
                        ComposerModelButton(modelSettings.copy(locked = modelSettings.locked || active != null))
                    }
                }
                if (active == null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { pendingPermission = false; startWhenReady = false; show = false }) {
                            Text(stringResource(R.string.call_back_to_chat))
                        }
                        Button(enabled = !pendingPermission, onClick = { historyOpen = false; startOrAsk() }) {
                            Text(stringResource(R.string.call_begin))
                        }
                    }
                } else {
                    if (!historyOpen) CallWaveform(active.id, active.phase, state)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically) {
                        val paused = active.phase == VoicePhase.PAUSED
                        IconButton(onClick = { VoiceCallState.control(ctx, active.id, if (paused) "interrupt" else "mute") }) {
                            Icon(if (paused) Icons.Default.MicOff else Icons.Default.Mic,
                                stringResource(if (paused) R.string.call_enable_mic else R.string.call_mute))
                        }
                        val speaker = active.audioOutput != CallAudioOutput.EARPIECE
                        FilledTonalIconButton(onClick = {
                            VoiceCallState.control(ctx, active.id, if (speaker) "earpiece" else "speaker")
                        }) {
                            Icon(if (speaker) Icons.Default.VolumeUp else Icons.Default.Hearing,
                                stringResource(if (speaker) R.string.call_output_earpiece else R.string.call_output_speaker))
                        }
                        FilledIconButton(
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            onClick = {
                                VoiceCallState.control(ctx, active.id, "end")
                                if (compactPanel) show = false
                                else { historyOpen = true; focusedCall = active.id }
                            },
                        ) { Icon(Icons.Default.CallEnd, stringResource(R.string.call_end)) }
                    }
                    if (active.owner == GLOBAL_CALL) {
                        AssistantAccessButton(active.owner, active.id)
                    } else {
                        projectPermissions?.let { ComposerPermissionsButton(it) }
                        AssistantReviewDialog(active.owner, active.id)
                    }
                    if (active.phase == VoicePhase.SPEAKING || active.phase == VoicePhase.THINKING || active.phase == VoicePhase.CHECKING) {
                        TextButton(modifier = Modifier.align(Alignment.CenterHorizontally),
                            onClick = { VoiceCallState.control(ctx, active.id, "interrupt") }) {
                            Text(stringResource(R.string.call_interrupt))
                        }
                    }
                    TextButton(modifier = Modifier.align(Alignment.CenterHorizontally), onClick = { show = false }) {
                        Text(stringResource(if (compactPanel) R.string.call_minimize else R.string.call_back_to_chat))
                    }
                }
            }
        }
    }
    deleteRequest?.let { requested ->
        AlertDialog(
            onDismissRequest = { deleteRequest = null },
            title = { Text(stringResource(if (requested.size == 1) R.string.call_history_delete
                else R.string.call_history_delete_all)) },
            text = { Text(stringResource(R.string.call_history_delete_confirm)) },
            confirmButton = { TextButton(onClick = {
                VoiceCallHistory.deleteSaved(ctx, owner, requested)
                if (focusedCall?.let(requested::contains) == true) focusedCall = null
                deleteRequest = null
            }) { Text(stringResource(R.string.call_history_delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleteRequest = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
internal fun VoiceCallBubble(line: VoiceLine) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (line.user) Alignment.End else Alignment.Start) {
        MessageBubbleSurface(line.user, Modifier.fillMaxWidth(if (line.user) .88f else .98f)) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (line.user) stringResource(R.string.call_you) else "Orqen",
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(line.text, style = MaterialTheme.typography.bodyMedium,
                    color = if (line.user) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
internal fun AssistantTranscriptActivity(scopeKey: String, group: AssistantTranscriptRow.Activity, live: Boolean) {
    val first = group.items.firstOrNull()?.at ?: return
    val end = group.items.lastOrNull()?.at ?: first
    val running = live && group.items.any { it.status in setOf("running", "approval") }
    val mapped = group.items.map { entry ->
        val label = when {
            entry.tool == "project_list" -> R.string.activity_assistant_project_list
            entry.tool == "project_start_task" -> R.string.activity_assistant_dispatch
            entry.tool == "project_watch_task" -> R.string.activity_assistant_project_watch
            entry.tool == "settings_optimize" || entry.tool == "device_info" -> R.string.activity_assistant_device
            entry.tool in setOf("settings_update", "settings_update_batch", "settings_restore", "settings_restore_default", "settings_undo") -> R.string.activity_assistant_settings_update
            entry.tool == "skills_install" -> R.string.activity_assistant_skill_review
            entry.tool == "mcp_test" -> R.string.activity_assistant_mcp_test
            entry.tool == "mcp_list" -> R.string.activity_assistant_mcp_list
            entry.tool.startsWith("project_") -> R.string.activity_assistant_project
            entry.tool.startsWith("settings_") -> R.string.activity_assistant_settings
            entry.tool.startsWith("skills_") -> R.string.activity_assistant_skill
            entry.tool.startsWith("mcp_") -> R.string.activity_assistant_mcp
            entry.tool.startsWith("browser_") -> R.string.activity_assistant_browser
            else -> R.string.activity_phase_tool
        }
        val outcome = when (entry.status) {
            "succeeded" -> true
            "failed", "partial" -> false
            else -> null
        }
        val status = when (entry.status) {
            "approval" -> if (running) ActivityUiStatus.APPROVAL else ActivityUiStatus.INTERRUPTED
            "rejected", "cancelled" -> ActivityUiStatus.CANCELLED
            "interrupted" -> ActivityUiStatus.INTERRUPTED
            "running" -> if (running) ActivityUiStatus.RUNNING else ActivityUiStatus.INTERRUPTED
            else -> null
        }
        ActivityItem(stringResource(label), "",
            isComplete = entry.status !in setOf("running", "approval"),
            executionSucceeded = outcome, toolStartedAtMillis = entry.at) to status
    }
    CollapsibleActivityCard(taskId = group.key, scopeKey = scopeKey, items = mapped.map { it.first },
        isRunning = running, durationMillis = (end - first).coerceAtLeast(0),
        startedAtMillis = first, explicitStatus = mapped.map { it.second },
        headline = stringResource(R.string.activity_assistant_headline))
}
