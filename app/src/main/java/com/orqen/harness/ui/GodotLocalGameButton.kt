package com.orqen.harness.ui

import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.orqen.harness.R
import com.orqen.harness.game.GodotPreviewActivity
import com.orqen.harness.model.Project
import com.orqen.harness.runtime.LocalGodotRunner
import com.orqen.harness.runtime.GodotVisualProbe
import com.orqen.harness.runtime.GodotRuntimeEvidence
import com.orqen.harness.data.CentralMemoryPolicy
import com.orqen.harness.data.AgentSettingsStore
import com.orqen.harness.data.AppPreferences
import com.orqen.harness.runtime.ManagedGodotVerification
import com.orqen.harness.runtime.redactSecrets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun GodotLocalGameButton(project: Project, editing: Boolean,
                                 openRequested: Boolean = false, onOpenConsumed: () -> Unit = {}) {
    var open by remember(project.id, project.rootPath) { mutableStateOf(false) }
    LaunchedEffect(openRequested) { if (openRequested) { open = true; onOpenConsumed() } }
    var status by remember(project.id, project.rootPath) { mutableStateOf(WorkspaceToolStatus.IDLE) }
    val visibleStatus = if (editing) WorkspaceToolStatus.IDLE else status
    val label = when (visibleStatus) {
        WorkspaceToolStatus.WORKING -> R.string.project_status_godot_running
        WorkspaceToolStatus.READY -> R.string.godot_studio_headless_pass
        WorkspaceToolStatus.FAILED -> R.string.project_status_godot_failed
        else -> R.string.local_godot_title
    }
    WorkspaceToolIcon(Icons.Default.SportsEsports, label, visibleStatus) { open = true }
    LaunchedEffect(editing) { if (editing && !open) status = WorkspaceToolStatus.IDLE }
    if (open) GodotLocalGamePanel(project, editing, reportStatus = { status = it }) { open = false }
}

private enum class StudioAction { HEADLESS, VISUAL, PLAY }

@Composable
private fun GodotLocalGamePanel(project: Project, editing: Boolean,
                                reportStatus: (WorkspaceToolStatus) -> Unit, dismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val playerSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    val scope = rememberCoroutineScope()
    var ready by remember { mutableStateOf(false) }
    val visualKey = remember(project.id, project.rootPath) { CentralMemoryPolicy.hash(project.id + "\u001f" + project.rootPath) }
    var visual by remember(project.id, project.rootPath) { mutableStateOf<GodotVisualProbe.Result?>(null) }
    LaunchedEffect(app, visualKey) {
        val result = withContext(Dispatchers.IO) { LocalGodotRunner.installed(app) to GodotVisualProbe.latest(app, visualKey) }
        ready = result.first
        visual = result.second
    }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var job by remember { mutableStateOf<Job?>(null) }
    data class LocalAction(val root: File, val type: StudioAction)
    var pendingAction by remember { mutableStateOf<LocalAction?>(null) }
    val settings = remember(app) { AgentSettingsStore(AppPreferences(app)) }
    var remembered by remember { mutableStateOf(false) }
    var lastPack by remember { mutableStateOf<File?>(null) }
    var activeVisualPack by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var headlessSummary by remember { mutableStateOf<String?>(null) }
    var headlessEvidence by remember { mutableStateOf<GodotRuntimeEvidence?>(null) }
    var failedHeadlessLog by remember { mutableStateOf<String?>(null) }
    var operationFailed by remember { mutableStateOf(false) }
    LaunchedEffect(editing) {
        if (editing) {
            headlessEvidence = null
            operationFailed = false
        }
    }
    LaunchedEffect(busy, activeVisualPack, headlessEvidence, operationFailed, editing) {
        reportStatus(when {
            editing -> WorkspaceToolStatus.IDLE
            busy || activeVisualPack != null -> WorkspaceToolStatus.WORKING
            operationFailed || headlessEvidence == GodotRuntimeEvidence.RUNTIME_TEST_FAILED -> WorkspaceToolStatus.FAILED
            headlessEvidence == GodotRuntimeEvidence.RUNTIME_TEST_PASSED -> WorkspaceToolStatus.READY
            else -> WorkspaceToolStatus.IDLE
        })
    }
    val root: suspend () -> File = {
        withContext(Dispatchers.IO) {
            val workspaces = File(app.filesDir, "workspaces").canonicalFile
            val projectFolder = File(workspaces, project.id)
            val base = projectFolder.canonicalFile
            val selected = File(base, project.rootPath).canonicalFile
            require(base == projectFolder && base.parentFile == workspaces && selected.toPath().startsWith(base.toPath())) { "Invalid workspace root." }
            requireNotNull(ManagedGodotVerification.projectRoot(selected.toPath(), ".")) {
                "Select the folder containing a unique project.godot file."
            }.toFile()
        }
    }
    LaunchedEffect(project.id, project.rootPath) {
        remembered = runCatching { settings.trustsGodotRoot(project.id, root().toPath()) }.getOrDefault(false)
    }
    fun perform(block: suspend () -> Unit) {
        if (busy) return
        busy = true; message = ""; operationFailed = false
        job = scope.launch {
            try { block() }
            catch (stop: CancellationException) { throw stop }
            catch (error: Exception) { operationFailed = true; message = redactSecrets(error.message.orEmpty()).take(6000).ifBlank { "Godot operation failed." } }
            finally { busy = false }
        }
    }
    fun report(text: String) { scope.launch { message = text } }
    // A restart uses the same trust check and prepares a new pack from current files.
    var restartPreview by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { activity ->
        val visualPath = activeVisualPack
        activeVisualPack = null
        if (visualPath != null) {
            val output = File(visualPath).parentFile
            scope.launch {
                val report = withContext(Dispatchers.IO) {
                    output?.let { GodotVisualProbe.read(it, visualKey) }
                }
                visual = report
                operationFailed = report == null
                message = context.getString(when {
                    report != null -> R.string.godot_studio_visual_done
                    activity.resultCode == GodotPreviewActivity.VISUAL_TIMEOUT -> R.string.godot_studio_visual_timeout
                    activity.resultCode == GodotPreviewActivity.UNAVAILABLE -> R.string.local_godot_player_unavailable
                    else -> R.string.godot_studio_visual_incomplete
                })
            }
        } else if (activity.resultCode == GodotPreviewActivity.UNAVAILABLE) {
            operationFailed = true
            message = context.getString(R.string.local_godot_player_unavailable)
        } else if (activity.resultCode == GodotPreviewActivity.RESTART_PREVIEW && !editing) restartPreview = true
    }
    suspend fun runAction(action: LocalAction) {
        require(root() == action.root) { "Godot workspace changed. Open the game panel again." }
        if (action.type == StudioAction.HEADLESS) {
            message = context.getString(R.string.local_godot_checking)
            failedHeadlessLog = null
            headlessEvidence = null
            var log: String? = null
            val result = LocalGodotRunner.verify(app, action.root) { log = it }
            headlessSummary = result.detail
            headlessEvidence = result.runtime
            failedHeadlessLog = log
            message = ""
        } else {
            val isVisual = action.type == StudioAction.VISUAL
            if (isVisual) visual = null
            val pack = LocalGodotRunner.prepare(app, action.root, ::report, visualKey.takeIf { isVisual })
            lastPack = pack
            message = context.getString(if (isVisual) R.string.godot_studio_checking_visual else R.string.local_godot_started)
            activeVisualPack = pack.absolutePath.takeIf { isVisual }
            launcher.launch(Intent(context, GodotPreviewActivity::class.java).putExtra("pack", pack.absolutePath)
                .putExtra("projectKey", visualKey).putExtra("visualSmoke", isVisual))
        }
    }
    fun requestAction(type: StudioAction) = perform {
        val action = LocalAction(root(), type)
        if (settings.trustsGodotRoot(project.id, action.root.toPath())) runAction(action)
        else pendingAction = action
    }
    LaunchedEffect(restartPreview, editing) {
        if (restartPreview) {
            restartPreview = false
            if (!editing) requestAction(StudioAction.PLAY)
        }
    }
    Dialog(onDismissRequest = { if (!busy) dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.godot_studio_kicker), color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium)
                        Text(stringResource(R.string.local_godot_title), style = MaterialTheme.typography.headlineSmall)
                    }
                    TextButton(onClick = dismiss, enabled = !busy) { Text(stringResource(R.string.local_godot_close)) }
                }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(project.name, style = MaterialTheme.typography.headlineSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioPill("Godot ${LocalGodotRunner.VERSION}")
                            StudioPill(stringResource(if (ready) R.string.local_godot_ready else R.string.local_godot_missing))
                        }
                        if (editing) Text(stringResource(R.string.local_godot_editing), color = MaterialTheme.colorScheme.error)
                        if (!playerSupported) Text(stringResource(R.string.local_godot_android_min),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (!ready) Button(enabled = !busy && !editing, onClick = {
                    perform {
                        LocalGodotRunner.install(app, ::report)
                        ready = withContext(Dispatchers.IO) { LocalGodotRunner.installed(app) }
                        message = context.getString(if (ready) R.string.local_godot_ready else R.string.local_godot_missing)
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.local_godot_install)) }
                val actionable = ready && !editing && !busy && activeVisualPack == null
                Text(stringResource(R.string.godot_studio_actions), style = MaterialTheme.typography.titleMedium)
                StudioActionCard(Icons.Default.Visibility, R.string.godot_studio_visual, R.string.godot_studio_visual_desc,
                    actionable && playerSupported, primary = true) { requestAction(StudioAction.VISUAL) }
                StudioActionCard(Icons.Default.Code, R.string.local_godot_check, R.string.godot_studio_headless_desc,
                    actionable) { requestAction(StudioAction.HEADLESS) }
                StudioActionCard(Icons.Default.PlayArrow, R.string.local_godot_play, R.string.godot_studio_play_desc,
                    actionable && playerSupported) { requestAction(StudioAction.PLAY) }
                if (busy || activeVisualPack != null) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (busy) TextButton(onClick = { job?.cancel() }) { Text(stringResource(R.string.local_godot_cancel)) }
                if (message.isNotBlank()) Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
                    Text(message, Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                }
                Text(stringResource(R.string.godot_studio_results), style = MaterialTheme.typography.titleMedium)
                if (headlessSummary == null && visual == null) Text(stringResource(R.string.godot_studio_empty),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                visual?.let { StudioVisualResult(it) }
                headlessSummary?.let { summary ->
                    OutlinedCard {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.local_godot_check), style = MaterialTheme.typography.titleMedium)
                            StudioPill(stringResource(when (headlessEvidence) {
                                GodotRuntimeEvidence.RUNTIME_TEST_PASSED -> R.string.godot_studio_headless_pass
                                GodotRuntimeEvidence.RUNTIME_TEST_FAILED -> R.string.godot_studio_headless_fail
                                else -> R.string.godot_studio_headless_unknown
                            }))
                            Text(summary, style = MaterialTheme.typography.bodySmall)
                            failedHeadlessLog?.let { log ->
                                TextButton(enabled = !busy, onClick = { message = log }) {
                                    Text(stringResource(R.string.local_godot_headless_log))
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
                if (lastPack != null) TextButton(enabled = !busy, onClick = {
                    perform {
                        message = withContext(Dispatchers.IO) {
                            val log = File(lastPack!!.parentFile, "runtime.log")
                            LocalGodotRunner.readPreviewLog(log) ?: context.getString(R.string.local_godot_no_log)
                        }
                    }
                }) { Text(stringResource(R.string.local_godot_logs)) }
                if (remembered) TextButton(enabled = !busy, onClick = {
                    settings.forgetGodotRoot(project.id)
                    remembered = false
                }) { Text(stringResource(R.string.godot_forget_this_game)) }
            }
        }
    }
    pendingAction?.let { action ->
        fun approve(remember: Boolean) {
            pendingAction = null
            if (editing) return
            perform {
                require(root() == action.root) { "Godot workspace changed." }
                if (remember) {
                    settings.rememberGodotRoot(project.id, action.root.toPath())
                    remembered = settings.trustsGodotRoot(project.id, action.root.toPath())
                }
                runAction(action)
            }
        }
        AlertDialog(onDismissRequest = { pendingAction = null },
            title = { Text(stringResource(when (action.type) {
                StudioAction.HEADLESS -> R.string.local_godot_check
                StudioAction.VISUAL -> R.string.godot_studio_visual
                StudioAction.PLAY -> R.string.local_godot_play
            })) },
            text = { Text(stringResource(R.string.local_godot_trust)) },
            confirmButton = {
                Column {
                    TextButton(onClick = { approve(false) }) { Text(stringResource(R.string.ws_allow_once)) }
                    if (settings.allowsRecoverableWorkspaceEdits(project.id)) {
                        TextButton(onClick = { approve(true) }) { Text(stringResource(R.string.godot_allow_this_game)) }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { pendingAction = null }) { Text(stringResource(R.string.local_godot_cancel)) } })
    }
}
