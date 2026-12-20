package com.orqen.harness.ui

import android.Manifest
import android.app.ActivityManager
import android.content.Intent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import android.provider.Settings
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.widget.Toast
import com.orqen.harness.BuildConfig
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.orqen.harness.model.ActivityItem
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ChangeItem
import com.orqen.harness.model.ChangeStatus
import com.orqen.harness.model.WorkArea
import com.orqen.harness.model.WorkReport
import com.orqen.harness.model.WorkReportFile
import com.orqen.harness.model.ChatMessage
import com.orqen.harness.model.ChatAttachment
import com.orqen.harness.model.DevStack
import com.orqen.harness.model.DEEPSEEK_HARNESS_PROVIDERS
import com.orqen.harness.model.DSH_PROTOCOL_PROVIDERS
import com.orqen.harness.model.DiffLine
import com.orqen.harness.model.DiffLineType
import com.orqen.harness.model.Project
import com.orqen.harness.model.ProjectKind
import com.orqen.harness.model.GameProjectFormat
import com.orqen.harness.model.ProjectType
import com.orqen.harness.model.AndroidTemplate
import com.orqen.harness.model.ProjectChat
import com.orqen.harness.model.ProjectChatMode
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.connectionLabel
import com.orqen.harness.model.selectionId
import com.orqen.harness.model.inferredDshApiForUrl
import com.orqen.harness.model.providersForAgent
import com.orqen.harness.model.ToolRequest
import com.orqen.harness.model.WorkspaceEntry
import com.orqen.harness.model.projectSlug
import com.orqen.harness.runtime.WorkspaceUpload
import com.orqen.harness.runtime.WorkspaceTransfer
import com.orqen.harness.runtime.RuntimeExecutionService
import com.orqen.harness.runtime.RuntimeSetupService
import com.orqen.harness.runtime.supportsArm64Runtime
import com.orqen.harness.runtime.AntigravityAuthStatus
import com.orqen.harness.runtime.AndroidAction
import com.orqen.harness.cloud.CloudBuildRecord
import com.orqen.harness.cloud.CloudBuildStatus
import com.orqen.harness.runtime.AndroidBuildIssue
import com.orqen.harness.runtime.AndroidBuildStage
import com.orqen.harness.runtime.AndroidHealthCheck
import com.orqen.harness.runtime.AndroidHealthFix
import com.orqen.harness.runtime.AndroidHealthStatus
import com.orqen.harness.runtime.AndroidLogLevel
import com.orqen.harness.runtime.AndroidLogLine
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import com.orqen.harness.network.ConnectionValidation
import com.orqen.harness.network.DiscoveredModel
import com.orqen.harness.network.ModelDiscoveryResult
import com.orqen.harness.network.GitHubRepository
import com.orqen.harness.ui.theme.OrqenMint
import com.orqen.harness.ui.theme.OrqenTeal
import com.orqen.harness.ui.theme.OrqenEmerald
import java.io.ByteArrayInputStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


import androidx.annotation.StringRes
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import com.orqen.harness.R
import com.orqen.harness.network.ReaTarget
import com.orqen.harness.ui.theme.AppLanguage
import com.orqen.harness.ui.theme.AppThemeMode
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag

internal enum class RootScreen(@StringRes val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.dashboard_home, Icons.Default.Home),
    CHAT(R.string.tab_chat, Icons.Default.ChatBubbleOutline),
    PROJECTS(R.string.dashboard_projects, Icons.Default.Folder),
    AGENT(R.string.tab_agent, Icons.Default.SmartToy),
    SETTINGS(R.string.tab_settings, Icons.Default.Settings),
    COMPANION(R.string.dashboard_goals, Icons.AutoMirrored.Filled.Assignment),
}
internal val rootTabs = listOf(RootScreen.HOME, RootScreen.CHAT, RootScreen.PROJECTS)
internal fun rootBack(
    screen: RootScreen,
    lastTab: RootScreen,
    providersOrigin: RootScreen = RootScreen.SETTINGS,
): RootScreen = when (screen) {
    RootScreen.AGENT -> providersOrigin
    RootScreen.SETTINGS, RootScreen.COMPANION -> lastTab.takeIf { it in rootTabs } ?: RootScreen.HOME
    else -> RootScreen.HOME
}
private enum class WorkspaceTab(@StringRes val labelRes: Int, val icon: ImageVector) {
    CHAT(R.string.tab_chat, Icons.Default.AutoAwesome),
    FILES(R.string.tab_files, Icons.Default.Folder),
    SWARMS(R.string.tab_swarms, Icons.Default.Hub),
    TERMINAL(R.string.tab_terminal, Icons.Default.Terminal),
    CHANGES(R.string.ai_status_tab, Icons.Default.SmartToy),
    PREVIEW(R.string.tab_preview, Icons.Default.Preview),
}

@Composable
fun OrqenApp(viewModel: MainViewModel = viewModel(), holdStartupBrand: Boolean = false) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var forgetEditApproval by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    forgetEditApproval?.let { (projectId, parallel) ->
        val project = if (parallel) state.readOnlyProject else state.activeProject.takeIf { state.readOnlyProject == null }
        if (project != null && project.id == projectId) {
            AlertDialog(
                onDismissRequest = { forgetEditApproval = null },
                title = { Text(stringResource(R.string.ws_forget_project_edits_confirm_title)) },
                text = { Text(stringResource(R.string.ws_forget_project_edits_confirm_body, project.name)) },
                confirmButton = { TextButton(onClick = {
                    forgetEditApproval = null
                    if (parallel) viewModel.forgetParallelManagedEdits(projectId)
                    else viewModel.forgetManagedProjectEdits(projectId)
                }) { Text(stringResource(R.string.ws_forget_project_edits)) } },
                dismissButton = { TextButton(onClick = { forgetEditApproval = null }) {
                    Text(stringResource(R.string.cancel))
                } },
            )
        } else {
            LaunchedEffect(projectId) { forgetEditApproval = null }
        }
    }
    var workspaceToolHandoff by remember { mutableStateOf<WorkspaceToolHandoff?>(null) }
    // Gestures and permission requests are not restored after process death.
    var dialGlobalCall by remember { mutableStateOf(false) }
    var revealGlobalCall by remember { mutableIntStateOf(0) }
    val globalCallView by com.orqen.harness.voice.VoiceCallState.view.collectAsStateWithLifecycle()
    val liveGlobalCall = globalCallView.globalCallOnly()
    val projectRuns by com.orqen.harness.runtime.ParallelProjectWork.snapshots.collectAsStateWithLifecycle()
    val voiceProjectRun = projectRuns[state.activeProject?.id]
    val voiceQueue by remember(viewModel) { viewModel.workspaceVoiceTasks() }.collectAsStateWithLifecycle()
    val queuedVoiceLabel = stringResource(R.string.call_work_queued_in_chat)
    val context = LocalContext.current
    val projectsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.consumeToast()
        }
    }
    // Settings installs use the same approval gate as workspace actions. Its dialog
    // must stay above both destinations, with only one instance for each request.
    state.resumeProviderReview?.let { review ->
        AlertDialog(
            onDismissRequest = viewModel::declineResumeProviderReview,
            title = { Text(stringResource(R.string.project_resume_use_selected)) },
            text = { Text(stringResource(R.string.project_resume_transfer_detail, review.provider, review.model)) },
            confirmButton = { TextButton(onClick = viewModel::confirmResumeProviderReview) {
                Text(stringResource(R.string.chat_resume_interrupted))
            } },
            dismissButton = { TextButton(onClick = viewModel::declineResumeProviderReview) {
                Text(stringResource(R.string.cancel))
            } },
        )
    }
    state.pendingPermission?.let { pending ->
        PermissionApprovalDialog(pending, viewModel::approvePendingPermission, viewModel::denyPendingPermission)
    }
    state.localMemoryMatches?.let { MemoryMatchesDialog(it, viewModel::dismissLocalMemoryMatches) }
    state.pendingBrowserRead?.let { request ->
        AlertDialog(
            onDismissRequest = { viewModel.resolveBrowserRead(false) },
            title = { Text(stringResource(R.string.browser_chat_consent_title)) },
            text = { Text(stringResource(R.string.browser_chat_consent_body, request.origin)) },
            confirmButton = {
                TextButton(onClick = { viewModel.resolveBrowserRead(true) }) {
                    Text(stringResource(R.string.browser_chat_read_once))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.resolveBrowserRead(false) }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    state.browserReadResult?.let { result ->
        AlertDialog(
            onDismissRequest = viewModel::dismissBrowserReadResult,
            title = { Text(stringResource(R.string.browser_chat_result_title)) },
            text = {
                Text(result, modifier = Modifier.heightIn(max = 390.dp).verticalScroll(rememberScrollState()))
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissBrowserReadResult) {
                    Text(stringResource(R.string.close))
                }
            },
        )
    }
    BackupRestartEffect()
    val navigationState = rememberSaveableStateHolder()
    var showSkills by rememberSaveable { mutableStateOf(false) }
    var showMcpServers by rememberSaveable { mutableStateOf(false) }
    var assistantSkillQuery by rememberSaveable { mutableStateOf("") }
    var assistantMcpPreset by rememberSaveable { mutableStateOf<String?>(null) }
    val assistantDestination by viewModel.assistantApp.destination.collectAsStateWithLifecycle()
    val assistantSkillReview by viewModel.assistantApp.skillReview.collectAsStateWithLifecycle()
    val assistantProjectDeletion by viewModel.assistantProjectDeletion.collectAsStateWithLifecycle()
    state.projects.singleOrNull { it.id == assistantProjectDeletion }?.let { project ->
        ProjectDeleteDialog(project, viewModel::projectDeletionRepository, viewModel::authorizeGitHubRepositoryDeletion,
            viewModel::checkGitHubRepositoryDeletion, state.githubAuthStatus, state.githubLogin, state.githubUserCode,
            viewModel::generateNewGitHubCode, onDelete = { name, keyword, repository ->
                viewModel.dismissAssistantProjectDeletion()
                viewModel.deleteProject(project.id, name, keyword, repository)
            }, onDismiss = viewModel::dismissAssistantProjectDeletion)
    }

    LaunchedEffect(assistantDestination) {
        val request = assistantDestination ?: return@LaunchedEffect
        viewModel.assistantApp.takeDestination(request)
        when (request) {
            AssistantDestination.Settings -> {
                showSkills = false
                showMcpServers = false
                viewModel.requestOpenSettings()
            }
            is AssistantDestination.Skills -> {
                assistantSkillQuery = request.query
                showMcpServers = false
                showSkills = true
            }
            is AssistantDestination.Mcp -> {
                assistantMcpPreset = request.preset
                showSkills = false
                showMcpServers = true
            }
        }
    }
    assistantSkillReview?.let { review ->
        AlertDialog(
            onDismissRequest = { viewModel.assistantApp.decideSkill(review, false) },
            title = { Text(stringResource(R.string.assistant_review_skill, review.request.displayName)) },
            text = { Text(stringResource(R.string.assistant_review_skill_source, review.request.sourceLabel)) },
            confirmButton = { TextButton(onClick = { viewModel.assistantApp.decideSkill(review, true) }) {
                Text(stringResource(R.string.skills_install))
            } },
            dismissButton = { TextButton(onClick = { viewModel.assistantApp.decideSkill(review, false) }) {
                Text(stringResource(R.string.action_cancel))
            } },
        )
    }
    val activeProjectId = state.activeProject?.id
    val missingPython = activeProjectId != null && state.missingPythonProjectId == activeProjectId &&
        !state.isRunning && !state.androidBuildRunning && !state.cloudBuildRunning && state.devStackInstalling == null
    if (missingPython && state.workspaceVisible) {
        // The central permission dialog asks exactly once in confirming modes;
        // a vetted private install may proceed automatically in Full Access.
        LaunchedEffect(activeProjectId, state.missingPythonProjectId) { viewModel.installMissingPython() }
    }
    var draftSkill by rememberSaveable(activeProjectId, state.activeChatId) { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
    when {
        (holdStartupBrand && state.startupStage != StartupStage.ERROR) ||
            state.startupStage == StartupStage.CHECKING -> StartupLoadingScreen()
        !state.initialLanguageSelected && (state.startupStage == StartupStage.SETUP_REQUIRED || !state.onboardingComplete) ->
            InitialLanguageSetupScreen(
                currentLanguageCode = state.languageCode,
                themeMode = state.themeMode,
                onToggleTheme = viewModel::toggleTheme,
                onSelectLanguage = viewModel::setLanguage,
                onContinue = viewModel::finishInitialLanguageSetup,
            )
        !state.backgroundSetupComplete && state.startupStage == StartupStage.SETUP_REQUIRED ->
            BackgroundTaskSetupScreen(
                currentLanguageCode = state.languageCode,
                onSetLanguage = viewModel::setLanguage,
                themeMode = state.themeMode,
                onToggleTheme = viewModel::toggleTheme,
                onContinue = viewModel::finishBackgroundSetup,
            )
        state.startupStage == StartupStage.SETUP_REQUIRED -> RuntimeSetupPromptScreen(
            selectedStacks = state.selectedDevStacks,
            selectedAgent = state.agentKind,
            themeMode = state.themeMode,
            currentLanguageCode = state.languageCode,
            onSetLanguage = viewModel::setLanguage,
            onToggleTheme = viewModel::toggleTheme,
            onToggleStack = viewModel::toggleDevStack,
            onSelectAgent = viewModel::selectAgent,
            onDownload = viewModel::startRuntimeSetup,
        )
        state.startupStage == StartupStage.INSTALLING && state.showDetailedSetupProgress ->
            RuntimeInstallationScreen(
                state = state,
                themeMode = state.themeMode,
                onToggleTheme = viewModel::toggleTheme,
            )
        state.startupStage == StartupStage.INSTALLING || state.startupStage == StartupStage.INITIALIZING ->
            StartupLoadingScreen()
        state.startupStage == StartupStage.ERROR -> StartupErrorScreen(
            message = state.startupError,
            isOffline = state.startupErrorIsOffline,
            logs = state.startupLogs,
            themeMode = state.themeMode,
            onToggleTheme = viewModel::toggleTheme,
            onRetry = viewModel::retryStartup,
        )
        state.startupStage == StartupStage.MODEL_SETUP && state.agentKind == AgentKind.ANTIGRAVITY ->
            AntigravityOnboardingScreen(
                state = state,
                currentLanguageCode = state.languageCode,
                onSetLanguage = viewModel::setLanguage,
                onStartLogin = viewModel::startAntigravityLogin,
                onCancelLogin = viewModel::cancelAntigravityLogin,
                onSubmitCode = viewModel::submitAntigravityCode,
                onContinue = viewModel::finishAntigravityOnboarding,
                onSkip = viewModel::skipOnboarding,
                onSelectAgent = viewModel::chooseOnboardingAgent,
                onToggleTheme = viewModel::toggleTheme,
            )
        state.startupStage == StartupStage.MODEL_SETUP -> ProviderSetupScreen(
            initial = state.provider,
            onboarding = true,
            agentKind = state.agentKind,
            initialStep = 1,
            currentLanguageCode = state.languageCode,
            onSetLanguage = viewModel::setLanguage,
            onSave = viewModel::finishOnboarding,
            onSkip = viewModel::skipOnboarding,
            onDiscover = viewModel::discoverModels,
            onValidate = viewModel::validateProvider,
            onSelectAgent = viewModel::chooseOnboardingAgent,
            onToggleTheme = viewModel::toggleTheme,
            themeMode = state.themeMode,
        )
        state.startupStage == StartupStage.READY && !state.backgroundSetupComplete ->
            BackgroundTaskSetupScreen(
                currentLanguageCode = state.languageCode,
                onSetLanguage = viewModel::setLanguage,
                themeMode = state.themeMode,
                onToggleTheme = viewModel::toggleTheme,
                onContinue = viewModel::finishBackgroundSetup,
            )
        showMcpServers -> McpServersScreen(onBack = { showMcpServers = false; assistantMcpPreset = null }, initialPreset = assistantMcpPreset)
        showSkills -> SkillsScreen(
            projectId = activeProjectId,
            initialQuery = assistantSkillQuery,
            onBack = { showSkills = false; assistantSkillQuery = "" },
            onSkillUninstalled = { name -> if (draftSkill == name) draftSkill = null },
        )
        state.readOnlyProject != null -> ConcurrentProjectChatScreen(
            state = state,
            queuedVoiceRows = queuedVoiceChatRows(state.readOnlyProject?.id, state.readOnlyChatId, voiceQueue, queuedVoiceLabel),
            onBack = viewModel::closeReadOnlyProject,
            onSwitchChat = viewModel::switchReadOnlyChat,
            onContinueHere = viewModel::activateReadOnlyProject,
            hasSavedWork = viewModel::canResumeParallelChat,
            onResumeSavedWork = viewModel::resumeParallelChat,
            onDeleteChat = viewModel::deleteReadOnlyChat,
            onDeleteChats = viewModel::deleteReadOnlyChats,
            conflictFor = viewModel::parallelConflict,
            apiReady = viewModel.parallelComposerAvailable(state),
            loadDraft = viewModel::loadParallelDraft,
            saveDraft = viewModel::saveParallelDraft,
            onStartParallel = viewModel::sendParallelProjectPrompt,
            onPickAttachments = viewModel::addParallelAttachments,
            onRemoveDraftAttachment = viewModel::removeParallelAttachment,
            onOpenProjectFile = viewModel::openParallelFile,
            onOpenFilesPush = viewModel::openParallelFilesPush,
            onRepairLocalGit = viewModel::repairLocalWorkspaceGit,
            onManageRepository = viewModel::showCloudRepositoryForProject,
            onOpenTerminal = viewModel::openProjectTerminal,
            onTerminalRun = viewModel::requestProjectTerminalCommand,
            onTerminalInput = viewModel::sendProjectTerminalInput,
            onTerminalInterrupt = viewModel::interruptProjectTerminalCommand,
            onTerminalStop = viewModel::stopProjectTerminalCommand,
            onTerminalClear = viewModel::clearProjectTerminal,
            onUploadSelectionToWorkspace = viewModel::uploadSelectionToWorkspace,
            listTransferFolders = viewModel::workspaceTransferFolders,
            onTransferFiles = viewModel::transferWorkspaceWithReview,
            onDeleteSelectedFiles = viewModel::deleteWorkspaceSelection,
            onCancelFilesPush = viewModel::cancelParallelFilesPush,
            onConfirmFilesPush = viewModel::confirmParallelFilesPush,
            listDirectory = viewModel::parallelDirectory,
            previewProjectFile = viewModel::parallelPreview,
            browserRoot = viewModel::parallelBrowserRoot,
            permissionMode = viewModel.parallelPermissionMode(requireNotNull(state.readOnlyProject).id),
            onSavePermissions = viewModel::saveProjectPermissionMode,
            onForgetEdits = { forgetEditApproval = it to true },
            onCreateChat = viewModel::createParallelChat,
            toolLaneAvailable = viewModel.parallelToolLaneAvailable(state),
            onEnterTool = { request ->
                viewModel.activateParallelWorkspace(request.projectId, request.chatId).also { accepted ->
                    if (accepted) workspaceToolHandoff = request
                }
            },
            projectModels = viewModel.composerModelSettings(state, readOnly = true),
            projectProviderPicker = viewModel.projectProviderPicker(state, requireNotNull(state.readOnlyProject).id),
        )
        activeProjectId != null && state.workspaceVisible -> navigationState.SaveableStateProvider("workspace:$activeProjectId") {
            WorkspaceScreen(
                state = workspaceVoiceChatState(state, voiceProjectRun, voiceQueue, queuedVoiceLabel),
                toolHandoff = workspaceToolHandoff,
                onToolHandoffConsumed = { workspaceToolHandoff = null },
                onBack = {
                    navigationState.removeState("workspace:$activeProjectId")
                    viewModel.closeProject()
                },
                selectedSkill = draftSkill,
                onSelectSkill = { draftSkill = it },
                onClearSkill = { draftSkill = null },
                onSend = viewModel::sendPrompt,
                onConfirmIdea = viewModel::confirmProjectIdea,
                onStop = viewModel::stopTask,
                onResumeInterruptedTask = viewModel::resumeInterruptedTask,
                onSaveChatContext = viewModel::saveChatContextSettings,
                onSaveProjectPermissions = viewModel::saveProjectPermissionMode,
                composerModels = viewModel.composerModelSettings(state),
                projectDefaultModels = viewModel.composerModelSettings(state, projectDefault = true),
                projectComposerProvider = viewModel.projectComposerProvider(state),
                projectProviderPicker = viewModel.projectProviderPicker(state, activeProjectId),
                onEditMessage = viewModel::editComposerText,
                onReviseChatMessage = viewModel::reviseProjectMessage,
                onSendChatReply = viewModel::sendReplyPrompt,
                onEditAssistantCopy = viewModel::editAssistantMessageCopy,
                onSteerFollowUp = viewModel::steerQueuedFollowUp,
                onRemoveFollowUp = viewModel::removeQueuedFollowUp,
                onApproval = viewModel::answerApproval,
                onForgetManagedProjectEdits = { state.activeProject?.let { forgetEditApproval = it.id to false } },
                onRefreshFiles = viewModel::refreshProjectFiles,
                onLoadProjectDirectory = viewModel::loadProjectDirectory,
                onCreateWorkspaceEntry = viewModel::createWorkspaceEntry,
                onReviewFilesPush = viewModel::openParallelFilesPush,
                onRepairLocalGit = viewModel::repairLocalWorkspaceGit,
                onCancelFilesPush = viewModel::cancelParallelFilesPush,
                onConfirmFilesPush = viewModel::confirmParallelFilesPush,
                onLinkGitHubRepository = viewModel::showCloudRepositoryDialog,
                onRenameWorkspaceEntry = viewModel::renameWorkspaceEntry,
                onDeleteWorkspaceEntry = viewModel::deleteWorkspaceEntry,
                onUploadSelectionToWorkspace = viewModel::uploadSelectionToWorkspace,
                listTransferFolders = viewModel::workspaceTransferFolders,
                onTransferFiles = viewModel::transferWorkspaceWithReview,
                onDeleteSelectedFiles = viewModel::deleteWorkspaceSelection,
                onShareWorkspaceFile = viewModel::shareWorkspaceFile,
                onSurveyWorkspaceEntry = viewModel::surveyWorkspaceEntry,
                onSaveWorkspaceFileCopy = viewModel::saveWorkspaceFileCopy,
                onSaveWorkspaceFolderZip = viewModel::saveWorkspaceFolderZip,
                onOpenWorkspaceFileExternally = viewModel::openWorkspaceFileExternally,
                onOpenFile = viewModel::openFile,
                onReviewGitDiff = viewModel::reviewWorkspaceGitDiff,
                onCloseGitDiff = viewModel::closeWorkspaceGitDiff,
                onCloseFile = viewModel::closeFile,
                onBeginFileEdit = viewModel::beginFileEdit,
                onUpdateFileDraft = viewModel::updateFileDraft,
                onCancelFileEdit = viewModel::cancelFileEdit,
                onSaveFile = viewModel::saveOpenedFile,
                onReloadFile = viewModel::reloadOpenedFile,
                onDismissFileConflict = viewModel::dismissFileConflict,
                onUndoChanges = viewModel::undoLastChanges,
                onKeepChanges = viewModel::keepLastChanges,
                onUndoFileChange = viewModel::undoFileChange,
                onKeepFileChange = viewModel::keepFileChange,
                onCreateChat = viewModel::createChat,
                onSwitchChat = viewModel::switchChat,
                onDeleteChat = viewModel::deleteChat,
                onDeleteChats = viewModel::deleteChats,
                onTerminalRun = viewModel::requestProjectTerminalCommand,
                onTerminalInput = viewModel::sendProjectTerminalInput,
                onTerminalInterrupt = viewModel::interruptProjectTerminalCommand,
                onTerminalPrepare = viewModel::prepareProjectTerminalCommand,
                onTerminalDraftConsumed = viewModel::consumeProjectTerminalDraft,
                onTerminalOpened = viewModel::openProjectTerminal,
                onTerminalStop = viewModel::stopProjectTerminalCommand,
                onTerminalClear = viewModel::clearProjectTerminal,
                onUseSuggestedProjectRoot = viewModel::useSuggestedProjectRoot,
                onExportProject = viewModel::exportActiveProject,
                onReaTarget = viewModel::reaTarget,
                onAddAttachments = viewModel::addChatAttachments,
                onRemoveAttachment = viewModel::removePendingAttachment,
                onOpenAttachment = viewModel::openChatAttachment,
                onBuildAndRunAndroid = viewModel::buildAndRunAndroidApp,
                onAndroidAction = viewModel::performAndroidAction,
                onProjectGitHubActionsOnly = viewModel::setProjectGitHubActionsOnly,
                onRebuildAndReinstall = viewModel::rebuildAndReinstallProject,
                onImportOriginalSigningKey = viewModel::importAndroidSigningKeyForBuilds,
                onExplicitLocalAndroidBuild = viewModel::buildAndroidLocallyWithSelectedKey,
                onExplicitCloudAndroidBuild = viewModel::buildAndroidOnGitHub,
                onPrepareFlutterCi = viewModel::prepareFlutterCiWorkflow,
                onRefreshAndroidDashboard = viewModel::refreshAndroidDashboard,
                onShareAndroidApk = viewModel::shareAndroidApk,
                onSaveAndroidApk = viewModel::saveAndroidApk,
                onOpenAndroidAppDetails = viewModel::openInstalledAndroidAppDetails,
                onUninstallAndroidApp = viewModel::uninstallAndroidApp,
                onOpenAndroidIssue = viewModel::openAndroidIssue,
                onAndroidHealthFix = viewModel::performAndroidHealthFix,
                onRefreshAndroidHealth = viewModel::refreshAndroidHealth,
                onStartAndroidLogcat = viewModel::startAndroidLogcat,
                onStopAndroidLogcat = viewModel::stopAndroidLogcat,
                onToggleAndroidLogcatPause = viewModel::toggleAndroidLogcatPause,
                onClearAndroidLogcat = viewModel::clearAndroidLogcat,
                onAndroidLogcatQuery = viewModel::setAndroidLogcatQuery,
                onAndroidLogcatLevel = viewModel::setAndroidLogcatLevel,
                onOpenAndroidLogLine = viewModel::openAndroidLogLine,
                onCancelAndroidBuild = viewModel::cancelAndroidBuild,
                onCleanAndroid = viewModel::cleanAndroidProject,
                onInstallAndroidTools = { viewModel.installDevStack(DevStack.ANDROID) },
                onInstallCloudApk = { viewModel.installCloudBuiltApk(false) },
                onDownloadCloudApk = viewModel::downloadCloudApk,
                onInstallCloudApkPath = { path -> viewModel.installCloudBuiltApk(false, path) },
                onDownloadCloudApkPath = { path -> viewModel.downloadCloudApk(path) },
                onRetryPendingCloudBuild = viewModel::retryPendingCloudBuild,
                onConfirmFirstApkRelease = viewModel::confirmFirstApkRelease,
                onReconnectGitHubForWorkflows = { viewModel.requestOpenSettings("GITHUB") },
                onSyncLatestCloudBuild = viewModel::syncLatestCloudBuild,
                onLoadCloudRunTimeline = viewModel::loadCloudRunTimeline,
                onLoadCloudStepLog = viewModel::loadCloudStepLog,
                onOpenCloudRun = viewModel::openCloudRun,
                onUpdateChatDraft = viewModel::updateChatDraft,
                onToggleSwarms = viewModel::toggleSwarm,
                onSaveSwarmConfig = viewModel::saveSwarmConfig,
            )
        }
        else -> navigationState.SaveableStateProvider("root") {
            // Blue is the dashboard's default only. Keep a user's explicit palette and
            // the existing Android/game/web workspace appearance intact.
            com.orqen.harness.ui.theme.OrqenTheme(
                state.themeMode, state.accentPalette ?: com.orqen.harness.ui.theme.AccentPalette(0x2A6FD6, 0x4FA3E3),
            ) {
                RootScreenHost(
                    state, viewModel, projectsListState,
                    onOpenSkills = { showSkills = true },
                    onOpenMcpServers = { showMcpServers = true },
                    onOpenGlobalCall = {
                        if (com.orqen.harness.voice.VoiceCallState.view.value.globalCallOnly() != null) revealGlobalCall++
                        else dialGlobalCall = true
                    },
                )
            }
        }
    }
        }
        // The floating control is a sibling drawn above destinations, not a row
        // that consumes status-bar or content space. Only the capsule handles input.
        liveGlobalCall?.let { call ->
            GlobalCallCapsule(call, Modifier.matchParentSize()) { revealGlobalCall++ }
        }
    }
    ChatCallButton(com.orqen.harness.voice.GLOBAL_CALL.key, initiallyOpen = dialGlobalCall,
        onShortcutHandled = { dialGlobalCall = false }, showTrigger = false, compactPanel = true,
        revealPanel = revealGlobalCall,
        modelSettings = viewModel.composerModelSettings(state, com.orqen.harness.voice.GLOBAL_CALL),
        providerPicker = viewModel.globalAssistantProviderPicker(state))
    liveGlobalCall?.let { AssistantReviewDialog(com.orqen.harness.voice.GLOBAL_CALL, it.id) }
    // Same typed review owner on every root/workspace destination; no duplicate dialog
    // when the Home and Chat composers are composed/disposed.
    AssistantReviewDialog(com.orqen.harness.voice.GLOBAL_TEXT, GlobalAssistantConversation.TURN_ID)
    // Repository setup can belong to the visible secondary project or to the explicit
    // project chosen in Settings. The title, button and local Git operation share that owner.
    state.repositoryDialogProject()?.let { project ->
        val suggestedName = project.name.lowercase()
            .replace(Regex("[^a-z0-9._-]+"), "-")
            .trim('-', '.', '_')
            .ifBlank { "orqen-project" }
        val setupOnly = state.projectRepositorySetup != null
        androidx.compose.runtime.key(project.id, project.rootPath, setupOnly) {
            CreateCloudRepositoryDialog(
                suggestedName = suggestedName,
                projectName = project.name.takeIf { setupOnly },
                busy = state.cloudRepositoryActionRunning,
                errorMessage = state.cloudRepositoryDialogMessage,
                githubStatus = state.githubAuthStatus,
                githubLogin = state.githubLogin,
                githubMessage = state.githubMessage,
                githubUserCode = state.githubUserCode,
                repositories = state.githubRepositories,
                repositoriesLoading = state.githubRepositoriesLoading,
                onConnect = viewModel::startGitHubLogin,
                onRefresh = viewModel::refreshGitHubRepositories,
                onLink = { input -> viewModel.linkExistingCloudRepository(project.id, input) },
                onCreate = { name, private -> viewModel.createCloudRepository(project.id, name, private) },
                onDismiss = viewModel::dismissCloudRepositoryDialog,
                onOpenSettings = if (setupOnly && (state.workspaceVisible || state.readOnlyProject != null)) ({
                    viewModel.dismissCloudRepositoryDialog()
                    if (state.readOnlyProject != null) viewModel.closeReadOnlyProject()
                    viewModel.requestOpenSettings("GITHUB")
                }) else null,
            )
        }
    }

}

@Composable
private fun PermissionApprovalDialog(
    pending: PendingPermission,
    onApprovePermission: (Boolean) -> Unit,
    onDenyPermission: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDenyPermission,
        title = { Text(stringResource(R.string.perm_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.perm_dialog_message, pending.request.detail),
                    fontSize = 13.sp,
                )
                Text(
                    stringResource(
                        when (pending.reason) {
                            com.orqen.harness.runtime.PermissionReason.MODE_CONFIRM_ALL -> R.string.perm_reason_confirm_all
                            com.orqen.harness.runtime.PermissionReason.MODE_CONFIRM_RISKY -> R.string.perm_reason_confirm_risky
                            com.orqen.harness.runtime.PermissionReason.MODE_DANGEROUS_COMMAND -> R.string.perm_reason_dangerous
                            com.orqen.harness.runtime.PermissionReason.MODE_FILE_DELETE -> R.string.perm_reason_delete
                            com.orqen.harness.runtime.PermissionReason.PACKAGE_INSTALL_ALWAYS_ASKS -> R.string.perm_reason_install
                            else -> R.string.perm_reason_confirm_risky
                        },
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onApprovePermission(false) }) {
                Text(stringResource(R.string.perm_allow))
            }
        },
        dismissButton = {
            TextButton(onClick = onDenyPermission) { Text(stringResource(R.string.perm_deny)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AntigravityOnboardingScreen(
    state: AppUiState,
    currentLanguageCode: String,
    onSetLanguage: (String) -> Unit,
    onStartLogin: () -> Unit,
    onCancelLogin: () -> Unit,
    onSubmitCode: (String) -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit,
    onSelectAgent: (AgentKind) -> Unit,
    onToggleTheme: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var code by remember { mutableStateOf("") }
    var showAgentPicker by rememberSaveable { mutableStateOf(false) }
    if (showAgentPicker) {
        AgentSwitchSheet(
            selected = AgentKind.ANTIGRAVITY,
            onSelect = { agent ->
                showAgentPicker = false
                onSelectAgent(agent)
            },
            onDismiss = { showAgentPicker = false },
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ws_agy_setup_title)) },
                actions = {
                    LanguagePickerAction(currentLanguageCode, onSetLanguage)
                    IconButton(onClick = onToggleTheme) { Icon(Icons.Default.DarkMode, stringResource(R.string.theme_toggle)) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.ws_agy_connect_google), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.ws_agy_connect_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (state.antigravityAuth.status) {
                AntigravityAuthStatus.SIGNED_OUT, AntigravityAuthStatus.ERROR -> {
                    state.antigravityAuth.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button(onClick = onStartLogin, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text(stringResource(if (state.antigravityAuth.canRecheck) R.string.agy_recheck_signin
                            else R.string.agent_google_signin))
                    }
                }
                AntigravityAuthStatus.STARTING -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.ws_agy_starting_login))
                }
                AntigravityAuthStatus.COMPLETING -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(state.antigravityAuth.message ?: stringResource(R.string.ws_agy_completing_signin))
                }
                AntigravityAuthStatus.AWAITING_CODE -> {
                    state.antigravityAuth.message?.let { Text(it) }
                    state.antigravityAuth.authorizationUrl?.let { url ->
                        AntigravityOpenBrowserButton(url)
                        OutlinedButton(
                            onClick = { clipboard.setText(AnnotatedString(url)) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.ContentCopy, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.ws_agy_copy_signin_url))
                        }
                    }
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text(stringResource(R.string.ws_agy_authorization_code)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onSubmitCode(code); code = "" },
                        enabled = code.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.ws_agy_complete_signin)) }
                }
                AntigravityAuthStatus.SIGNED_IN -> {
                    Surface(color = OrqenTeal.copy(alpha = 0.12f), shape = RoundedCornerShape(14.dp)) {
                        Text(
                            state.antigravityAuth.accountEmail?.let { stringResource(R.string.ws_agy_connected_as, it) } ?: stringResource(R.string.ws_agy_google_connected),
                            Modifier.fillMaxWidth().padding(16.dp),
                            color = OrqenTeal,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text(stringResource(R.string.action_continue))
                    }
                }
            }
            if (com.orqen.harness.runtime.isPendingAntigravitySignIn(state.antigravityAuth.status)) {
                AntigravityCancelLoginButton(onCancelLogin)
            }

            OnboardingSecondaryActions(onChangeAgent = { showAgentPicker = true }, onSkip = onSkip)
            Surface(color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f), shape = RoundedCornerShape(14.dp)) {
                Text(
                    stringResource(R.string.ws_agy_auto_approval_warning),
                    Modifier.fillMaxWidth().padding(14.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InitialLanguageSetupScreen(
    currentLanguageCode: String,
    themeMode: AppThemeMode = AppThemeMode.DARK,
    onToggleTheme: () -> Unit = {},
    onSelectLanguage: (String) -> Unit,
    onContinue: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandMark(compact = true)
                        Spacer(Modifier.width(9.dp))
                        Text("Orqen", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            if (themeMode == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = stringResource(R.string.theme_toggle),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(44.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        stringResource(R.string.language_welcome_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.language_welcome_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(20.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column {
                    AppLanguage.entries.forEachIndexed { index, lang ->
                        val isSelected = (currentLanguageCode == lang.code) ||
                            (currentLanguageCode.isBlank() && lang == AppLanguage.SYSTEM)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLanguage(lang.code) }
                                .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (lang == AppLanguage.SYSTEM) {
                                        stringResource(R.string.language_system_default)
                                    } else {
                                        lang.nativeName
                                    },
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 15.sp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                if (lang != AppLanguage.SYSTEM) {
                                    Text(
                                        text = lang.displayName,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = stringResource(R.string.ws_selected),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (index != AppLanguage.entries.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    stringResource(R.string.action_continue),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                )
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun LanguagePickerAction(
    currentLanguageCode: String,
    onSelectLanguage: (String) -> Unit,
) {
    var showLanguageDialog by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { showLanguageDialog = true }) {
        Icon(
            Icons.Default.Language,
            contentDescription = stringResource(R.string.language_choose_title),
        )
    }
    if (showLanguageDialog) {
        LanguagePickerDialog(
            currentLanguageCode = currentLanguageCode,
            onSelectLanguage = {
                onSelectLanguage(it)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false },
        )
    }
}

@Composable
private fun LanguagePickerDialog(
    currentLanguageCode: String,
    onSelectLanguage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Language, contentDescription = null) },
        title = { Text(stringResource(R.string.language_choose_title)) },
        text = {
            Column {
                AppLanguage.entries.forEach { language ->
                    val selected = AppLanguage.fromCode(currentLanguageCode) == language
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectLanguage(language.code) }
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                else Color.Transparent,
                                RoundedCornerShape(10.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (language == AppLanguage.SYSTEM) stringResource(R.string.language_system_default)
                            else language.nativeName,
                            modifier = Modifier.weight(1f),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        if (selected) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackgroundTaskSetupScreen(
    currentLanguageCode: String = "system",
    onSetLanguage: (String) -> Unit = {},
    themeMode: AppThemeMode = AppThemeMode.DARK,
    onToggleTheme: () -> Unit = {},
    onContinue: () -> Unit,
) {
    val context = LocalContext.current
    val powerManager = context.getSystemService(PowerManager::class.java)
    fun notificationsAllowed(): Boolean {
        val runtimeGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        return runtimeGranted && androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    fun batteryUnrestricted(): Boolean = powerManager.isIgnoringBatteryOptimizations(context.packageName)

    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    var notificationGranted by remember { mutableStateOf(notificationsAllowed()) }
    var batteryGranted by remember { mutableStateOf(batteryUnrestricted()) }
    var notificationDenied by rememberSaveable { mutableStateOf(false) }
    var taskProtectionConfirmed by rememberSaveable { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationGranted = notificationsAllowed()
        notificationDenied = !granted
        if (notificationGranted) currentStep = 1
    }
    val notificationSettingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        notificationGranted = notificationsAllowed()
        if (notificationGranted) currentStep = 1
    }
    val batteryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        batteryGranted = batteryUnrestricted()
        if (batteryGranted) currentStep = 2
    }

    LaunchedEffect(Unit) {
        notificationGranted = notificationsAllowed()
        batteryGranted = batteryUnrestricted()
    }

    val currentIcon = when (currentStep) {
        0 -> Icons.Default.Notifications
        1 -> Icons.Default.BatterySaver
        else -> Icons.Default.Shield
    }
    val currentTitle = when (currentStep) {
        0 -> stringResource(R.string.bg_notifications_title)
        1 -> stringResource(R.string.bg_reliability_title)
        else -> stringResource(R.string.bg_protection_title)
    }
    val currentDescription = when (currentStep) {
        0 -> stringResource(R.string.bg_notifications_desc)
        1 -> stringResource(R.string.bg_reliability_desc)
        else -> stringResource(R.string.bg_protection_desc)
    }
    val currentPrivacyNote = when (currentStep) {
        0 -> stringResource(R.string.bg_notifications_privacy)
        1 -> stringResource(R.string.bg_reliability_privacy)
        else -> stringResource(R.string.bg_protection_privacy)
    }
    val currentGranted = when (currentStep) {
        0 -> notificationGranted
        1 -> batteryGranted
        else -> taskProtectionConfirmed
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandMark(compact = true)
                        Spacer(Modifier.width(9.dp))
                        Text("Orqen", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    LanguagePickerAction(currentLanguageCode, onSetLanguage)
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            if (themeMode == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = stringResource(R.string.theme_toggle),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.bg_setup_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.bg_setup_subtitle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(18.dp))
            StepDots(currentStep)
            Spacer(Modifier.height(18.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column {
                    PermissionSummaryRow(Icons.Default.Notifications, stringResource(R.string.bg_step_notifications), notificationGranted, currentStep == 0)
                    HorizontalDivider(modifier = Modifier.padding(start = 58.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    PermissionSummaryRow(Icons.Default.BatterySaver, stringResource(R.string.bg_step_background), batteryGranted, currentStep == 1)
                    HorizontalDivider(modifier = Modifier.padding(start = 58.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    PermissionSummaryRow(Icons.Default.Shield, stringResource(R.string.bg_step_task_protection), taskProtectionConfirmed, currentStep == 2)
                }
            }

            Spacer(Modifier.height(14.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(40.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(currentIcon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.bg_step_indicator, currentStep + 1, 3), color = MaterialTheme.colorScheme.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                            Text(currentTitle, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (currentGranted) Icon(Icons.Default.Check, stringResource(R.string.bg_status_granted), tint = OrqenTeal)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(currentDescription, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.Shield, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(currentPrivacyNote, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = {
                            when (currentStep) {
                                0 -> when {
                                    notificationGranted -> currentStep = 1
                                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        context.applicationInfo.targetSdkVersion >= Build.VERSION_CODES.TIRAMISU &&
                                        !notificationDenied -> {
                                        RuntimeExecutionService.ensureNotificationChannels(context)
                                        RuntimeSetupService.ensureNotificationChannel(context)
                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    else -> notificationSettingsLauncher.launch(
                                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(
                                            Settings.EXTRA_APP_PACKAGE,
                                            context.packageName,
                                        ),
                                    )
                                }
                                1 -> if (batteryGranted) {
                                    currentStep = 2
                                } else {
                                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    runCatching { batteryLauncher.launch(intent) }
                                        .onFailure {
                                            batteryLauncher.launch(
                                                Intent(
                                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                    Uri.parse("package:${context.packageName}"),
                                                ),
                                            )
                                        }
                                }
                                else -> {
                                    taskProtectionConfirmed = true
                                    onContinue()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(13.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        Text(
                            when (currentStep) {
                                0 -> if (notificationGranted) stringResource(R.string.action_next) else if (notificationDenied) stringResource(R.string.bg_notifications_settings) else stringResource(R.string.bg_notifications_allow)
                                1 -> if (batteryGranted) stringResource(R.string.action_next) else stringResource(R.string.bg_reliability_settings)
                                else -> stringResource(R.string.bg_protection_enable)
                            },
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(18.dp))
                    }
                    if (currentStep < 2 && !currentGranted) {
                        TextButton(
                            onClick = { currentStep += 1 },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (currentStep == 0) stringResource(R.string.bg_notifications_skip) else stringResource(R.string.bg_reliability_skip))
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.bg_setup_footer),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun PermissionSummaryRow(
    icon: ImageVector,
    title: String,
    complete: Boolean,
    active: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            null,
            tint = if (active) MaterialTheme.colorScheme.primary else if (complete) OrqenTeal else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
        )
        when {
            complete -> Icon(Icons.Default.Check, stringResource(R.string.bg_status_granted), tint = OrqenTeal, modifier = Modifier.size(18.dp))
            active -> Text(stringResource(R.string.bg_status_required), color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            else -> Text(stringResource(R.string.bg_status_next), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}

private data class DevStackVisuals(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val accentColor: Color,
    val tag: String,
)

private fun getDevStackVisuals(stack: DevStack): DevStackVisuals = when (stack) {
    DevStack.WEB -> DevStackVisuals(
        icon = Icons.Default.Language,
        accentColor = Color(0xFF38BDF8),
        tag = "HTML · CSS · JS · TS",
    )
    DevStack.PYTHON -> DevStackVisuals(
        icon = Icons.Default.Terminal,
        accentColor = Color(0xFFFBBF24),
        tag = "python3 + pip + venv",
    )
    DevStack.ANDROID -> DevStackVisuals(
        icon = Icons.Default.Android,
        accentColor = Color(0xFF4ADE80),
        tag = "OpenJDK build tools",
    )
    DevStack.CPP -> DevStackVisuals(
        icon = Icons.Default.Memory,
        accentColor = Color(0xFFA78BFA),
        tag = "gcc + g++ + cmake",
    )
    DevStack.PHP -> DevStackVisuals(
        icon = Icons.Default.Dns,
        accentColor = Color(0xFF818CF8),
        tag = "php-cli + Composer",
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuntimeSetupPromptScreen(
    selectedStacks: Set<DevStack>,
    selectedAgent: AgentKind = AgentKind.CLAUDE_CODE,
    themeMode: AppThemeMode = AppThemeMode.DARK,
    currentLanguageCode: String = "system",
    onSetLanguage: (String) -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onToggleStack: (DevStack) -> Unit,
    onSelectAgent: (AgentKind) -> Unit = {},
    onDownload: () -> Unit,
) {
    val context = LocalContext.current
    val activityManager = context.getSystemService(ActivityManager::class.java)
    val memoryInfo = remember { ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo) }
    val totalRamGb = memoryInfo.totalMem.toDouble() / 1_073_741_824.0
    val totalRamLabel = String.format(java.util.Locale.US, "%.1f", totalRamGb)
    val arm64 = supportsArm64Runtime(Build.SUPPORTED_ABIS, System.getProperty("os.arch"))
    // Android reports usable physical memory after hardware/GPU reservations.
    // RAM is therefore informational; it must not reject nominal 4 GB phones.
    val compatible = arm64

    var currentStep by remember { mutableIntStateOf(0) }
    val setupScrollState = rememberScrollState()

    LaunchedEffect(currentStep) {
        setupScrollState.scrollTo(0)
    }

    if (currentStep > 0) {
        BackHandler { currentStep = 0 }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandMark(compact = true)
                        Spacer(Modifier.width(9.dp))
                        Text("Orqen", fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    if (currentStep > 0) {
                        IconButton(onClick = { currentStep = 0 }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                        }
                    }
                },
                actions = {
                    LanguagePickerAction(currentLanguageCode, onSetLanguage)
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            if (themeMode == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = stringResource(R.string.theme_toggle),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 22.dp)
                .verticalScroll(setupScrollState),
        ) {
            Spacer(Modifier.height(8.dp))

            if (currentStep == 0) {
                // Step 0: Device Compatibility & Verification
                Text(
                    text = stringResource(R.string.runtime_setup_device_check_badge),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.runtime_setup_device_ready_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.runtime_setup_device_ready_desc),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )

                Spacer(Modifier.height(20.dp))

                // Hardware & Compatibility Specs Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Speed,
                                    null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        stringResource(R.string.runtime_setup_sys_compat),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        if (compatible) stringResource(R.string.runtime_setup_device_ready) else stringResource(R.string.runtime_setup_device_unsupported),
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (compatible) OrqenTeal.copy(alpha = 0.15f) else MaterialTheme.colorScheme.error.copy(alpha = 0.15f),
                                border = BorderStroke(0.5.dp, if (compatible) OrqenTeal.copy(alpha = 0.35f) else MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                            ) {
                                Text(
                                    text = if (compatible) stringResource(R.string.runtime_setup_status_ready) else stringResource(R.string.runtime_setup_status_unsupported),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (compatible) OrqenTeal else MaterialTheme.colorScheme.error,
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), thickness = 1.dp)

                        SpecRow(
                            icon = Icons.Default.Memory,
                            label = stringResource(R.string.runtime_setup_memory_ram),
                            value = stringResource(R.string.runtime_setup_ram_usable, totalRamLabel),
                            statusOk = true,
                        )

                        SpecRow(
                            icon = Icons.Default.Code,
                            label = stringResource(R.string.runtime_setup_processor),
                            value = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
                            statusOk = arm64,
                        )

                        SpecRow(
                            icon = Icons.Default.Storage,
                            label = stringResource(R.string.runtime_setup_download_req),
                            value = stringResource(R.string.runtime_setup_download_range),
                            statusOk = true,
                        )
                        Text(
                            stringResource(R.string.runtime_setup_download_based_on_tools),
                            modifier = Modifier.padding(start = 26.dp),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // A fresh install can bring back a previous install's data before setup.
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            stringResource(R.string.backup_restore_on_setup_desc),
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        BackupRestoreSection(busy = false, compact = true)
                    }
                }

                Spacer(Modifier.height(20.dp))

                Button(
                    onClick = { currentStep = 1 },
                    enabled = compatible,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = if (compatible) stringResource(R.string.runtime_setup_continue_to_tools) else stringResource(R.string.runtime_setup_device_not_supported),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.runtime_setup_change_tools_later),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    stringResource(R.string.runtime_setup_toolchain_badge),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.runtime_setup_choose_tools_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.runtime_setup_choose_tools_desc),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )

                Spacer(Modifier.height(18.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Terminal, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (BuildConfig.OFFLINE_RUNTIME_BUNDLES) stringResource(R.string.runtime_setup_core_runtime) else stringResource(R.string.runtime_setup_core_runtime_download),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                            )
                            Text("Ubuntu  ·  Node.js  ·  npm  ·  Git", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                        Icon(Icons.Default.Check, stringResource(R.string.tools_included), tint = OrqenTeal, modifier = Modifier.size(20.dp))
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.runtime_setup_coding_agent_badge), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
                Spacer(Modifier.height(8.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column {
                        AgentKind.entries.forEachIndexed { index, agent ->
                            AgentChoiceRow(
                                agent = agent,
                                title = stringResource(agent.titleRes()),
                                subtitle = stringResource(agent.subtitleRes()),
                                recommendedLabel = stringResource(R.string.agent_recommended),
                                selected = selectedAgent == agent,
                                onClick = { onSelectAgent(agent) },
                            )
                            if (index != AgentKind.entries.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 62.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                )
                            }
                        }
                    }
                }
                Text(
                    stringResource(R.string.runtime_setup_coding_agent_note),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
                )

                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.runtime_setup_optional_toolchains_badge), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.9.sp)
                Spacer(Modifier.height(8.dp))

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column {
                        DevStack.entries.forEachIndexed { index, stack ->
                            DevStackChoiceRow(
                                stack = stack,
                                selected = stack == DevStack.WEB || stack in selectedStacks,
                                locked = stack == DevStack.WEB,
                                onClick = { onToggleStack(stack) },
                            )
                            if (index != DevStack.entries.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(start = 62.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Storage, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        toolchainDownloadSummary(selectedStacks, selectedAgent),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                    )
                }
                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = onDownload,
                    enabled = compatible,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (compatible) stringResource(R.string.runtime_setup_install_btn) else stringResource(R.string.runtime_setup_device_not_supported),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                        )
                        if (compatible) {
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}

private const val CORE_RUNTIME_DOWNLOAD_MB = 69
private const val CLAUDE_RUNTIME_DOWNLOAD_MB = 72
private const val DSH_RUNTIME_DOWNLOAD_MB = 27
private const val AGY_RUNTIME_DOWNLOAD_MB = 40
private const val PYTHON_RUNTIME_DOWNLOAD_MB = 55
private const val ANDROID_RUNTIME_DOWNLOAD_MB = 570

@Composable
private fun setupTimeEstimate(selected: Set<DevStack>): String {
    var minimumMinutes = 3
    var maximumMinutes = 5
    if (DevStack.PYTHON in selected) {
        minimumMinutes += 1
        maximumMinutes += 2
    }
    if (DevStack.ANDROID in selected) {
        minimumMinutes += 7
        maximumMinutes += 10
    }
    if (DevStack.CPP in selected) {
        minimumMinutes += 3
        maximumMinutes += 5
    }
    if (DevStack.PHP in selected) {
        minimumMinutes += 2
        maximumMinutes += 4
    }
    return stringResource(R.string.setup_time_minutes, minimumMinutes, maximumMinutes)
}

@Composable
private fun stackDownloadLabel(stack: DevStack): String = when {
    stack == DevStack.WEB -> " · " + stringResource(R.string.ws_stack_included)
    BuildConfig.OFFLINE_RUNTIME_BUNDLES && stack in setOf(DevStack.PYTHON, DevStack.ANDROID) -> " · " + stringResource(R.string.ws_stack_included)
    !BuildConfig.OFFLINE_RUNTIME_BUNDLES && stack == DevStack.PYTHON -> " · 55 MB"
    !BuildConfig.OFFLINE_RUNTIME_BUNDLES && stack == DevStack.ANDROID -> " · 570 MB"
    else -> ""
}

@Composable
private fun toolchainDownloadSummary(selected: Set<DevStack>, agent: AgentKind): String {
    if (BuildConfig.OFFLINE_RUNTIME_BUNDLES) return stringResource(R.string.ws_bundles_included_offline)
    val total = CORE_RUNTIME_DOWNLOAD_MB +
        when (agent) {
            AgentKind.CLAUDE_CODE -> CLAUDE_RUNTIME_DOWNLOAD_MB
            AgentKind.DEEPSEEK_HARNESS -> DSH_RUNTIME_DOWNLOAD_MB
            AgentKind.ANTIGRAVITY -> AGY_RUNTIME_DOWNLOAD_MB
        } +
        (if (DevStack.PYTHON in selected) PYTHON_RUNTIME_DOWNLOAD_MB else 0) +
        (if (DevStack.ANDROID in selected) ANDROID_RUNTIME_DOWNLOAD_MB else 0)
    val laterPackages = selected.intersect(setOf(DevStack.CPP, DevStack.PHP))
    val downloadText = stringResource(R.string.ws_download_total_mb, total)
    val laterText = stringResource(R.string.ws_download_c_php_later)
    val wifiText = stringResource(R.string.ws_download_wifi_recommended)
    return buildString {
        append(downloadText)
        if (laterPackages.isNotEmpty()) append(" · ").append(laterText)
        if (total >= 500) append(" · ").append(wifiText)
    }
}

@Composable
private fun DevStackChoiceRow(
    stack: DevStack,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
) {
    val visuals = getDevStackVisuals(stack)
    val conciseDescription = when (stack) {
        DevStack.WEB -> stringResource(R.string.ws_stack_desc_web)
        DevStack.PYTHON -> stringResource(R.string.ws_stack_desc_python)
        DevStack.ANDROID -> stringResource(R.string.ws_stack_desc_android)
        DevStack.CPP -> stringResource(R.string.ws_stack_desc_cpp)
        DevStack.PHP -> stringResource(R.string.ws_stack_desc_php)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(enabled = !locked, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(visuals.icon, null, tint = visuals.accentColor, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stack.localizedLabel() + stackDownloadLabel(stack),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(1.dp))
            Text(conciseDescription, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(21.dp)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(6.dp))
                .border(
                    1.5.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(6.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(Icons.Default.Check, stringResource(R.string.ws_selected), tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun AgentChoiceRow(
    agent: AgentKind,
    title: String,
    subtitle: String,
    recommendedLabel: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = when (agent) {
        AgentKind.CLAUDE_CODE -> Color(0xFFD97757)
        AgentKind.DEEPSEEK_HARNESS -> Color(0xFF4D6BFE)
        AgentKind.ANTIGRAVITY -> Color(0xFF4285F4)
    }
    val mark = when (agent) {
        AgentKind.CLAUDE_CODE -> "CC"
        AgentKind.DEEPSEEK_HARNESS -> "DS"
        AgentKind.ANTIGRAVITY -> "AG"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(accent.copy(alpha = 0.15f), RoundedCornerShape(10.dp))
                .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(mark, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
                if (agent == AgentKind.DEEPSEEK_HARNESS) {
                    Spacer(Modifier.width(7.dp))
                    Surface(
                        color = OrqenEmerald.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                    ) {
                        Text(
                            recommendedLabel,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            color = OrqenEmerald,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            Spacer(Modifier.height(1.dp))
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(1.dp))
            Text(agent.downloadNote, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(21.dp)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(9.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgentSwitchSheet(
    selected: AgentKind,
    onSelect: (AgentKind) -> Unit,
    onDismiss: () -> Unit,
) {
    // Resolve text before entering ModalBottomSheet. Dialog windows can expose
    // the activity's base resources instead of our dynamically localized context.
    val localizedContext = LocalContext.current
    val sheetTitle = localizedContext.getString(R.string.agent_choose_title)
    val sheetDescription = localizedContext.getString(R.string.agent_choose_desc)
    val recommendedLabel = localizedContext.getString(R.string.agent_recommended)
    val agentLabels = AgentKind.entries.associateWith { agent ->
        localizedContext.getString(agent.titleRes()) to
            localizedContext.getString(agent.subtitleRes())
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                sheetTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                sheetDescription,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(16.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column {
                    AgentKind.entries.forEachIndexed { index, agent ->
                        val labels = agentLabels.getValue(agent)
                        AgentChoiceRow(
                            agent = agent,
                            title = labels.first,
                            subtitle = labels.second,
                            recommendedLabel = recommendedLabel,
                            selected = agent == selected,
                            onClick = { onSelect(agent) },
                        )
                        if (index != AgentKind.entries.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 62.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SpecRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    statusOk: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (statusOk) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun localizeRuntimeMessage(message: String): String {
    val trimmed = message.trim().removePrefix("• ").removePrefix("- ").removePrefix("$ ").trim()
    return when {
        trimmed.startsWith("Downloading ") && trimmed.endsWith(" bundle") -> {
            val name = trimmed.removePrefix("Downloading ").removeSuffix(" bundle")
            stringResource(R.string.runtime_msg_downloading_bundle, name)
        }
        trimmed.startsWith("Loading ") && trimmed.endsWith(" bundle") -> {
            val name = trimmed.removePrefix("Loading ").removeSuffix(" bundle")
            stringResource(R.string.runtime_msg_loading_bundle, name)
        }
        trimmed.equals("Preparing the private development runtime", ignoreCase = true) ||
            trimmed.contains("Preparing the private development runtime", ignoreCase = true) -> {
            stringResource(R.string.runtime_msg_preparing_runtime)
        }
        trimmed.startsWith("Verifying and unpacking the ") -> {
            val name = trimmed.removePrefix("Verifying and unpacking the ").removeSuffix(" runtime")
            stringResource(R.string.runtime_msg_verifying_unpacking, name)
        }
        trimmed.endsWith(" tools installed") -> {
            val name = trimmed.removeSuffix(" tools installed")
            stringResource(R.string.runtime_msg_tools_installed, name)
        }
        trimmed.equals("Checking private runtime files", ignoreCase = true) -> {
            stringResource(R.string.runtime_msg_checking_files)
        }
        trimmed.equals("Preparing the Android runtime bridge", ignoreCase = true) -> {
            stringResource(R.string.runtime_msg_preparing_bridge)
        }
        trimmed.equals("Private runtime is ready", ignoreCase = true) -> {
            stringResource(R.string.runtime_msg_runtime_ready)
        }
        // Default RuntimeSetupSnapshot message, created before any localized progress arrives.
        trimmed.equals("Preparing your private coding workspace", ignoreCase = true) -> {
            stringResource(R.string.rt_setup_preparing_workspace)
        }
        trimmed.equals("Setup complete", ignoreCase = true) -> {
            stringResource(R.string.runtime_msg_setup_complete)
        }
        trimmed.contains("Resuming Orqen setup", ignoreCase = true) -> {
            stringResource(R.string.runtime_msg_resuming_setup)
        }
        trimmed.startsWith("Downloading ") && !trimmed.startsWith("Downloading: ") -> {
            val rest = trimmed.removePrefix("Downloading ")
            stringResource(R.string.runtime_msg_downloading_generic, rest)
        }
        trimmed.startsWith("Installing ") -> {
            val rest = trimmed.removePrefix("Installing ")
            stringResource(R.string.runtime_msg_installing_generic, rest)
        }
        else -> message
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun RuntimeInstallationScreen(
    state: AppUiState,
    themeMode: AppThemeMode = AppThemeMode.DARK,
    onToggleTheme: () -> Unit = {},
) {
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandMark(compact = true)
                        Spacer(Modifier.width(9.dp))
                        Text(stringResource(R.string.setup_orqen), fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            if (themeMode == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = stringResource(R.string.theme_toggle),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            StepDots(0)
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.bg_step_indicator, 1, 3),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = OrqenEmerald,
                    letterSpacing = 1.1.sp,
                )
                Spacer(Modifier.weight(1f))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(50),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Shield, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.setup_local_badge), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.setup_build_workspace),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(42.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    localizeRuntimeMessage(state.startupMessage),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(14.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.setup_installation_progress), color = MaterialTheme.colorScheme.onSurface, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.weight(1f))
                        Text("${(state.startupProgress * 100).toInt()}%", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { state.startupProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth().height(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.setup_estimated_time, setupTimeEstimate(state.selectedDevStacks)),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.5.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        state.startupBytes?.let { (downloaded, total) ->
                            Text(
                                "${formatMegabytes(downloaded)} / ${formatMegabytes(total)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            SetupLogPanel(
                logs = state.startupLogs.ifEmpty { listOf("$ ${state.startupMessage}") },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.setup_background_note),
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun StartupLoadingScreen() {
    // The platform starting window uses the same neutral backdrop but no foreground icon.
    // Keep branding and progress together in a single in-app frame.
    val startupStatusLabel = stringResource(R.string.startup_msg_setting_up)
    Box(
        modifier = Modifier.fillMaxSize().background(colorResource(R.color.orqen_splash_background)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_orqen_mark),
                contentDescription = null,
                modifier = Modifier.size(72.dp),
                tint = Color.White,
            )
            Text(
                stringResource(R.string.app_name), color = Color.White,
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
            )
            Text(
                startupStatusLabel,
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            AnimatedThinkingDots(dotColor = Color.White.copy(alpha = 0.70f))
        }
    }
}

@Composable
private fun WorkspaceLaunchExperience(state: AppUiState) {
    val pulseTransition = rememberInfiniteTransition(label = "workspace launch")
    val glow by pulseTransition.animateFloat(
        initialValue = 0.18f,
        targetValue = 0.48f,
        animationSpec = infiniteRepeatable(
            animation = keyframes { durationMillis = 1_400 },
            repeatMode = RepeatMode.Reverse,
        ),
        label = "workspace glow",
    )
    val agentVersion = state.installedAgentVersions[state.agentKind]
    val agentReady = state.startupMessage.contains("ready", ignoreCase = true) || state.startupProgress >= 0.75f

    Text(
        stringResource(R.string.workspace_launch_badge),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.35.sp,
    )
    Spacer(Modifier.height(10.dp))
    Text(
        stringResource(R.string.workspace_launch_title),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(7.dp))
    Text(
        stringResource(R.string.workspace_launch_desc),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    )
    Spacer(Modifier.height(22.dp))

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        tonalElevation = 3.dp,
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(58.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = glow), RoundedCornerShape(18.dp))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(27.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        state.agentKind.localizedTitle(),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        agentVersion?.let { stringResource(R.string.ws_launch_verified_cli, it) } ?: stringResource(R.string.ws_launch_connecting_agent),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                    )
                }
                Surface(
                    color = OrqenTeal.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, OrqenTeal.copy(alpha = 0.3f)),
                ) {
                    Text(
                        if (agentReady) stringResource(R.string.ws_launch_badge_ready) else stringResource(R.string.ws_launch_badge_starting),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        color = OrqenTeal,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            LaunchStatusRow(Icons.Default.Shield, stringResource(R.string.ws_launch_private_linux), stringResource(R.string.agent_status_verified), complete = true)
            Spacer(Modifier.height(13.dp))
            LaunchStatusRow(Icons.Default.Terminal, state.agentKind.localizedTitle(), if (agentReady) stringResource(R.string.runtime_setup_status_ready) else stringResource(R.string.ws_launch_connecting), complete = agentReady)
            Spacer(Modifier.height(13.dp))
            LaunchStatusRow(Icons.Default.Folder, stringResource(R.string.ws_launch_project_workspace), stringResource(R.string.ws_launch_restoring), complete = false)
        }
    }

    Spacer(Modifier.height(16.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(17.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(11.dp))
        Text(
            state.startupMessage,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Spacer(Modifier.height(12.dp))
    Text(
        stringResource(R.string.workspace_launch_footer),
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        fontSize = 10.5.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun LaunchStatusRow(icon: ImageVector, label: String, status: String, complete: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(28.dp)
                .background(
                    if (complete) OrqenTeal.copy(alpha = 0.11f) else MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(9.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (complete) Icons.Default.Check else icon,
                contentDescription = null,
                tint = if (complete) OrqenTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(label, modifier = Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Text(
            status,
            color = if (complete) OrqenTeal else MaterialTheme.colorScheme.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun SetupLogPanel(logs: List<String>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var followLatest by rememberSaveable { mutableStateOf(true) }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(logs.size, logs.lastOrNull()) {
        if (expanded && followLatest) {
            delay(20)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }
    LaunchedEffect(scrollState.isScrollInProgress) {
        if (!scrollState.isScrollInProgress && expanded) {
            followLatest = scrollState.maxValue - scrollState.value < 32
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Terminal,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (expanded) stringResource(R.string.setup_live_terminal) else localizeRuntimeMessage(logs.lastOrNull().orEmpty()),
                    modifier = Modifier.weight(1f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) stringResource(R.string.ws_setup_collapse_details) else stringResource(R.string.ws_setup_expand_details),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (expanded) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 170.dp)
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    logs.forEach { line ->
                        Text(
                            text = localizeRuntimeMessage(line),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = "▌",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (!followLatest) {
                    TextButton(
                        onClick = {
                            followLatest = true
                            scope.launch { scrollState.animateScrollTo(scrollState.maxValue) }
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) { Text(stringResource(R.string.ws_jump_to_latest)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartupErrorScreen(
    message: String?,
    isOffline: Boolean,
    logs: List<String>,
    themeMode: AppThemeMode = AppThemeMode.DARK,
    onToggleTheme: () -> Unit = {},
    onRetry: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BrandMark(compact = true)
                        Spacer(Modifier.width(9.dp))
                        Text("Orqen", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            if (themeMode == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = stringResource(R.string.theme_toggle),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Default.Warning, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.height(20.dp))
            Text(
                if (isOffline) stringResource(R.string.ws_error_offline) else stringResource(R.string.ws_error_start_failed),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                message ?: stringResource(R.string.ws_error_try_again_msg),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (logs.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(logs.joinToString("\n")))
                        Toast.makeText(context, context.getString(R.string.ws_setup_log_copied), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.ws_copy_setup_logs))
                }
            }
            Spacer(Modifier.height(24.dp))
            if (isOffline) {
                Button(
                    onClick = {
                        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            Settings.Panel.ACTION_INTERNET_CONNECTIVITY
                        } else {
                            Settings.ACTION_WIRELESS_SETTINGS
                        }
                        context.startActivity(Intent(action))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.ws_open_internet_settings))
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.ws_try_again))
                }
            } else {
                Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ws_try_again)) }
            }
        }
    }
}

private fun formatMegabytes(bytes: Long): String = "%.1f MB".format(bytes / 1_048_576.0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RootScreenHost(
    state: AppUiState,
    viewModel: MainViewModel,
    projectsListState: LazyListState,
    onOpenSkills: () -> Unit,
    onOpenMcpServers: () -> Unit,
    onOpenGlobalCall: () -> Unit,
) {
    var screen by rememberSaveable { mutableStateOf(RootScreen.HOME) }
    var lastTab by rememberSaveable { mutableStateOf(RootScreen.HOME) }
    var providersOrigin by rememberSaveable { mutableStateOf(RootScreen.SETTINGS) }
    fun navigate(destination: RootScreen) {
        if (destination == RootScreen.AGENT && screen != destination) providersOrigin = screen
        if (destination in rootTabs) lastTab = destination
        else if (screen in rootTabs) lastTab = screen
        screen = destination
    }
    fun back() { navigate(rootBack(screen, lastTab, providersOrigin)) }
    BackHandler(enabled = screen != RootScreen.HOME, onBack = ::back)
    var showQuickTerminal by rememberSaveable { mutableStateOf(false) }
    var showMainBrowser by rememberSaveable { mutableStateOf(false) }
    val settingsState = rememberSaveableStateHolder()
    val destinationState = rememberSaveableStateHolder()
    var settingsRequestHandled by rememberSaveable { mutableIntStateOf(0) }

    // Consume each explicit Settings request once, even after returning from a workspace.
    LaunchedEffect(state.settingsOpenRequest) {
        if (state.settingsOpenRequest > 0 && state.settingsOpenRequest != settingsRequestHandled) {
            settingsRequestHandled = state.settingsOpenRequest
            navigate(RootScreen.SETTINGS)
        }
    }
    LaunchedEffect(state.pendingZipProjectType?.id) {
        if (state.pendingZipProjectType != null) navigate(RootScreen.PROJECTS)
    }
    if (screen == RootScreen.COMPANION) {
        destinationState.SaveableStateProvider("companion") {
            CompanionScreen(viewModel.globalAssistantHost(), onBack = ::back)
        }
        return
    }

    if (showMainBrowser) {
        val closeBrowser = { showMainBrowser = false }
        BackHandler(onBack = closeBrowser)
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = closeBrowser) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.workspace_home_title))
                        }
                    },
                    title = { Text(stringResource(R.string.tab_preview)) },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                BrowserWorkspaceScreen(
                    projectId = com.orqen.harness.browser.UniversalBrowserEngine.DEFAULT_PROJECT_ID,
                    workspaceRoot = null,
                    standalone = true,
                )
            }
        }
        return
    }

    if (state.showWhatsNew) {
        WhatsNewDialog(onDismiss = viewModel::dismissWhatsNew)
    }
    val terminalLines by viewModel.terminalLines.collectAsStateWithLifecycle()
    val isTerminalRunning by viewModel.isTerminalRunning.collectAsStateWithLifecycle()
    val terminalLiveOutput by viewModel.terminalLiveOutput.collectAsStateWithLifecycle()
    val terminalCurrentCommand by viewModel.terminalCurrentCommand.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            ImeOccludedBottomBar(snapOnKeyboardOpen = screen == RootScreen.CHAT) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    rootTabs.forEach { tab ->
                        NavigationBarItem(
                            selected = screen == tab,
                            onClick = { navigate(tab) },
                            modifier = Modifier.testTag("root-tab-${tab.name.lowercase()}"),
                            icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                            label = { Text(stringResource(tab.labelRes), fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            destinationState.SaveableStateProvider(screen.name) {
            when (screen) {
                RootScreen.HOME -> CompanionDashboard(
                    state, viewModel,
                    onProviders = { navigate(RootScreen.AGENT) },
                    onCompanion = { navigate(RootScreen.COMPANION) },
                    onSettings = { navigate(RootScreen.SETTINGS) },
                    onChat = { navigate(RootScreen.CHAT) },
                    onProjects = { navigate(RootScreen.PROJECTS) },
                    onCall = onOpenGlobalCall,
                    onOpenProject = viewModel::openProject,
                    workspaceTools = {
                        WorkspaceToolsMenu(
                            onOpenAssistant = { call -> if (call) onOpenGlobalCall() else navigate(RootScreen.CHAT) },
                            onOpenBrowser = { showMainBrowser = true },
                            onOpenTerminal = { showQuickTerminal = true },
                        )
                    },
                )
                RootScreen.CHAT -> GlobalAssistantScreen(
                    viewModel.globalAssistantConversation,
                    onCompanion = { navigate(RootScreen.COMPANION) },
                    onSettings = { navigate(RootScreen.SETTINGS) },
                    onCall = onOpenGlobalCall,
                    modelSettings = viewModel.composerModelSettings(state, com.orqen.harness.voice.GLOBAL_TEXT),
                    providerPicker = viewModel.globalAssistantProviderPicker(state),
                )
                RootScreen.COMPANION -> Unit // Rendered above as a full-screen goal center.
                RootScreen.PROJECTS -> ProjectsScreen(
                    state = state,
                    queuePhases = viewModel.workspaceQueuePhases(),
                    plannedProjects = remember(viewModel) { viewModel.workspacePendingPlans() },
                    listState = projectsListState,
                    onOpen = viewModel::openProject,
                    onCreate = viewModel::createProject,
                    onCreateAndroid = viewModel::createAndroidProject,
                    onCreateGame = viewModel::createGameProject,
                    onImportZip = viewModel::importZipProject,
                    onConfirmZipType = viewModel::confirmZipProjectType,
                    onCancelZipType = viewModel::cancelZipProjectType,
                    onCloneGit = viewModel::clonePublicGitRepository,
                    onStartGitHubLogin = viewModel::startGitHubLogin,
                    onGenerateNewGitHubCode = viewModel::generateNewGitHubCode,
                    onRefreshGitHub = viewModel::refreshGitHubRepositories,
                    onDisconnectGitHub = viewModel::disconnectGitHub,
                    onAddGitHubAccount = viewModel::addGitHubAccount,
                    onSwitchGitHubAccount = viewModel::switchGitHubAccount,
                    onCloneGitHub = viewModel::cloneGitHubRepository,
                    onRenameProject = viewModel::renameProject,
                    onDeleteProject = viewModel::deleteProject,
                    onFindDeletionRepository = viewModel::projectDeletionRepository,
                    onAuthorizeRepositoryDeletion = viewModel::authorizeGitHubRepositoryDeletion,
                    onCheckRepositoryDeletion = viewModel::checkGitHubRepositoryDeletion,
                    onSettings = { navigate(RootScreen.SETTINGS) },
                    onPing = viewModel::pingApi,
                    onToggleTheme = viewModel::toggleTheme,
                    onInstallUpdate = viewModel::installAppUpdate,
                    onInstallCloudApkPath = { path -> viewModel.installCloudBuiltApk(apkPath = path) },
                    onDownloadCloudApkPath = { path -> viewModel.downloadCloudApk(apkPath = path) },
                    onOpenCloudRun = viewModel::openCloudRun,
                    onCancelCloudBuild = viewModel::cancelCloudBuild,
                    workspaceTools = {
                        WorkspaceToolsMenu(
                            onOpenAssistant = { call -> if (call) onOpenGlobalCall() else navigate(RootScreen.CHAT) },
                            onOpenBrowser = { showMainBrowser = true },
                            onOpenTerminal = { showQuickTerminal = true },
                        )
                    },
                )
                RootScreen.AGENT -> AgentScreen(
                    state = state,
                    customActions = CustomProviderActions(
                        save = { entry, key, headers, clearKey, clearHeaders ->
                            viewModel.saveCustomProfile(entry, key, headers, clearKey, clearHeaders)
                        },
                        use = viewModel::useCustomProfile,
                        delete = viewModel::removeCustomProfile,
                        probe = viewModel::testCustomProfile,
                    ),
                    onSaveProvider = { profile, key ->
                        viewModel.updateProvider(profile, key)
                    },
                    onDiscoverModels = viewModel::discoverModels,
                    onValidateProvider = viewModel::validateProvider,
                    onPing = viewModel::pingApi,
                    getSavedApiKey = viewModel::getSavedApiKey,
                    getSavedApiKeys = viewModel::getSavedApiKeys,
                    onAddApiKey = viewModel::addApiKey,
                    onActivateApiKey = viewModel::activateApiKey,
                    onRemoveApiKey = viewModel::removeApiKey,
                    onSelectAgent = viewModel::selectAgent,
                    onInstallAgent = viewModel::installAgent,
                    onCheckAgentUpdates = viewModel::checkAgentUpdates,
                    onUpdateAgent = viewModel::updateAgent,
                    onStartAntigravityLogin = viewModel::startAntigravityLogin,
                    onCancelAntigravityLogin = viewModel::cancelAntigravityLogin,
                    onSubmitAntigravityCode = viewModel::submitAntigravityCode,
                    onLogoutAntigravity = viewModel::logoutAntigravity,
                    onRefreshAntigravityModels = viewModel::refreshAntigravityModels,
                    onSetAntigravityModel = viewModel::setAntigravityModel,
                    onSetAntigravityEffort = viewModel::setAntigravityEffort,
                )
                RootScreen.SETTINGS -> settingsState.SaveableStateProvider("app-settings") { SettingsScreen(
                    state = state,
                    onOpenSkills = onOpenSkills,
                    onOpenMcpServers = onOpenMcpServers,
                    intelligenceSnapshot = viewModel::intelligenceSnapshot,
                    onSetIntelligenceConfig = viewModel::setIntelligenceConfig,
                    onResetIntelligenceMetrics = viewModel::resetIntelligenceMetrics,
                    onOpenProviders = { navigate(RootScreen.AGENT) },
                    onSetTelemetryDisplayConfig = viewModel::setTelemetryDisplayConfig,
                    showBackupDot = !state.backupFeatureSeen,
                    onBackupOpened = viewModel::markBackupFeatureSeen,
                    onSaveProvider = { profile, key ->
                        viewModel.updateProvider(profile, key)
                    },
                    onDiscoverModels = viewModel::discoverModels,
                    onValidateProvider = viewModel::validateProvider,
                    onSetThemeMode = viewModel::setThemeMode,
                    onSetLanguage = viewModel::setLanguage,
                    onPing = viewModel::pingApi,
                    onClearTerminal = viewModel::clearTerminal,
                    getSavedApiKey = viewModel::getSavedApiKey,
                    getSavedApiKeys = viewModel::getSavedApiKeys,
                    onAddApiKey = viewModel::addApiKey,
                    onActivateApiKey = viewModel::activateApiKey,
                    onRemoveApiKey = viewModel::removeApiKey,
                    onInstallDevStacks = viewModel::installDevStacks,
                    onRemoveDevStack = viewModel::removeDevStack,
                    onInstallAgent = viewModel::installAgent,
                    onCheckAgentUpdates = viewModel::checkAgentUpdates,
                    onUpdateAgent = viewModel::updateAgent,
                    onStartAntigravityLogin = viewModel::startAntigravityLogin,
                    onCancelAntigravityLogin = viewModel::cancelAntigravityLogin,
                    onSubmitAntigravityCode = viewModel::submitAntigravityCode,
                    onLogoutAntigravity = viewModel::logoutAntigravity,
                    onRefreshAntigravityModels = viewModel::refreshAntigravityModels,
                    onSetAntigravityModel = viewModel::setAntigravityModel,
                    onSetAntigravityEffort = viewModel::setAntigravityEffort,
                    initialDebugUpdateManifestUrl = viewModel.debugUpdateManifestUrl(),
                    onSetDebugUpdateManifestUrl = viewModel::setDebugUpdateManifestUrl,
                    onClearDebugUpdateManifestUrl = viewModel::clearDebugUpdateManifestUrl,
                    onRefreshDiagnostics = viewModel::refreshDeveloperDiagnostics,
                    onStopInactiveProcesses = viewModel::stopInactiveDeveloperProcesses,
                    onClearRuntimeCache = viewModel::clearDeveloperRuntimeCache,
                    onDismissCloudBuildConnectDialog = viewModel::dismissCloudBuildConnectDialog,
                    onSetBuildOnly = viewModel::setGitHubActionsBuildOnly,
                    onConnectGitHub = viewModel::startGitHubLogin,
                    onConnectGitHubForBuild = viewModel::connectGitHubForCloudBuild,
                    onDisconnectGitHub = viewModel::disconnectGitHub,
                    onAddGitHubAccount = viewModel::addGitHubAccount,
                    onSwitchGitHubAccount = viewModel::switchGitHubAccount,
                    onRefreshCloudRepository = viewModel::refreshCloudRepository,
                    onManageProjectRepository = viewModel::showCloudRepositoryForProject,
                    onDismissCloudRepositoryDialog = viewModel::dismissCloudRepositoryDialog,
                    onStartCloudBuild = viewModel::startCloudBuildOrAskRepository,
                    onCancelCloudBuild = viewModel::cancelCloudBuild,
                    onOpenCloudRun = viewModel::openCloudRun,
                    onInstallCloudApk = { viewModel.installCloudBuiltApk(false) },
                    onDownloadCloudApk = viewModel::downloadCloudApk,
                    onPushCloudRepository = viewModel::pushProjectToRepository,
                    onOpenCloudRepository = viewModel::openCloudRepository,
                    onSetAiReplyLanguage = viewModel::setAiReplyLanguage,
                    onSaveContextSettings = viewModel::saveContextSettings,
                    onResetContextSettings = viewModel::resetContextSettings,
                    onCompactContext = { viewModel.compactActiveContext() },
                    contextScopeKey = viewModel::contextScopeKey,
                    onSaveResumePrompt = viewModel::setResumePrompt,
                    onSaveChatResumePrompt = viewModel::setSessionResumePrompt,
                    onResetResumePrompt = { chatOnly -> viewModel.resetResumePrompt(chatOnly) },
                    requestedSection = state.settingsSectionRequest,
                    requestedSectionId = state.settingsOpenRequest,
                ) }
            }
            }
        }
    }
    if (showQuickTerminal) {
        QuickTerminalSheet(
            onDismiss = { showQuickTerminal = false },
        ) {
            TerminalScreen(
                lines = terminalLines,
                isRunning = isTerminalRunning,
                onRun = viewModel::runTerminalCommand,
                onInput = viewModel::sendTerminalInput,
                onInterrupt = viewModel::interruptTerminalCommand,
                onClear = viewModel::clearTerminal,
                onToggleTheme = viewModel::toggleTheme,
                themeMode = state.themeMode,
                liveOutput = terminalLiveOutput,
                currentCommand = terminalCurrentCommand,
                showThemeAction = false,
                showQuickCommands = true,
                compactHeader = true,
            )
        }
    }
}

@Composable
private fun QuickTerminalSheet(
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    var sheetFraction by rememberSaveable { mutableFloatStateOf(0.60f) }
    BackHandler(onBack = onDismiss)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val keyboardVisible by rememberImeVisible()
        LaunchedEffect(keyboardVisible) {
            if (keyboardVisible) sheetFraction = 0.85f
        }
        val dragState = rememberDraggableState { dragAmount ->
            sheetFraction = (sheetFraction - dragAmount / maxHeightPx)
                .coerceIn(0.40f, 0.85f)
        }
        Box(Modifier.fillMaxSize()) {
            // Dimmed backdrop — tap to dismiss.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onDismiss,
                    ),
            )
            // This container consumes the keyboard inset outside the sheet rather
            // than turning it into empty padding inside the terminal.
            Box(Modifier.fillMaxSize().imePadding()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(sheetFraction)
                        .draggable(
                            state = dragState,
                            orientation = Orientation.Vertical,
                            startDragImmediately = false,
                        ),
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                    // Plain theme surface without tonal elevation: the app theme doesn't define
                    // surfaceContainer* (falls back to M3 lavender) and tonal elevation tints
                    // every nested Surface orange.
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    shadowElevation = 28.dp,
                ) {
                    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .width(36.dp)
                                    .height(4.dp)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f), CircleShape),
                            )
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        )
                        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderSetupScreen(
    initial: ProviderProfile,
    onboarding: Boolean,
    agentKind: AgentKind = AgentKind.CLAUDE_CODE,
    initialStep: Int = if (onboarding) 0 else 1,
    onBack: (() -> Unit)? = null,
    currentLanguageCode: String = "system",
    onSetLanguage: ((String) -> Unit)? = null,
    onSave: (ProviderProfile, String) -> Unit,
    // Onboarding only: finish first run without a provider; it can be configured later in Settings.
    onSkip: (() -> Unit)? = null,
    onDiscover: suspend (ProviderProfile, String) -> ModelDiscoveryResult,
    onValidate: suspend (ProviderProfile, String, List<DiscoveredModel>) -> ConnectionValidation,
    onSelectAgent: (AgentKind) -> Unit,
    onToggleTheme: (() -> Unit)? = null,
    themeMode: AppThemeMode = AppThemeMode.DARK,
) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(initialStep) }
    var selected by rememberSaveable { mutableStateOf(initial.kind) }
    var baseUrl by rememberSaveable { mutableStateOf(initial.baseUrl.ifBlank { initial.kind.defaultBaseUrl }) }
    var model by rememberSaveable { mutableStateOf(initial.model.ifBlank { initial.kind.defaultModel }) }
    var dshApi by rememberSaveable { mutableStateOf(initial.dshApi.ifBlank { "anthropic-messages" }) }
    var customHeaders by remember(agentKind, initial.customHeaders) { mutableStateOf(initial.customHeaders) }
    var apiKey by remember { mutableStateOf("") }
    var showAgentPicker by rememberSaveable { mutableStateOf(false) }

    if (showAgentPicker) {
        AgentSwitchSheet(
            selected = agentKind,
            onSelect = { agent ->
                showAgentPicker = false
                onSelectAgent(agent)
            },
            onDismiss = { showAgentPicker = false },
        )
    }

    val handleBack: (() -> Unit)? = when {
        step > 1 -> { { step = 1 } }
        onBack != null -> onBack
        else -> null
    }

    if (handleBack != null) {
        BackHandler(onBack = handleBack)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (onboarding) R.string.setup_orqen else R.string.provider_setup_settings_title)) },
                navigationIcon = {
                    if (handleBack != null) {
                        IconButton(onClick = handleBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                        }
                    }
                },
                actions = {
                    if (onSetLanguage != null) {
                        LanguagePickerAction(
                            currentLanguageCode = currentLanguageCode,
                            onSelectLanguage = onSetLanguage,
                        )
                    }
                    if (onToggleTheme != null) {
                        IconButton(onClick = onToggleTheme) {
                            Icon(
                                if (themeMode == AppThemeMode.DARK) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = stringResource(R.string.theme_toggle),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
        ) {
            if (onboarding) StepDots(step)
            Spacer(Modifier.height(16.dp))
            when (step) {
                0 -> DeviceCheckStep(context, onContinue = { step = 1 })
                1 -> ProviderChoiceStep(
                    selected = selected,
                    agentKind = agentKind,
                    onSelected = {
                        if (selected != it) {
                            selected = it
                            baseUrl = it.defaultBaseUrl
                            model = it.defaultModel
                            customHeaders = ""
                            apiKey = ""
                        }
                    },
                    onContinue = { step = 2 },
                    onChangeAgent = { showAgentPicker = true },
                    onSkip = onSkip,
                )
                else -> ProviderCredentialsStep(
                    provider = selected,
                    agentKind = agentKind,
                    baseUrl = baseUrl,
                    model = model,
                    dshApi = dshApi,
                    apiKey = apiKey,
                    customHeaders = customHeaders,
                    onCustomHeaders = { customHeaders = it },
                    onBaseUrl = {
                        if (selected == ProviderKind.CUSTOM && baseUrl != it) apiKey = ""
                        baseUrl = it
                        customHeaders = ""
                        if (agentKind == AgentKind.DEEPSEEK_HARNESS && selected == ProviderKind.CUSTOM) {
                            dshApi = inferredDshApiForUrl(it)
                        }
                    },
                    onModel = { model = it },
                    onDshApi = { dshApi = it },
                    onApiKey = { apiKey = it },
                    hasStoredSecret = initial.kind == selected && initial.hasSecret,
                    onDiscover = {
                        val url = if (selected.fixedBaseUrl) selected.defaultBaseUrl else baseUrl.trim()
                        onDiscover(ProviderProfile(selected, url, model.trim(), dshApi = dshApi, customHeaders = customHeaders), apiKey)
                    },
                    onValidate = { models ->
                        val url = if (selected.fixedBaseUrl) selected.defaultBaseUrl else baseUrl.trim()
                        onValidate(ProviderProfile(selected, url, model.trim(), dshApi = dshApi, customHeaders = customHeaders), apiKey, models)
                    },
                    onSave = {
                        val url = if (selected.fixedBaseUrl) selected.defaultBaseUrl else baseUrl.trim()
                        onSave(ProviderProfile(selected, url, model.trim(), dshApi = dshApi, customHeaders = customHeaders), apiKey)
                    },
                    onChangeAgent = { showAgentPicker = true },
                    onSkip = onSkip,
                )
            }
        }
    }
}

@Composable
private fun DshApiProtocolPicker(selected: String, onSelected: (String) -> Unit) {
    val options = listOf("anthropic-messages", "openai-completions", "openai-responses")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.provider_gateway_protocol),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
        )
        options.forEach { option ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onSelected(option) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(19.dp)
                        .border(
                            width = if (selected == option) 2.dp else 1.dp,
                            color = if (selected == option) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected == option) Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                }
                Spacer(Modifier.width(10.dp))
                Text(option, fontSize = 13.sp)
            }
        }
        Text(
            stringResource(R.string.provider_gateway_protocol_help, AgentKind.DEEPSEEK_HARNESS.localizedRuntimeTitle()),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun StepDots(step: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(3) { index ->
            Box(
                Modifier.height(5.dp).weight(1f)
                    .background(if (index <= step) OrqenEmerald else MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
        }
    }
}

@Composable
private fun DeviceCheckStep(context: Context, onContinue: () -> Unit) {
    val activityManager = context.getSystemService(ActivityManager::class.java)
    val memoryInfo = remember { ActivityManager.MemoryInfo().also(activityManager::getMemoryInfo) }
    val totalRamGb = memoryInfo.totalMem.toDouble() / 1_073_741_824.0
    val totalRamLabel = String.format(java.util.Locale.US, "%.1f", totalRamGb)
    val arm64 = supportsArm64Runtime(Build.SUPPORTED_ABIS, System.getProperty("os.arch"))
    val compatible = arm64
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        BrandMark()
        Text(stringResource(R.string.provider_device_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.provider_device_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
        CheckRow(Icons.Default.Memory, stringResource(R.string.provider_memory), stringResource(R.string.provider_memory_mode, totalRamLabel, stringResource(if (totalRamGb >= 7.5) R.string.provider_full_mode else R.string.provider_lite_mode)), true)
        CheckRow(Icons.Default.Code, stringResource(R.string.runtime_setup_processor), Build.SUPPORTED_ABIS.firstOrNull() ?: stringResource(R.string.provider_unknown), arm64)
        CheckRow(Icons.Default.Storage, "Android", stringResource(R.string.provider_android_version, Build.VERSION.RELEASE), true)
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(16.dp)) {
            Text(
                stringResource(R.string.provider_security_warning),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Button(onClick = onContinue, enabled = compatible, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(stringResource(if (compatible) R.string.provider_continue else R.string.runtime_setup_device_not_supported))
        }
    }
}

@Composable
private fun CheckRow(icon: ImageVector, title: String, value: String, passed: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Icon(icon, null, Modifier.padding(11.dp).size(22.dp), tint = if (passed) OrqenTeal else MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        Icon(if (passed) Icons.Default.Check else Icons.Default.Warning, null, tint = if (passed) OrqenTeal else MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ProviderChoiceStep(
    selected: ProviderKind,
    agentKind: AgentKind,
    onSelected: (ProviderKind) -> Unit,
    onContinue: () -> Unit,
    onChangeAgent: () -> Unit,
    onSkip: (() -> Unit)? = null,
) {
    val visibleProviders = remember(agentKind) { providersForAgent(agentKind) }
    Column(Modifier.fillMaxHeight()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.provider_step_of, 2, 3),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = OrqenEmerald,
                letterSpacing = 1.1.sp,
            )
            Spacer(Modifier.weight(1f))
            Surface(
                color = OrqenTeal.copy(alpha = 0.10f),
                shape = RoundedCornerShape(50),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Shield, null, tint = OrqenTeal, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.provider_secure_setup), color = OrqenTeal, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.provider_connect_ai), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.provider_connect_ai_desc),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(12.dp))

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(visibleProviders) { index, provider ->
                    ProviderChoiceRow(
                        provider = provider,
                        selected = selected == provider,
                        onClick = { onSelected(provider) },
                    )
                    if (index != visibleProviders.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 68.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.padding(top = 12.dp, start = 2.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Key, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                stringResource(R.string.provider_keys_secure),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
            )
        }
        Button(
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
        ) {
            Text(stringResource(R.string.provider_continue), fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(18.dp))
        }
        OnboardingSecondaryActions(
            onChangeAgent = onChangeAgent,
            onSkip = onSkip,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
        )
    }
}

/** "Use another coding agent" plus, during first run, a quieter skip link directly beneath it. */
@Composable
private fun OnboardingSecondaryActions(
    onChangeAgent: () -> Unit,
    onSkip: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        TextButton(onClick = onChangeAgent, modifier = Modifier.heightIn(min = 36.dp)) {
            Text(stringResource(R.string.provider_use_another_agent), fontSize = 12.sp)
        }
        if (onSkip != null) {
            TextButton(
                onClick = onSkip,
                modifier = Modifier.heightIn(min = 36.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
            ) {
                Text(stringResource(R.string.provider_skip_setup_later), fontSize = 12.sp)
            }
        }
    }
}

@StringRes
private fun providerTitleResource(provider: ProviderKind): Int = when (provider) {
    ProviderKind.CLAUDE -> R.string.provider_title_claude
    ProviderKind.ANTHROPIC -> R.string.provider_title_anthropic
    ProviderKind.LLM_ROUTER -> R.string.provider_title_openrouter
    ProviderKind.DEEPSEEK -> R.string.provider_title_deepseek
    ProviderKind.KIMI -> R.string.provider_title_kimi
    ProviderKind.OPENCODE_ZEN -> R.string.provider_title_opencode
    ProviderKind.OPENCODE_GO -> R.string.provider_title_opencode_go
    ProviderKind.NVIDIA_NIM -> R.string.provider_title_nvidia
    ProviderKind.CUSTOM -> R.string.provider_title_custom
}

@StringRes
private fun providerSubtitleResource(provider: ProviderKind): Int = when (provider) {
    ProviderKind.CLAUDE -> R.string.provider_subtitle_claude
    ProviderKind.ANTHROPIC -> R.string.provider_subtitle_anthropic
    ProviderKind.LLM_ROUTER -> R.string.provider_subtitle_openrouter
    ProviderKind.DEEPSEEK -> R.string.provider_subtitle_deepseek
    ProviderKind.KIMI, ProviderKind.CUSTOM -> R.string.provider_subtitle_anthropic_compatible
    ProviderKind.OPENCODE_ZEN -> R.string.provider_subtitle_opencode
    ProviderKind.OPENCODE_GO -> R.string.provider_subtitle_opencode_go
    ProviderKind.NVIDIA_NIM -> R.string.provider_subtitle_nvidia
}

@Composable
private fun ProviderChoiceRow(
    provider: ProviderKind,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = when (provider) {
        ProviderKind.CLAUDE -> Color(0xFFD97757)
        ProviderKind.ANTHROPIC -> Color(0xFFE7A26D)
        ProviderKind.LLM_ROUTER -> Color(0xFF5B8DEF)
        ProviderKind.DEEPSEEK -> Color(0xFF4D6BFE)
        ProviderKind.KIMI -> Color(0xFF8B7CF6)
        ProviderKind.OPENCODE_ZEN -> Color(0xFF22C55E)
        ProviderKind.OPENCODE_GO -> Color(0xFF0EA5E9)
        ProviderKind.NVIDIA_NIM -> Color(0xFF76B900)
        ProviderKind.CUSTOM -> OrqenEmerald
    }
    val mark = when (provider) {
        ProviderKind.CLAUDE -> "C"
        ProviderKind.ANTHROPIC -> "A"
        ProviderKind.LLM_ROUTER -> "OR"
        ProviderKind.DEEPSEEK -> "DS"
        ProviderKind.KIMI -> "K"
        ProviderKind.OPENCODE_ZEN -> "Z"
        ProviderKind.OPENCODE_GO -> "GO"
        ProviderKind.NVIDIA_NIM -> "NV"
        ProviderKind.CUSTOM -> "<>"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(accent.copy(alpha = 0.15f), RoundedCornerShape(9.dp))
                .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(mark, color = accent, fontSize = if (mark.length > 1) 9.sp else 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(providerTitleResource(provider)),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (provider.experimental) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(5.dp),
                    ) {
                        Text(
                            stringResource(R.string.provider_beta),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(1.dp))
            Text(
                stringResource(providerSubtitleResource(provider)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(19.dp)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderCredentialsStep(
    provider: ProviderKind,
    agentKind: AgentKind = AgentKind.CLAUDE_CODE,
    baseUrl: String,
    model: String,
    dshApi: String = "anthropic-messages",
    apiKey: String,
    customHeaders: String,
    onCustomHeaders: (String) -> Unit,
    onBaseUrl: (String) -> Unit,
    onModel: (String) -> Unit,
    onDshApi: (String) -> Unit = {},
    onApiKey: (String) -> Unit,
    hasStoredSecret: Boolean,
    onDiscover: suspend () -> ModelDiscoveryResult,
    onValidate: suspend (List<DiscoveredModel>) -> ConnectionValidation,
    onSave: () -> Unit,
    onChangeAgent: () -> Unit,
    onSkip: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var models by remember(baseUrl) { mutableStateOf(emptyList<DiscoveredModel>()) }
    var isDiscovering by remember { mutableStateOf(false) }
    var isValidating by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusDetails by remember { mutableStateOf<String?>(null) }
    var statusOk by remember { mutableStateOf(false) }
    var showModels by rememberSaveable { mutableStateOf(false) }
    var modelSearch by rememberSaveable { mutableStateOf("") }
    val modelSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Custom API servers that are self-hosted (llama.cpp, LM Studio…) often need no key.
    val hasKey = apiKey.isNotBlank() || hasStoredSecret || provider == ProviderKind.CUSTOM
    val filteredModels = remember(models, modelSearch) {
        val query = modelSearch.trim()
        if (query.isEmpty()) models else models.filter {
            it.id.contains(query, ignoreCase = true) || it.displayName.contains(query, ignoreCase = true)
        }
    }

    if (provider == ProviderKind.CLAUDE) {
        ClaudeSubscriptionCredentialsStep(
            token = apiKey,
            hasStoredToken = hasStoredSecret,
            onToken = onApiKey,
            onSave = onSave,
            onChangeAgent = onChangeAgent,
            onSkip = onSkip,
        )
        return
    }

    fun discoverModels(openWhenReady: Boolean = true) {
        scope.launch {
            isDiscovering = true
            status = null
            statusDetails = null
            when (val result = onDiscover()) {
                is ModelDiscoveryResult.Success -> {
                    models = result.models
                    statusOk = true
                    status = context.getString(R.string.provider_models_found, result.models.size)
                    if (model.isBlank() && result.models.isNotEmpty()) onModel(result.models.first().id)
                    if (openWhenReady && result.models.isNotEmpty()) showModels = true
                }
                is ModelDiscoveryResult.Failure -> {
                    statusOk = false
                    status = result.message
                    statusDetails = result.providerMessage
                }
            }
            isDiscovering = false
        }
    }

    if (showModels) {
        ModalBottomSheet(
            onDismissRequest = { showModels = false },
            sheetState = modelSheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.82f).padding(horizontal = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.provider_available_models), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(R.string.provider_models_count, filteredModels.size, models.size),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    IconButton(
                        onClick = { discoverModels(openWhenReady = false) },
                        enabled = !isDiscovering,
                    ) {
                        if (isDiscovering) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Refresh, stringResource(R.string.provider_refresh_models))
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = modelSearch,
                    onValueChange = { modelSearch = it },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    placeholder = { Text(stringResource(R.string.provider_search_models)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                if (filteredModels.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.provider_no_matching_models), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(filteredModels, key = { it.id }) { option ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onModel(option.id)
                                        status = null
                                        modelSearch = ""
                                        showModels = false
                                    }
                                    .padding(vertical = 14.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(option.displayName, modifier = Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (option.isFree) Text(stringResource(R.string.provider_free), color = Color(0xFF58C99C), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    if (option.displayName != option.id) {
                                        Text(option.id, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Box(
                                    Modifier.size(20.dp).border(
                                        if (model == option.id) 2.dp else 1.dp,
                                        if (model == option.id) OrqenEmerald else MaterialTheme.colorScheme.outline,
                                        CircleShape,
                                    ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (model == option.id) Box(Modifier.size(9.dp).background(OrqenEmerald, CircleShape))
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        }
                    }
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.provider_step_of, 3, 3), color = OrqenEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.weight(1f))
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = CircleShape) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.provider_encrypted_locally), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(providerTitleResource(provider)), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text(
                when {
                    agentKind == AgentKind.DEEPSEEK_HARNESS -> stringResource(R.string.provider_endpoint_deepseek, agentKind.localizedRuntimeTitle())
                    provider.protocol.name.startsWith("OPENAI") -> stringResource(R.string.provider_endpoint_translate)
                    else -> stringResource(R.string.provider_endpoint_claude)
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        baseUrl,
                        { onBaseUrl(it); status = null; statusDetails = null; models = emptyList() },
                        label = { Text(stringResource(R.string.provider_base_url)) },
                        supportingText = {
                            if (provider.fixedBaseUrl) Text(stringResource(R.string.provider_fixed_by, stringResource(providerTitleResource(provider))))
                        },
                        readOnly = provider.fixedBaseUrl,
                        enabled = !provider.fixedBaseUrl,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (agentKind == AgentKind.CLAUDE_CODE && provider == ProviderKind.CUSTOM) {
                        CustomProviderHeadersField(customHeaders) {
                            onCustomHeaders(it)
                            status = null
                            statusDetails = null
                            models = emptyList()
                        }
                    }
                    if (agentKind == AgentKind.DEEPSEEK_HARNESS && provider in DSH_PROTOCOL_PROVIDERS && !provider.fixedProtocol) {
                        DshApiProtocolPicker(selected = dshApi, onSelected = { onDshApi(it); status = null })
                    }
                    OutlinedTextField(
                        apiKey,
                        { onApiKey(it); status = null; statusDetails = null },
                        label = { Text(stringResource(R.string.provider_api_key)) },
                        placeholder = { Text(stringResource(if (hasStoredSecret) R.string.provider_saved_key_placeholder else R.string.provider_enter_key)) },
                        supportingText = {
                            if (hasStoredSecret && apiKey.isBlank()) Text(stringResource(R.string.provider_saved_key_ready))
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        model,
                        { onModel(it); status = null; statusDetails = null },
                        label = { Text(stringResource(R.string.provider_model_name)) },
                        supportingText = { Text(stringResource(R.string.provider_model_help)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        item {
            OutlinedButton(
                onClick = {
                    if (models.isEmpty()) discoverModels() else showModels = true
                },
                enabled = baseUrl.isNotBlank() && hasKey && !isDiscovering && !isValidating,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (isDiscovering) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Icon(if (models.isEmpty()) Icons.Default.Search else Icons.Default.KeyboardArrowDown, null, Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (models.isEmpty()) stringResource(R.string.provider_find_models) else stringResource(R.string.provider_available_models_count, models.size))
            }
        }
        if (status != null) {
            item {
                Text(
                    status.orEmpty(),
                    color = if (statusOk) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                )
                statusDetails?.takeIf(String::isNotBlank)?.let { details ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        details,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
        }
        item {
            Button(
                    onClick = {
                        scope.launch {
                            isValidating = true
                            status = context.getString(R.string.provider_checking_settings)
                            statusDetails = null
                            statusOk = true
                            when (val result = onValidate(models)) {
                                is ConnectionValidation.Success -> {
                                    status = result.message
                                    statusOk = true
                                    onSave()
                                }
                                is ConnectionValidation.Failure -> {
                                    status = result.message
                                    statusDetails = result.providerMessage
                                    statusOk = false
                                }
                            }
                            isValidating = false
                        }
                    },
                    enabled = baseUrl.isNotBlank() && model.isNotBlank() && hasKey && !isDiscovering && !isValidating,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                ) {
                    if (isValidating) {
                        CircularProgressIndicator(Modifier.size(17.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(7.dp))
                    }
                    Text(stringResource(if (isValidating) R.string.provider_checking else R.string.provider_continue))
            }
        }
        item {
            OnboardingSecondaryActions(onChangeAgent = onChangeAgent, onSkip = onSkip)
        }
    }
}

@Composable
private fun ClaudeSubscriptionCredentialsStep(
    token: String,
    hasStoredToken: Boolean,
    onToken: (String) -> Unit,
    onSave: () -> Unit,
    onChangeAgent: () -> Unit,
    onSkip: (() -> Unit)? = null,
) {
    var tokenVisible by rememberSaveable { mutableStateOf(false) }
    val hasToken = token.isNotBlank() || hasStoredToken

    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.provider_step_of, 3, 3), color = OrqenEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.weight(1f))
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = CircleShape) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.provider_encrypted_locally), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.provider_title_claude), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.provider_claude_connect_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.provider_claude_step_one), fontSize = 13.sp)
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            "claude setup-token",
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            fontFamily = FontFamily.Monospace,
                            color = OrqenEmerald,
                        )
                    }
                    Text(stringResource(R.string.provider_claude_step_two), fontSize = 13.sp)
                    OutlinedTextField(
                        value = token,
                        onValueChange = onToken,
                        label = { Text(stringResource(R.string.provider_claude_token)) },
                        placeholder = { Text(stringResource(if (hasStoredToken) R.string.provider_saved_key_placeholder else R.string.provider_paste_token)) },
                        supportingText = if (hasStoredToken && token.isBlank()) ({ Text(stringResource(R.string.provider_saved_token_ready)) }) else null,
                        singleLine = true,
                        visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { tokenVisible = !tokenVisible }) {
                                Icon(if (tokenVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, stringResource(R.string.provider_toggle_token_visibility))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        item {
            Button(
                onClick = onSave,
                enabled = hasToken,
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                Text(stringResource(R.string.provider_save_continue))
            }
        }
        item {
            OnboardingSecondaryActions(onChangeAgent = onChangeAgent, onSkip = onSkip)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ProjectsScreen(
    state: AppUiState,
    plannedProjects: kotlinx.coroutines.flow.Flow<Set<String>>,
    queuePhases: kotlinx.coroutines.flow.StateFlow<Map<String, com.orqen.harness.voice.GlobalQueuePhase>>,
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() },
    onOpen: (Project) -> Unit,
    onCreate: (String, Boolean) -> Unit,
    onCreateAndroid: (String, AndroidTemplate) -> Unit,
    onCreateGame: (String, GameProjectFormat) -> Unit,
    onImportZip: (Uri) -> Unit,
    onConfirmZipType: (String, ProjectType) -> Unit,
    onCancelZipType: (String) -> Unit,
    onCloneGit: (String) -> Unit,
    onStartGitHubLogin: () -> Unit,
    onGenerateNewGitHubCode: () -> Unit,
    onRefreshGitHub: () -> Unit,
    onDisconnectGitHub: () -> Unit,
    onAddGitHubAccount: () -> Unit,
    onSwitchGitHubAccount: (String) -> Unit,
    onCloneGitHub: (GitHubRepository) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDeleteProject: (String, String, String, String?) -> Unit,
    onFindDeletionRepository: suspend (String) -> String?,
    onAuthorizeRepositoryDeletion: () -> Unit,
    onCheckRepositoryDeletion: suspend (String, String) -> com.orqen.harness.cloud.ProjectDeletionAccess,
    onSettings: () -> Unit,
    onPing: () -> Unit,
    onToggleTheme: () -> Unit,
    onInstallUpdate: () -> Unit,
    onInstallCloudApkPath: (String?) -> Unit = {},
    onDownloadCloudApkPath: (String?) -> Unit = {},
    onOpenCloudRun: (String) -> Unit = {},
    onCancelCloudBuild: () -> Unit = {},
    workspaceTools: @Composable () -> Unit,
) {
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var showUpdateDialog by rememberSaveable { mutableStateOf(false) }
    var showGitDialog by rememberSaveable { mutableStateOf(false) }
    var showGitHubDialog by rememberSaveable { mutableStateOf(false) }
    var importExpanded by rememberSaveable { mutableStateOf(false) }
    var gitUrl by rememberSaveable { mutableStateOf("") }
    var repositorySearch by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(ProjectType.GENERAL) }
    var androidTemplate by rememberSaveable { mutableStateOf(AndroidTemplate.COMPOSE) }
    var gameFormat by rememberSaveable { mutableStateOf(GameProjectFormat.WEB) }
    val parallelRuns by com.orqen.harness.runtime.ParallelProjectWork.snapshots.collectAsStateWithLifecycle()
    val queuedStates by queuePhases.collectAsStateWithLifecycle()
    val pendingPlans by plannedProjects.collectAsStateWithLifecycle(initialValue = emptySet())
    val finishedAt = state.taskFinishedAtMillis
    val completionOwner = state.activeProject?.id?.takeIf {
        state.runPhase == com.orqen.harness.model.RunPhase.COMPLETED && finishedAt != null
    }
    var recentCompletion by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(completionOwner, finishedAt) {
        recentCompletion = null
        if (completionOwner != null && finishedAt != null) {
            val elapsed = System.currentTimeMillis() - finishedAt
            if (elapsed in 0L until 6_000L) {
                recentCompletion = completionOwner
                delay(6_000L - elapsed)
                recentCompletion = null
            }
        }
    }
    val accountFilter = remember(state.projects, state.projectGitHubAccounts, state.githubAccounts) {
        ProjectAccountFilter(state.projects, state.projectGitHubAccounts, state.githubAccounts)
    }
    var chosenAccountKey by rememberSaveable { mutableStateOf<String?>(null) }
    var orderName by rememberSaveable { mutableStateOf(ProjectAccountFilter.Order.RECENT.name) }
    val order = ProjectAccountFilter.Order.valueOf(orderName)
    val accountKey = chosenAccountKey?.takeIf { key -> accountFilter.buckets.any { it.key == key } }
    val projects = remember(accountFilter, accountKey, order) { accountFilter.visible(accountKey, order) }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ownerId = state.activeProject?.id
    val activeBadge = ownerId?.let(state::projectWorkBadge)
    var notificationBlock by remember { mutableStateOf(runtimeNoticeBlock(context)) }
    DisposableEffect(context, lifecycleOwner, activeBadge) {
        notificationBlock = runtimeNoticeBlock(context)
        val listener = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) notificationBlock = runtimeNoticeBlock(context)
        }
        lifecycleOwner.lifecycle.addObserver(listener)
        onDispose { lifecycleOwner.lifecycle.removeObserver(listener) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        onInstallUpdate()
    }
    val importZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) onImportZip(uri)
    }
    state.pendingZipProjectType?.let { preview ->
        var chosen by rememberSaveable(preview.id) { mutableStateOf(preview.candidates.singleOrNull()?.name) }
        AlertDialog(
            onDismissRequest = { onCancelZipType(preview.id) },
            title = { Text(stringResource(R.string.zip_project_type_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(preview.archiveName, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (preview.omittedProtectedEntries > 0) {
                        Text(
                            stringResource(R.string.zip_project_type_omitted, preview.omittedProtectedEntries),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                    Text(stringResource(when (preview.candidates.size) {
                        0 -> R.string.zip_project_type_unknown
                        1 -> R.string.zip_project_type_recommended
                        else -> R.string.zip_project_type_multiple
                    }))
                    listOf(ProjectType.ANDROID, ProjectType.WEBSITE, ProjectType.GAME, ProjectType.GENERAL).forEach { type ->
                        Row(
                            Modifier.fillMaxWidth().clickable { chosen = type.name },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(selected = chosen == type.name, onClick = { chosen = type.name })
                            Text(stringResource(projectCategoryLabel(type)))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = chosen != null, onClick = {
                    chosen?.let { onConfirmZipType(preview.id, ProjectType.valueOf(it)) }
                }) {
                    Text(stringResource(if (preview.omittedProtectedEntries > 0)
                        R.string.zip_project_type_confirm_safe else R.string.zip_project_type_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { onCancelZipType(preview.id) }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    LaunchedEffect(state.appUpdate?.versionCode) {
        if (state.appUpdate != null) showUpdateDialog = true
    }
    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.padding(top = 8.dp),
                title = { Row(verticalAlignment = Alignment.CenterVertically) { BrandMark(compact = true); Spacer(Modifier.width(9.dp)); Text("Orqen", fontWeight = FontWeight.Bold) } },
                actions = {
                    GitHubAccountPicker(state, onAdd = {
                        showGitHubDialog = true
                        onAddGitHubAccount()
                    }, onSwitch = onSwitchGitHubAccount, iconOnly = true)
                    workspaceTools()
                    IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, stringResource(R.string.tab_settings)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(stringResource(R.string.dashboard_projects_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.projects_hero_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                val isImportExpanded = importExpanded || state.projectImporting || state.gitCloneRunning
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        // New project
                        Surface(
                            modifier = Modifier.weight(1f).height(88.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
                            onClick = { showCreate = true },
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(OrqenEmerald.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        tint = OrqenEmerald,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Spacer(Modifier.height(7.dp))
                                Text(
                                    text = stringResource(R.string.projects_new_project),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        // Import an existing project (ZIP, Git, or GitHub)
                        Surface(
                            modifier = Modifier.weight(1f).height(88.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = if (isImportExpanded) {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            border = BorderStroke(
                                width = if (isImportExpanded) 1.2.dp else 1.dp,
                                color = if (isImportExpanded) {
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                                },
                            ),
                            onClick = { importExpanded = !importExpanded },
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Spacer(Modifier.height(7.dp))
                                Text(
                                    text = stringResource(R.string.projects_import_short),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    // Expandable Import Sources Panel (ZIP / Git / GitHub)
                    AnimatedVisibility(visible = isImportExpanded) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                        ) {
                            Column {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                        ImportSourceButton(
                                        icon = Icons.Default.Download,
                                        title = stringResource(if (state.projectImporting) R.string.projects_importing else R.string.projects_zip_file),
                                        enabled = !state.workspaceImportInProgress(),
                                        modifier = Modifier.weight(1f),
                                        onClick = { importZipLauncher.launch("*/*") },
                                        loading = state.projectImporting,
                                    )
                                    ImportSourceButton(
                                        icon = Icons.Default.Code,
                                        title = stringResource(if (state.gitCloneRunning) R.string.projects_cloning else R.string.projects_git_url),
                                        enabled = !state.workspaceImportInProgress(),
                                        modifier = Modifier.weight(1f),
                                        onClick = { showGitDialog = true },
                                        loading = state.gitCloneRunning,
                                    )
                                }
                                Surface(
                                    modifier = Modifier.fillMaxWidth().clickable(enabled = !state.workspaceImportInProgress()) {
                                        showGitHubDialog = true
                                        if (state.githubAuthStatus == GitHubAuthStatus.CONNECTED && state.githubRepositories.isEmpty()) onRefreshGitHub()
                                    },
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(13.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Row(Modifier.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Code, null, tint = OrqenEmerald, modifier = Modifier.size(19.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                state.githubLogin?.let { stringResource(R.string.projects_github_account, it) } ?: stringResource(R.string.projects_connect_github),
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                stringResource(if (state.githubLogin != null) R.string.projects_browse_repositories else R.string.projects_sign_in_repositories),
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                (state.projectImportMessage ?: state.gitCloneMessage)?.let { message ->
                                    Text(message, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
            }
            state.appUpdate?.let { update ->
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { showUpdateDialog = true },
                        shape = RoundedCornerShape(20.dp),
                        color = OrqenEmerald.copy(alpha = 0.11f),
                        border = BorderStroke(1.dp, OrqenEmerald.copy(alpha = 0.45f)),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(shape = CircleShape, color = OrqenEmerald.copy(alpha = 0.18f), modifier = Modifier.size(46.dp)) {
                                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Download, null, tint = OrqenEmerald) }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Orqen ${update.versionName}", fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.ws_update_ready), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(stringResource(R.string.ws_update), color = OrqenEmerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
            item(key = "project-account-filter") {
                ProjectAccountFilterHeader(accountFilter, accountKey, order,
                    onAccount = { chosenAccountKey = it }, onOrder = { orderName = it.name })
            }
            if (state.projects.isNotEmpty() && projects.isEmpty()) {
                item {
                    Text(stringResource(R.string.projects_account_filter_empty), Modifier.padding(vertical = 14.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else if (projects.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = OrqenEmerald.copy(alpha = 0.15f),
                                modifier = Modifier.size(56.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = OrqenEmerald,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                stringResource(R.string.projects_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                stringResource(R.string.workspace_home_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                lineHeight = 20.sp,
                            )
                        }
                    }
                }
            } else {
                items(projects, key = { it.id }) { project ->
                    val run = parallelRuns[project.id]
                    val badge = state.workspaceProjectWorkBadge(project.id, run, queuedStates[project.id],
                        recentCompletion.takeIf { it == completionOwner }, plannedWorkPending = project.id in pendingPlans)
                    ProjectCard(
                        project = project,
                        linkedGitHubLogin = state.projectGitHubAccounts[project.id],
                        deleting = state.deletingProjectId == project.id,
                        workBadge = badge,
                        live = state.workspaceProjectLiveStatus(project.id, run, badge),
                        workModelLabel = run?.takeIf { it.projectId == project.id && it.running }
                            ?.let { "${it.providerLabel} · ${it.model}" },
                        notificationBlock = notificationBlock.takeIf { project.id == ownerId && activeBadge != null },
                        onNotificationSettings = { openRuntimeNoticeSettings(context, it) },
                        onOpen = { onOpen(project) },
                        onRename = { onRenameProject(project.id, it) },
                        onFindDeletionRepository = onFindDeletionRepository,
                        onAuthorizeRepositoryDeletion = onAuthorizeRepositoryDeletion,
                        onCheckRepositoryDeletion = onCheckRepositoryDeletion,
                        githubAuthStatus = state.githubAuthStatus,
                        githubLogin = state.githubLogin,
                        githubUserCode = state.githubUserCode,
                        onGenerateNewGitHubCode = onGenerateNewGitHubCode,
                        onDelete = { name, keyword, repository -> onDeleteProject(project.id, name, keyword, repository) },
                    )
                }
            }
        }
    }
    if (showCreate) AlertDialog(
        onDismissRequest = { showCreate = false },
        title = { Text(stringResource(R.string.an_create_project)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.ws_project_name)) }, singleLine = true)
                Text(stringResource(R.string.project_type), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = 2) {
                    listOf(ProjectType.GAME, ProjectType.WEBSITE, ProjectType.ANDROID, ProjectType.GENERAL).forEach { type ->
                        AssistChip(onClick = { category = type },
                            label = { Text(stringResource(projectCategoryLabel(type))) },
                            leadingIcon = { if (category == type) Icon(Icons.Default.Check, null, Modifier.size(16.dp)) })
                    }
                }
                when (category) {
                    ProjectType.ANDROID -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(AndroidTemplate.COMPOSE, AndroidTemplate.XML).forEach { template ->
                                AssistChip(onClick = { androidTemplate = template },
                                    label = { Text(stringResource(if (template == AndroidTemplate.XML)
                                        R.string.project_type_xml else R.string.project_type_compose)) },
                                    leadingIcon = { if (androidTemplate == template) Icon(Icons.Default.Check, null, Modifier.size(16.dp)) })
                            }
                        }
                        Text(stringResource(R.string.an_template_info, 28, 36),
                            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ProjectType.GAME -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), maxItemsInEachRow = 2) {
                            listOf(GameProjectFormat.WEB, GameProjectFormat.APK, GameProjectFormat.GODOT).forEach { format ->
                                val label = when (format) {
                                    GameProjectFormat.WEB -> R.string.project_type_browser_game
                                    GameProjectFormat.APK -> R.string.project_type_android_game
                                    GameProjectFormat.GODOT -> R.string.project_type_godot
                                }
                                AssistChip(onClick = { gameFormat = format },
                                    label = { Text(stringResource(label)) },
                                    leadingIcon = { if (gameFormat == format) Icon(Icons.Default.Check, null, Modifier.size(16.dp)) })
                            }
                        }
                    }
                    else -> Unit
                }
                val description = when (category) {
                    ProjectType.GAME -> when (gameFormat) {
                        GameProjectFormat.WEB -> R.string.project_type_browser_game_desc
                        GameProjectFormat.APK -> R.string.project_type_android_game_desc
                        GameProjectFormat.GODOT -> R.string.project_type_godot_desc
                    }
                    ProjectType.WEBSITE -> R.string.project_type_website_desc
                    ProjectType.ANDROID -> if (androidTemplate == AndroidTemplate.XML) R.string.project_type_xml_desc else R.string.project_type_compose_desc
                    ProjectType.GENERAL -> R.string.project_type_general_desc
                }
                Text(stringResource(description), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (name.isNotBlank()) {
                    Text(stringResource(R.string.ws_terminal_folder, "/workspace/${projectSlug(name)}"),
                        fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (category) {
                    ProjectType.GAME -> onCreateGame(name, gameFormat)
                    ProjectType.ANDROID -> onCreateAndroid(name, androidTemplate)
                    ProjectType.WEBSITE -> onCreate(name, true)
                    ProjectType.GENERAL -> onCreate(name, false)
                }
                showCreate = false
                name = ""
                category = ProjectType.GENERAL
                androidTemplate = AndroidTemplate.COMPOSE
                gameFormat = GameProjectFormat.WEB
            }, enabled = name.isNotBlank()) { Text(stringResource(R.string.ws_create)) }
        },
        dismissButton = { TextButton(onClick = { showCreate = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
    if (showGitDialog) AlertDialog(
        onDismissRequest = { if (!state.gitCloneRunning) showGitDialog = false },
        icon = { Icon(Icons.Default.Code, null, tint = OrqenEmerald) },
        title = { Text(stringResource(R.string.ws_clone_git_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.ws_clone_git_desc), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.5.sp)
                OutlinedTextField(
                    value = gitUrl,
                    onValueChange = { gitUrl = it },
                    label = { Text(stringResource(R.string.ws_https_git_url)) },
                    placeholder = { Text("https://github.com/owner/repository.git") },
                    singleLine = true,
                )
                state.gitCloneMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp) }
            }
        },
        confirmButton = {
            Button(
                enabled = gitUrl.isNotBlank() && !state.workspaceImportInProgress(),
                onClick = { onCloneGit(gitUrl); showGitDialog = false; gitUrl = "" },
            ) { Text(if (state.gitCloneRunning) stringResource(R.string.projects_cloning) else stringResource(R.string.ws_clone_project)) }
        },
        dismissButton = { TextButton(onClick = { showGitDialog = false }, enabled = !state.gitCloneRunning) { Text(stringResource(R.string.action_cancel)) } },
    )
    if (showGitHubDialog) {
        val clipboard = LocalClipboardManager.current
        val filteredRepositories = state.githubRepositories.filter { repository ->
            repositorySearch.isBlank() || repository.fullName.contains(repositorySearch, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { if (!state.gitCloneRunning) showGitHubDialog = false },
            icon = { Icon(Icons.Default.Code, null, tint = OrqenEmerald) },
            title = { Text(state.githubLogin?.let { stringResource(R.string.projects_github_account, it) } ?: stringResource(R.string.projects_connect_github)) },
            text = {
                Column {
                if (state.githubAuthStatus == GitHubAuthStatus.CONNECTED ||
                    state.githubAuthStatus in setOf(GitHubAuthStatus.DISCONNECTED, GitHubAuthStatus.ERROR) &&
                    state.githubAccounts.isNotEmpty()) {
                    GitHubAccountPicker(state, onAddGitHubAccount, onSwitchGitHubAccount)
                }
                when (state.githubAuthStatus) {
                    GitHubAuthStatus.DISCONNECTED, GitHubAuthStatus.ERROR -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            state.githubMessage ?: stringResource(R.string.ws_github_signin_desc),
                            color = if (state.githubAuthStatus == GitHubAuthStatus.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        Button(onClick = onStartGitHubLogin, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ws_github_signin)) }
                    }
                    GitHubAuthStatus.STARTING -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(state.githubMessage ?: stringResource(R.string.ws_github_starting))
                    }
                    GitHubAuthStatus.AWAITING_USER -> Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.ws_github_enter_code), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { state.githubUserCode?.let { clipboard.setText(AnnotatedString(it)) } },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                state.githubUserCode.orEmpty(),
                                modifier = Modifier.padding(16.dp),
                                textAlign = TextAlign.Center,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                letterSpacing = 2.sp,
                            )
                        }
                        Text(stringResource(R.string.ws_github_tap_code), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(
                            onClick = onGenerateNewGitHubCode,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.ws_github_new_code))
                        }
                    }
                    GitHubAuthStatus.CONNECTED -> Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(state.githubMessage ?: stringResource(R.string.ws_github_select_repo), modifier = Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            IconButton(onClick = onRefreshGitHub, enabled = !state.githubRepositoriesLoading) {
                                Icon(Icons.Default.Refresh, stringResource(R.string.ws_github_refresh_repos))
                            }
                        }
                        OutlinedTextField(
                            value = repositorySearch,
                            onValueChange = { repositorySearch = it },
                            placeholder = { Text(stringResource(R.string.ws_github_search_repos)) },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (state.githubRepositoriesLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 350.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filteredRepositories, key = { it.fullName }) { repository ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth().clickable(enabled = !state.workspaceImportInProgress()) {
                                        showGitHubDialog = false
                                        onCloneGitHub(repository)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                ) {
                                    Row(Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(if (repository.private) Icons.Default.Key else Icons.Default.Code, null, modifier = Modifier.size(17.dp), tint = OrqenEmerald)
                                        Spacer(Modifier.width(9.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(repository.fullName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${if (repository.private) stringResource(R.string.ws_repo_private) else stringResource(R.string.ws_repo_public)} · ${repository.defaultBranch}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
            },
            confirmButton = {
                if (state.githubAuthStatus == GitHubAuthStatus.CONNECTED) {
                    TextButton(onClick = { showGitHubDialog = false }) { Text(stringResource(R.string.action_close)) }
                }
            },
            dismissButton = {
                if (state.githubAuthStatus == GitHubAuthStatus.CONNECTED) {
                    TextButton(onClick = { onDisconnectGitHub(); showGitHubDialog = false }) { Text(stringResource(R.string.ws_disconnect)) }
                } else if (state.githubAuthStatus != GitHubAuthStatus.STARTING) {
                    TextButton(onClick = { showGitHubDialog = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        )
    }
    val update = state.appUpdate
    if (showUpdateDialog && update != null) {
        val canInstall = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()
        val downloading = state.appUpdateStatus == AppUpdateStatus.DOWNLOADING
        val installing = state.appUpdateStatus == AppUpdateStatus.INSTALLING
        val total = state.appUpdateTotalBytes
        val downloaded = state.appUpdateDownloadedBytes
        val progress = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
        AlertDialog(
            onDismissRequest = { if (!installing) showUpdateDialog = false },
            icon = { Icon(Icons.Default.Download, null, tint = OrqenEmerald, modifier = Modifier.size(34.dp)) },
            title = { Text(stringResource(R.string.ws_update_to, update.versionName), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(update.notes.ifBlank { stringResource(R.string.ws_update_default_notes) })
                    if (update.sizeBytes > 0) Text(stringResource(R.string.ws_update_download_size, formatMegabytes(update.sizeBytes)), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    if (!canInstall) {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                                Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.ws_update_allow_unknown_apps), fontSize = 13.sp)
                            }
                        }
                    }
                    if (downloading) {
                        if (total > 0) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            if (total > 0) stringResource(R.string.ws_update_downloading_progress, formatMegabytes(downloaded), formatMegabytes(total), (progress * 100).toInt()) else stringResource(R.string.ws_update_downloading, formatMegabytes(downloaded)),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (installing) Text(stringResource(R.string.ws_update_verified_installing), color = OrqenTeal, fontSize = 13.sp)
                    state.appUpdateError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !downloading && !installing,
                    onClick = {
                        if (!canInstall && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            permissionLauncher.launch(
                                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")),
                            )
                        } else {
                            onInstallUpdate()
                        }
                    },
                ) {
                    Text(when { !canInstall -> stringResource(R.string.ws_grant_permission); downloading -> stringResource(R.string.ws_downloading_ellipsis); installing -> stringResource(R.string.tools_installing); else -> stringResource(R.string.ws_download_and_install) })
                }
            },
            dismissButton = { if (!installing) TextButton(onClick = { showUpdateDialog = false }) { Text(stringResource(R.string.ws_later)) } },
        )
    }
}

@Composable
private fun ImportSourceButton(
    icon: ImageVector,
    title: String,
    enabled: Boolean,
    loading: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(46.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 10.dp),
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        else Icon(icon, null, Modifier.size(17.dp))
        Spacer(Modifier.width(7.dp))
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun ApiStatusChip(state: AppUiState, onSettings: () -> Unit, onPing: () -> Unit) {
    val dotColor = when (state.apiPingStatus) {
        ApiPingStatus.OK -> OrqenTeal
        ApiPingStatus.FAILED -> MaterialTheme.colorScheme.error
        ApiPingStatus.PINGING -> OrqenEmerald
        ApiPingStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }
    val agentTitle = state.agentKind.localizedTitle()
    val providerTitle = state.provider.kind.localizedTitle()
    val providerLabel = when {
        state.agentKind == AgentKind.ANTIGRAVITY ->
            state.antigravityModel.ifBlank { agentTitle }
        state.provider.model.isNotBlank() -> state.provider.model
        state.provider.baseUrl.isNotBlank() -> {
            runCatching { java.net.URI(state.provider.baseUrl).host ?: providerTitle }
                .getOrDefault(providerTitle)
        }
        else -> providerTitle
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable(onClick = onSettings).padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        ) {
            // Status dot
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, CircleShape),
            )
            Spacer(Modifier.width(8.dp))
            // Model / provider name
            Text(
                text = providerLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
            // Ping button
            IconButton(
                onClick = onPing,
                modifier = Modifier.size(28.dp),
            ) {
                if (state.apiPingStatus == ApiPingStatus.PINGING) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = OrqenEmerald)
                } else {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.ws_ping_api),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private enum class RuntimeNoticeBlock { APP, CHANNEL, PROMOTION }

private fun runtimeNoticeBlock(context: android.content.Context): RuntimeNoticeBlock? {
    if (!androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()) return RuntimeNoticeBlock.APP
    val manager = context.getSystemService(android.app.NotificationManager::class.java)
    val channel = manager.getNotificationChannel("runtime")
    if (channel?.importance == android.app.NotificationManager.IMPORTANCE_NONE) return RuntimeNoticeBlock.CHANNEL
    if (Build.VERSION.SDK_INT >= 36 && runCatching { !manager.canPostPromotedNotifications() }.getOrDefault(false))
        return RuntimeNoticeBlock.PROMOTION
    return null
}

private fun openRuntimeNoticeSettings(context: android.content.Context, block: RuntimeNoticeBlock) {
    val action = when (block) {
        RuntimeNoticeBlock.APP -> Settings.ACTION_APP_NOTIFICATION_SETTINGS
        RuntimeNoticeBlock.CHANNEL -> Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
        RuntimeNoticeBlock.PROMOTION -> "android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS"
    }
    val intent = Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    if (block == RuntimeNoticeBlock.CHANNEL) intent.putExtra(Settings.EXTRA_CHANNEL_ID, "runtime")
    runCatching { context.startActivity(intent) }.onFailure {
        runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"))) }
    }
}

internal fun projectWorkLabel(status: ProjectWorkBadge): Int = when (status) {
    ProjectWorkBadge.WORKING -> R.string.ws_project_work_active
    ProjectWorkBadge.EDITING -> R.string.ws_project_work_editing
    ProjectWorkBadge.BUILDING -> R.string.an_android_build
    ProjectWorkBadge.TERMINAL -> R.string.ws_terminal_running
    ProjectWorkBadge.WAITING_APPROVAL -> R.string.vm_waiting_approval
    ProjectWorkBadge.VERIFYING -> R.string.ws_project_work_verifying
    ProjectWorkBadge.QUEUED -> R.string.ws_project_work_queued
    ProjectWorkBadge.INTERRUPTED -> R.string.ws_project_work_interrupted
    ProjectWorkBadge.NEEDS_REVIEW -> R.string.ws_project_work_review
    ProjectWorkBadge.FAILED -> R.string.ws_project_work_failed
    ProjectWorkBadge.COMPLETED -> R.string.ws_project_work_completed
}

@Composable
private fun ProjectWorkStatus(
    status: ProjectWorkBadge,
    appearance: ProjectWorkAppearance,
    live: ProjectLiveStatus?,
    modelLabel: String?,
) {
    val file = live?.file
    val label = when {
        file != null -> stringResource(when (file.operation) {
            WorkspaceFileOperation.READ -> R.string.project_live_reading
            WorkspaceFileOperation.EDIT -> R.string.project_live_editing
            WorkspaceFileOperation.COPY -> R.string.project_live_copying
            WorkspaceFileOperation.DELETE -> R.string.project_live_deleting
            WorkspaceFileOperation.CHECK -> R.string.project_live_checking
        }, file.basename)
        live?.localBuildStage != null -> androidStageLabel(live.localBuildStage)
        live?.detailLabel != null -> stringResource(live.detailLabel)
        else -> stringResource(projectWorkLabel(status))
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = appearance.statusBackground,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (status) {
                ProjectWorkBadge.FAILED -> Icon(
                    Icons.Default.Warning, contentDescription = null, tint = appearance.statusIcon,
                    modifier = Modifier.size(14.dp),
                )
                ProjectWorkBadge.COMPLETED -> Icon(
                    Icons.Default.Check, contentDescription = null, tint = appearance.statusIcon,
                    modifier = Modifier.size(14.dp),
                )
                else -> if (status.spinning()) CircularProgressIndicator(
                    modifier = Modifier.size(14.dp), strokeWidth = 1.5.dp, color = appearance.statusIcon,
                ) else Box(Modifier.size(8.dp).background(appearance.statusIcon, CircleShape))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!modelLabel.isNullOrBlank()) Text(modelLabel,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            live?.startedAtMillis?.takeIf { it > 0 }?.let { ProjectWorkElapsed(it) }
        }
    }
}

@Composable
private fun ProjectWorkElapsed(startedAt: Long) {
    val elapsed by produceState(0L, startedAt) {
        val initial = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
        val base = android.os.SystemClock.elapsedRealtime()
        while (true) {
            value = (initial + android.os.SystemClock.elapsedRealtime() - base) / 1000L
            kotlinx.coroutines.delay(1000L)
        }
    }
    Text(android.text.format.DateUtils.formatElapsedTime(elapsed),
        style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, maxLines = 1)
}

internal fun projectCategoryLabel(type: ProjectType): Int = when (type) {
    ProjectType.GAME -> R.string.project_type_game
    ProjectType.WEBSITE -> R.string.project_type_website
    ProjectType.ANDROID -> R.string.project_type_android
    ProjectType.GENERAL -> R.string.project_type_general
}

@Composable
private fun ProjectCard(
    project: Project,
    linkedGitHubLogin: String?,
    deleting: Boolean,
    workBadge: ProjectWorkBadge?,
    live: ProjectLiveStatus?,
    workModelLabel: String?,
    notificationBlock: RuntimeNoticeBlock?,
    onNotificationSettings: (RuntimeNoticeBlock) -> Unit,
    onOpen: () -> Unit,
    onRename: (String) -> Unit,
    onFindDeletionRepository: suspend (String) -> String?,
    onAuthorizeRepositoryDeletion: () -> Unit,
    onCheckRepositoryDeletion: suspend (String, String) -> com.orqen.harness.cloud.ProjectDeletionAccess,
    onDelete: (String, String, String?) -> Unit,
    githubAuthStatus: GitHubAuthStatus,
    githubLogin: String?,
    githubUserCode: String?,
    onGenerateNewGitHubCode: () -> Unit,
) {
    var menuOpen by rememberSaveable(project.id) { mutableStateOf(false) }
    var showRename by rememberSaveable(project.id) { mutableStateOf(false) }
    var showDelete by rememberSaveable(project.id) { mutableStateOf(false) }
    var renameText by rememberSaveable(project.id) { mutableStateOf(project.name) }
    val appearance = projectWorkAppearance(workBadge.takeUnless { deleting }, MaterialTheme.colorScheme)
    Card(
        Modifier.fillMaxWidth().clickable(enabled = !deleting, onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = appearance.card),
        border = BorderStroke(1.dp, appearance.border),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 14.dp, top = 9.dp, end = 14.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(42.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            when (project.type) {
                                ProjectType.ANDROID -> Icons.Default.Android
                                ProjectType.GAME -> Icons.Default.PlayArrow
                                ProjectType.WEBSITE -> Icons.Default.Language
                                ProjectType.GENERAL -> Icons.Default.Folder
                            },
                            null, Modifier.size(20.dp),
                            tint = if (project.type == ProjectType.ANDROID) OrqenTeal else OrqenEmerald,
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(project.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (deleting) stringResource(R.string.ws_delete_in_progress) else when {
                            project.type != ProjectType.GENERAL -> stringResource(projectCategoryLabel(project.type))
                            project.kind == ProjectKind.QUICK_PROJECT -> stringResource(R.string.projects_quick_project)
                            else -> project.localizedDescription()
                        },
                        color = if (deleting) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, enabled = !deleting) {
                        Icon(Icons.Default.MoreVert, stringResource(R.string.ws_project_options))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        notificationBlock?.let { blocked ->
                            DropdownMenuItem(
                                text = { Text(stringResource(if (blocked == RuntimeNoticeBlock.PROMOTION)
                                    R.string.ws_enable_work_live_updates else R.string.ws_enable_work_notifications)) },
                                leadingIcon = { Icon(Icons.Default.Notifications, null) },
                                onClick = { menuOpen = false; onNotificationSettings(blocked) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.ws_rename_project)) },
                            leadingIcon = { Icon(Icons.Default.Edit, null) },
                            onClick = { menuOpen = false; renameText = project.name; showRename = true },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.ws_delete_project)) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; showDelete = true },
                        )
                    }
                }
            }
            if (workBadge != null && !deleting) ProjectWorkStatus(workBadge, appearance, live, workModelLabel)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ProjectGitHubAccountLabel(linkedGitHubLogin)
                com.orqen.harness.cloud.importedGitHubRepository(project.description)?.let { repository ->
                    Text(repository, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("/workspace/${project.slug}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${project.language} · ${project.localizedUpdatedAt()}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (deleting) ProjectDeletionStripe()
    }
    if (showRename && !deleting) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text(stringResource(R.string.ws_rename_project)) },
            text = { OutlinedTextField(renameText, { renameText = it }, label = { Text(stringResource(R.string.ws_project_name)) }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onRename(renameText); showRename = false }, enabled = renameText.isNotBlank()) { Text(stringResource(R.string.action_save)) } },
            dismissButton = { TextButton(onClick = { showRename = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (showDelete && !deleting) {
        ProjectDeleteDialog(
            project = project,
            onFindRepository = onFindDeletionRepository,
            onAuthorizeRepositoryDeletion = onAuthorizeRepositoryDeletion,
            onCheckRepositoryDeletion = onCheckRepositoryDeletion,
            githubAuthStatus = githubAuthStatus,
            githubLogin = githubLogin,
            githubUserCode = githubUserCode,
            onGenerateNewGitHubCode = onGenerateNewGitHubCode,
            onDelete = { name, keyword, repository ->
                showDelete = false
                onDelete(name, keyword, repository)
            },
            onDismiss = { showDelete = false },
        )
    }
}

@Composable
private fun ProjectWorkspaceNavigation(
    selectedTab: WorkspaceTab, running: Boolean, onSelect: (WorkspaceTab) -> Unit,
) {
    ImeOccludedBottomBar {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.navigationBarsPadding()) {
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().selectableGroup()) {
                    listOf(WorkspaceTab.CHAT, WorkspaceTab.FILES, WorkspaceTab.CHANGES).forEach { tab ->
                        val selected = selectedTab == tab
                        val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        Row(
                            Modifier.weight(1f).heightIn(min = 54.dp)
                                .selectable(selected = selected, role = Role.Tab, onClick = {
                                    onSelect(tab)
                                }).padding(horizontal = 6.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (tab == WorkspaceTab.CHANGES && running) {
                                BadgedBox(badge = {
                                    Badge()
                                }) {
                                    Icon(tab.icon, null, Modifier.size(19.dp), tint = tint)
                                }
                            } else {
                                Icon(tab.icon, null, Modifier.size(19.dp), tint = tint)
                            }
                            Spacer(Modifier.width(9.dp))
                            Text(
                                stringResource(tab.labelRes),
                                color = tint, style = MaterialTheme.typography.labelMedium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProjectWorkspaceHeading(
    name: String, chat: ProjectChat?, selected: WorkspaceTab, linkedGitHubLogin: String?, onChats: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth().combinedClickable(
            onClickLabel = stringResource(R.string.workspace_switch_chat), onClick = onChats,
            onLongClick = { Toast.makeText(context, name, Toast.LENGTH_LONG).show() },
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f, fill = false)) {
            Text(name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (selected == WorkspaceTab.CHAT) chat?.localizedTitle() ?: stringResource(R.string.tab_chat)
                else stringResource(if (selected == WorkspaceTab.PREVIEW) R.string.workspace_more_browser else selected.labelRes),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            ProjectGitHubAccountLabel(linkedGitHubLogin)
        }
        Icon(Icons.Default.KeyboardArrowDown, null, Modifier.padding(start = 3.dp).size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConcurrentProjectChatScreen(
    state: AppUiState,
    queuedVoiceRows: List<ChatMessage>,
    onBack: () -> Unit,
    onSwitchChat: (String) -> Unit,
    onContinueHere: () -> Unit,
    hasSavedWork: (AppUiState) -> Boolean,
    onResumeSavedWork: () -> Unit,
    onDeleteChat: (String) -> Unit,
    onDeleteChats: (Set<String>) -> Unit,
    conflictFor: (String, String, ProviderProfile?, String?) -> MainViewModel.ParallelConflict?,
    apiReady: Boolean,
    loadDraft: (String, String) -> String,
    saveDraft: (String, String, String) -> Unit,
    onStartParallel: (String, String, String, MainViewModel.ParallelConflict?) -> Boolean,
    onPickAttachments: (String, String, List<Uri>) -> Unit,
    onRemoveDraftAttachment: (String, String, String) -> Unit,
    onOpenProjectFile: (String, String) -> Unit,
    onOpenFilesPush: (String) -> Unit,
    onRepairLocalGit: (String) -> Unit,
    onManageRepository: (String) -> Unit,
    onOpenTerminal: () -> Unit,
    onTerminalRun: (String) -> Unit,
    onTerminalInput: (String) -> Unit,
    onTerminalInterrupt: () -> Unit,
    onTerminalStop: () -> Unit,
    onTerminalClear: () -> Unit,
    onUploadSelectionToWorkspace: WorkspaceUploadHandler,
    listTransferFolders: WorkspaceFolderLoader,
    onTransferFiles: WorkspaceTransferHandler,
    onDeleteSelectedFiles: WorkspaceDeleteHandler,
    onCancelFilesPush: (String, String) -> Unit,
    onConfirmFilesPush: (String, String, String, com.orqen.harness.cloud.FilesPushMode) -> Unit,
    listDirectory: suspend (String, String) -> List<WorkspaceEntry>,
    previewProjectFile: suspend (String, String) -> OpenedFileState,
    browserRoot: suspend (String) -> java.io.File?,
    permissionMode: com.orqen.harness.runtime.PermissionMode,
    onSavePermissions: (String, String, com.orqen.harness.runtime.PermissionMode) -> Unit,
    onForgetEdits: (String) -> Unit,
    onCreateChat: (String) -> Unit,
    toolLaneAvailable: Boolean,
    onEnterTool: (WorkspaceToolHandoff) -> Boolean,
    projectProviderPicker: ProjectProviderPicker,
    projectModels: ComposerModelSettings?,
) {
    val project = state.readOnlyProject ?: return
    val activeChat = state.readOnlyProjectChats.firstOrNull { it.id == state.readOnlyChatId }
    var tab by rememberSaveable(project.id) { mutableStateOf(WorkspaceTab.CHAT) }
    val parallelChatPush = state.filesPushByProject[project.id]
    LaunchedEffect(parallelChatPush?.ticket) {
        if (parallelChatPush?.requestedFromChat != null &&
            parallelChatPush.requestedFromChat == activeChat?.id) tab = WorkspaceTab.FILES
    }
    var changedList by rememberSaveable(project.id, activeChat?.id) { mutableStateOf(false) }
    var previewFromChanges by remember(project.id) { mutableStateOf<String?>(null) }
    val back: () -> Unit = {
        when {
            changedList && tab == WorkspaceTab.CHANGES -> changedList = false
            tab == WorkspaceTab.PREVIEW -> tab = WorkspaceTab.CHAT
            else -> onBack()
        }
    }
    BackHandler(onBack = back)
    val attachmentOwner = project.id to activeChat?.id.orEmpty()
    val attachments = state.parallelAttachments[attachmentOwner].orEmpty()
    val importing = attachmentOwner in state.parallelImporting
    val context = LocalContext.current
    var cameraUri by rememberSaveable(project.id, activeChat?.id) { mutableStateOf<String?>(null) }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = cameraUri?.let(Uri::parse)
        cameraUri = null
        if (saved && uri != null && activeChat != null) onPickAttachments(project.id, activeChat.id, listOf(uri))
    }
    val parallelRuns by com.orqen.harness.runtime.ParallelProjectWork.snapshots.collectAsStateWithLifecycle()
    val parallel = parallelRuns[project.id]
    val parallelChat = parallel?.takeIf { it.chatId == state.readOnlyChatId }
    val workChat = activeChat?.mode == ProjectChatMode.WORK
    val anotherChatWorking = parallel?.running == true && parallelChat == null
    val full = parallelRuns.values.count { it.running } >= com.orqen.harness.runtime.ParallelProjectWork.MAX_EXTRA_PROJECTS
    val canActivate = toolLaneAvailable && parallelRuns.values.none { it.running }
    val messages = (parallelChat?.messages ?: state.readOnlyMessages) + queuedVoiceRows
    val listState = rememberLazyListState()
    val chatTabState = rememberSaveableStateHolder()
    var showChats by rememberSaveable { mutableStateOf(false) }
    var projectAiOpen by rememberSaveable(project.id) { mutableStateOf(false) }
    var startOnProviders by remember(project.id, activeChat?.id) { mutableStateOf(false) }
    var confirm by remember(project.id, activeChat?.id) { mutableStateOf<Pair<MainViewModel.ParallelConflict, () -> Unit>?>(null) }
    confirm?.let { (collision, send) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(R.string.parallel_work_duplicate_title)) },
            text = { Text(stringResource(R.string.parallel_work_duplicate_body, collision.label)) },
            confirmButton = { TextButton(onClick = { confirm = null; send() }) { Text(stringResource(R.string.parallel_composer_confirm)) } },
            dismissButton = { TextButton(onClick = { confirm = null; startOnProviders = true; projectAiOpen = true }) {
                Text(stringResource(R.string.parallel_composer_choose_other))
            } },
        )
    }
    var approvedShare by remember(project.id, activeChat?.id) { mutableStateOf<MainViewModel.ParallelConflict?>(null) }
    if (projectAiOpen) ComposerModelSheet(
        projectModels,
        projectProviderPicker.copy(startOnProviders = startOnProviders),
        onDismiss = { projectAiOpen = false },
    )

    LaunchedEffect(state.readOnlyChatId, messages.size) {
        if (messages.isNotEmpty()) listState.scrollToItem(messages.lastIndex)
    }

    if (showChats) {
        ProjectChatsSheet(
            chats = state.readOnlyProjectChats,
            activeChatId = state.readOnlyChatId,
            switchingEnabled = true,
            allowCreate = parallel?.running != true,
            allowDelete = parallel?.takeIf { it.projectId == project.id }?.running != true,
            onDismiss = { showChats = false },
            onCreate = { onCreateChat(project.id); showChats = false },
            onSwitch = { chatId ->
                onSwitchChat(chatId)
                showChats = false
            },
            onDelete = onDeleteChat,
            onDeleteMany = onDeleteChats,
        )
    }

    val scopedStatus = concurrentWorkspaceStatus(project, activeChat?.id, messages, parallelChat, permissionMode,
        stringResource(R.string.ws_project_work_active), stringResource(R.string.vm_waiting_approval))
    val root by produceState<java.io.File?>(null, project.id, project.rootPath) { value = browserRoot(project.id) }
    val topAction by produceState(
        projectTopBarAction(project, androidDetected = false, godotDetected = false, webDetected = false),
        com.orqen.harness.workflow.WorkspaceWorkflowBinding(project), root,
    ) {
        val selectedRoot = root
        value = if (selectedRoot != null) withContext(Dispatchers.IO) {
            com.orqen.harness.workflow.WorkspaceWorkflowBinding(project).resolve(selectedRoot).topBarAction()
        } else projectTopBarAction(project, androidDetected = false, godotDetected = false, webDetected = false)
    }
    var toolWaiting by remember(project.id, activeChat?.id) { mutableStateOf<WorkspaceToolHandoff?>(null) }
    fun requestTool(tool: WorkspaceEntryTool) {
        val id = activeChat?.id ?: return
        val request = WorkspaceToolHandoff(project.id, id, tool, com.orqen.harness.workflow.WorkspaceWorkflowBinding(project))
        if (!canActivate || !onEnterTool(request)) toolWaiting = request
    }
    toolWaiting?.let { request ->
        AlertDialog(onDismissRequest = { toolWaiting = null },
            title = { Text(stringResource(R.string.parallel_native_tool_title)) },
            text = { Text(stringResource(R.string.parallel_native_tool_busy)) },
            confirmButton = { TextButton(enabled = canActivate, onClick = {
                if (onEnterTool(request)) toolWaiting = null
            }) { Text(stringResource(R.string.parallel_native_tool_open)) } },
            dismissButton = { TextButton(onClick = { toolWaiting = null }) { Text(stringResource(R.string.action_cancel)) } })
    }
    var showHistory by remember(project.id, activeChat?.id) { mutableStateOf(false) }
    if (showHistory) ChatWorkHistoryDialog(messages = messages, onDismiss = { showHistory = false })
    var showRecovery by remember(project.id) { mutableStateOf(false) }
    if (showRecovery) ProjectFileRecoveryDialog(project, busy = parallel?.running == true,
        onRestored = { showRecovery = false; tab = WorkspaceTab.FILES }, onDismiss = { showRecovery = false })
    var showExport by remember(project.id, activeChat?.id) { mutableStateOf(false) }
    val shareScope = rememberCoroutineScope()
    if (showExport) AlertDialog(onDismissRequest = { showExport = false },
        title = { Text(stringResource(R.string.overflow_export_chat)) },
        text = { Text(stringResource(R.string.parallel_export_scope)) },
        confirmButton = { TextButton(onClick = {
            showExport = false
            val transcript = chatExportText(context, messages, scopedStatus)
            shareScope.launch {
                runCatching { shareChatTranscriptFile(context, transcript) }.onFailure {
                    Toast.makeText(context, R.string.chat_export_failed, Toast.LENGTH_LONG).show()
                }
            }
        }) { Text(stringResource(R.string.chat_export_share_file)) } },
        dismissButton = { TextButton(onClick = { showExport = false }) { Text(stringResource(R.string.action_cancel)) } })
    val browserInTopBar = topAction == ProjectTopBarAction.WEBSITE || topAction == ProjectTopBarAction.WEB_GAME
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    ProjectWorkspaceHeading(project.name, activeChat, tab, state.projectGitHubAccounts[project.id]) {
                        showChats = true
                    }
                },
                navigationIcon = { IconButton(onClick = back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.workspace_home_title))
                } },
                actions = {
                    when (topAction) {
                        ProjectTopBarAction.WEBSITE, ProjectTopBarAction.WEB_GAME ->
                            WebWorkspaceToolIcon(project.id, topAction == ProjectTopBarAction.WEB_GAME) {
                                tab = WorkspaceTab.PREVIEW
                            }
                        ProjectTopBarAction.ANDROID_APK ->
                            AndroidBuildStatusIcon(state, project.id) { requestTool(WorkspaceEntryTool.APK) }
                        ProjectTopBarAction.APK_GAME ->
                            ConcurrentApkToolIcon(state, project.id, topAction == ProjectTopBarAction.APK_GAME) {
                                requestTool(WorkspaceEntryTool.APK)
                            }
                        ProjectTopBarAction.GODOT_GAME ->
                            IconButton(onClick = { requestTool(WorkspaceEntryTool.GODOT) }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Default.SportsEsports, stringResource(R.string.local_godot_title), modifier = Modifier.size(20.dp))
                            }
                        ProjectTopBarAction.NO_GAME_TARGET -> IconButton(onClick = {
                            Toast.makeText(context, R.string.project_game_target_not_detected, Toast.LENGTH_LONG).show()
                        }) { Icon(Icons.Default.SportsEsports, stringResource(R.string.project_type_game)) }
                        null -> Unit
                    }
                    ProjectToolsMenu(projectName = project.name, workTools = buildList {
                        add(WorkspaceTool(R.string.cloud_existing_title, R.string.cloud_existing_menu_desc, Icons.Default.Code) {
                            onManageRepository(project.id)
                        })
                        add(WorkspaceTool(R.string.project_ai_configuration, R.string.project_ai_configuration_desc, Icons.Default.Settings) {
                            startOnProviders = false; projectAiOpen = true
                        })
                        add(WorkspaceTool(R.string.tab_terminal, R.string.workspace_tools_terminal_desc, WorkspaceTab.TERMINAL.icon) {
                            onOpenTerminal()
                            tab = WorkspaceTab.TERMINAL
                        })
                        if (!browserInTopBar) add(WorkspaceTool(R.string.workspace_more_browser, R.string.workspace_tools_browser_desc, Icons.Default.Language) {
                            tab = WorkspaceTab.PREVIEW
                        })
                        add(WorkspaceTool(R.string.tab_swarms, R.string.workspace_tools_swarms_desc, WorkspaceTab.SWARMS.icon) {
                            requestTool(WorkspaceEntryTool.SWARMS)
                        })
                        add(WorkspaceTool(R.string.project_recovery_title, R.string.project_recovery_desc, Icons.Default.History) {
                            showRecovery = true
                        })
                        add(WorkspaceTool(R.string.ws_forget_project_edits, R.string.ws_forget_project_edits_desc, Icons.Default.Lock) {
                            onForgetEdits(project.id)
                        })
                    }, chatTools = listOf(
                        WorkspaceTool(R.string.overflow_work_history, R.string.workspace_tools_history_desc, Icons.Default.History) { showHistory = true },
                        WorkspaceTool(R.string.overflow_export_chat, R.string.workspace_tools_export_desc, Icons.Default.Share) { showExport = true },
                    ))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            ProjectWorkspaceNavigation(tab, parallel?.running == true) {
                if (it == WorkspaceTab.CHANGES) changedList = false
                if (it == WorkspaceTab.FILES) previewFromChanges = null
                tab = it
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            if (tab == WorkspaceTab.TERMINAL) {
                LaunchedEffect(project.id, project.rootPath) { onOpenTerminal() }
                val terminal = state.scopedTerminals[project.id]?.takeIf { it.rootPath == project.rootPath }
                val path = terminal?.cwd ?: "/workspace/${project.slug}"
                key(project.id, project.rootPath) {
                    TerminalScreen(
                        lines = terminal?.lines.orEmpty(), isRunning = terminal?.command != null,
                        onRun = onTerminalRun, onInput = onTerminalInput, onInterrupt = onTerminalInterrupt,
                        onClear = onTerminalClear, onToggleTheme = {}, themeMode = state.themeMode,
                        title = stringResource(R.string.workspace_project_terminal), subtitle = "$path · Ubuntu PRoot",
                        liveOutput = terminal?.liveOutput.orEmpty(), currentCommand = terminal?.command,
                        promptPath = path, onStop = onTerminalStop, showThemeAction = false,
                        showQuickCommands = false, compactHeader = true,
                    )
                }
            } else if (tab == WorkspaceTab.FILES) {
                key(project.id) {
                    ConcurrentWorkspaceFiles(
                        project = project,
                        folderUploadEnabled = parallel?.running != true && state.filesPushByProject[project.id]?.busy != true,
                        uploadSelection = onUploadSelectionToWorkspace,
                        transferAccess = FilesTransferAccess(
                            project.id, project.rootPath,
                            parallel?.running != true && state.filesPushByProject[project.id]?.busy != true,
                            listTransferFolders, onTransferFiles, onDeleteSelectedFiles,
                        ),
                        transferRevision = state.workspaceTransferRevisions[project.id] ?: 0,
                        push = state.filesPushByProject[project.id]?.takeIf {
                            it.requestedFromChat == null || it.requestedFromChat == activeChat?.id
                        },
                        onOpenPush = { onOpenFilesPush(project.id) },
                        onRepairGit = { onRepairLocalGit(project.id) },
                        onCancelPush = { onCancelFilesPush(project.id, it) },
                        onConfirmPush = { ticket, message, mode -> onConfirmFilesPush(project.id, ticket, message, mode) },
                        load = { listDirectory(project.id, it) },
                        preview = { previewProjectFile(project.id, it) },
                        openExternal = { onOpenProjectFile(project.id, it) },
                        liveFile = parallel?.takeIf { it.running }?.liveFile,
                        initialPath = previewFromChanges,
                    )
                }
            } else if (tab == WorkspaceTab.CHANGES) {
                if (changedList) {
                    TextButton(onClick = { changedList = false }) { Text(stringResource(R.string.ai_status_tab)) }
                    val paths = parallelChat?.changedPaths.orEmpty()
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (paths.isEmpty()) item { Text(stringResource(R.string.parallel_no_verified_changes), Modifier.padding(16.dp)) }
                        items(paths, key = { it }) { path ->
                            TextButton(onClick = { previewFromChanges = path; tab = WorkspaceTab.FILES }) {
                                Text(path, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                } else AiStatusTab(scopedStatus, onViewChanges = { changedList = true },
                    onShareLarge = ::shareChatTranscriptFile,
                    approvalContent = { scopedStatus.pendingApproval?.let { request ->
                        ApprovalCard(request, { tool, allow, remember ->
                            parallelChat?.let { com.orqen.harness.runtime.ParallelProjectWork.respond(it.id, tool.approvalId, allow, remember) }
                        }, showUnavailableRemember = true)
                    } },
                )
            } else if (tab == WorkspaceTab.PREVIEW) {
                val selectedRoot = root
                if (selectedRoot != null) key(project.id) {
                    val entry = selectedRoot.takeIf { project.type == ProjectType.GAME }
                        ?.let(com.orqen.harness.runtime.GameProjectMarkers::browserEntry)
                        ?.let { com.orqen.harness.browser.WorkspacePathHandler.buildWorkspaceUrl(it) }
                    BrowserWorkspaceScreen(projectId = project.id, workspaceRoot = selectedRoot, initialPreviewUrl = entry,
                        concurrentView = true, isAgentRunning = parallelChat?.running == true,
                        onStop = { parallelChat?.takeIf { it.running }?.let { com.orqen.harness.runtime.ParallelProjectWork.stop(it.id) } })
                } else Text(stringResource(R.string.parallel_workspace_root_missing), Modifier.padding(16.dp))
            } else {
            if (parallelChat?.running != true) {
                val notice = when {
                    anotherChatWorking -> R.string.parallel_work_approval_other_chat
                    full -> R.string.parallel_composer_busy
                    !apiReady -> R.string.parallel_composer_api
                    else -> null
                }
                notice?.let { Text(stringResource(it), Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall) }
                if (canActivate) TextButton(onClick = onContinueHere) {
                    Text(stringResource(R.string.parallel_composer_full_workspace))
                }
            }
            if (importing) Text(stringResource(R.string.parallel_attachment_importing),
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall)
            if (parallelChat?.messages == null) parallelChat?.problem?.let {
                Text(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall)
            }
            Box(Modifier.weight(1f)) {
            chatTabState.SaveableStateProvider("${project.id}/${activeChat?.id.orEmpty()}") {
            ChatTab(
                messages = messages,
                approval = parallelChat?.takeIf { it.running }?.approval,
                liveProcess = scopedStatus.liveProcess,
                isRunning = parallelChat?.running == true,
                liveChatActivity = parallelChat?.running == true,
                liveAnswer = ProjectChatProse.filter(parallelChat?.liveAnswer.orEmpty()),
                onSend = { text, _ ->
                    (activeChat?.let { onStartParallel(project.id, it.id, text, approvedShare) } == true)
                        .also { if (it) approvedShare = null }
                },
                interceptSend = intercept@{ text, accepted ->
                    val id = activeChat?.id ?: return@intercept false
                    val conflict = conflictFor(project.id, id, null, null)
                    if (conflict == null || approvedShare?.covers(conflict) == true) false else {
                        confirm = conflict to { if (onStartParallel(project.id, id, text, conflict)) {
                            approvedShare = null
                            accepted()
                        } }
                        true
                    }
                },
                onStop = { parallelChat?.takeIf { it.running }?.let { com.orqen.harness.runtime.ParallelProjectWork.stop(it.id) } },
                onApproval = { request, allow, remember ->
                    parallelChat?.let { com.orqen.harness.runtime.ParallelProjectWork.respond(it.id, request.approvalId, allow, remember) }
                },
                listState = listState,
                taskStartedAtMillis = scopedStatus.taskStartedAtMillis,
                taskFinishedAtMillis = scopedStatus.taskFinishedAtMillis,
                thinkingActive = false,
                agentKind = projectProviderPicker.runtime ?: state.agentKind,
                pendingAttachments = attachments,
                onAttach = {},
                onAddAttachments = { uris -> activeChat?.let { onPickAttachments(project.id, it.id, uris) } },
                onTakePhoto = {
                    runCatching {
                        val uri = createCameraPhotoUri(context)
                        cameraUri = uri.toString()
                        photo.launch(uri)
                    }.onFailure {
                        cameraUri = null
                        Toast.makeText(context, context.getString(R.string.chat_camera_unavailable), Toast.LENGTH_LONG).show()
                    }
                },
                onRemoveAttachment = { item -> activeChat?.let { onRemoveDraftAttachment(project.id, it.id, item) } },
                onOpenAttachment = { onOpenProjectFile(project.id, it.relativePath) },
                onRunInTerminal = {},
                readOnly = !workChat,
                readOnlyBlocked = !canActivate,
                onContinueHere = onContinueHere,
                attachmentsBusy = importing,
                onOpenComposerModels = { startOnProviders = false; projectAiOpen = true },
                onResumeInterruptedTask = onResumeSavedWork.takeIf { hasSavedWork(state) },
                composerSendEnabled = parallel?.running != true && !full && !importing,
                projectProviderPicker = projectProviderPicker,
                projectCallPermissions = activeChat?.let { chat ->
                    ComposerPermissionSettings(permissionMode) { mode -> onSavePermissions(project.id, chat.id, mode) }
                },
                composerModels = projectModels,
                draft = remember(project.id, activeChat?.id) { activeChat?.let { loadDraft(project.id, it.id) }.orEmpty() },
                draftKey = "${project.id}/${activeChat?.id.orEmpty()}",
                onDraftChange = { text -> activeChat?.let { saveDraft(project.id, it.id, text) } },
                telemetryDisplayConfig = state.telemetryDisplayConfig,
                telemetryProvider = projectProviderPicker.selectedLabel,
                telemetryModel = parallelChat?.takeIf { it.running }?.model ?: projectModels?.active.orEmpty(),
            )
            }
            }
            }
        }
    }
}

@Composable
private fun ConcurrentWorkspaceFiles(
    project: Project,
    folderUploadEnabled: Boolean,
    uploadSelection: WorkspaceUploadHandler,
    transferAccess: FilesTransferAccess,
    transferRevision: Int,
    push: WorkspaceFilesPushState?,
    onOpenPush: () -> Unit,
    onRepairGit: () -> Unit,
    onCancelPush: (String) -> Unit,
    onConfirmPush: (String, String, com.orqen.harness.cloud.FilesPushMode) -> Unit,
    load: suspend (String) -> List<WorkspaceEntry>,
    preview: suspend (String) -> OpenedFileState,
    openExternal: (String) -> Unit,
    liveFile: WorkspaceFileActivity?,
    initialPath: String? = null,
) {
    val scope = rememberCoroutineScope()
    var revision by remember { mutableIntStateOf(0) }
    val directories = remember(revision) { mutableStateMapOf<String, List<WorkspaceEntry>>() }
    val loading = remember(revision) { mutableStateMapOf<String, Boolean>() }
    fun loadFolder(folder: String) {
        if (loading[folder] == true) return
        loading[folder] = true
        scope.launch {
            try { directories[folder] = load(folder) }
            finally { loading[folder] = false }
        }
    }
    var lastTransferRevision by remember { mutableIntStateOf(transferRevision) }
    LaunchedEffect(transferRevision) {
        if (lastTransferRevision != transferRevision) {
            lastTransferRevision = transferRevision
            revision++
        }
    }
    LaunchedEffect(revision) { loadFolder("") }
    val folderUpload = rememberWorkspaceUpload(project, folderUploadEnabled, uploadSelection) {
        revision++
    }
    var openPath by remember(initialPath) { mutableStateOf(initialPath) }
    var previewRevision by remember { mutableIntStateOf(0) }
    push?.destination?.let { destination ->
        GitCommitMessageDialog(
            requestKey = push.ticket,
            projectName = project.name,
            description = stringResource(R.string.files_push_confirm_destination, destination.repository, destination.branch),
            detail = stringResource(R.string.files_push_confirm_changes) + "\n\n" +
                stringResource(R.string.files_push_mode_disclosure),
            onDismiss = { onCancelPush(push.ticket) },
            onCommitAndPush = {},
            buildAvailable = push.canTrackAndroidBuild,
            onScopedPush = { message, mode -> onConfirmPush(push.ticket, message, mode) },
        )
    }
    val path = openPath
    if (path != null) {
        val file by produceState(OpenedFileState(path), path, previewRevision) { value = preview(path) }
        FileViewerScreen(file, editingAllowed = false, onClose = { openPath = null },
            onBeginEdit = {}, onDraftChange = {}, onCancelEdit = {}, onSave = {},
            onReload = { previewRevision++ }, onDismissConflict = {})
    } else key(revision) {
        FilesTab(
            files = com.orqen.harness.model.WorkspaceEntryOrder.sortTree(directories.values.flatten()),
            loading = loading[""] == true,
            suggestedProjectRoot = null, fileActivity = liveFile,
            onRefresh = { revision++ },
            onLoadDirectory = ::loadFolder,
            onOpenFile = { openPath = it.path }, onPreviewFile = { openPath = it.path },
            onOpenFileExternally = openExternal, onUseSuggestedProjectRoot = {},
            selectionMode = false, exportSelection = ExportSelection(), exportRunning = false, exportEnabled = false,
            onEnterSelection = {}, onCancelSelection = {}, onToggleSelection = {}, onSelectAll = {}, onDownloadSelection = {},
            fileOpsEnabled = false, browseOnly = true, onReaTarget = { null },
            transferAccess = transferAccess,
            onUploadFolderInto = folderUpload.openFolder,
            onUploadInto = folderUpload.openFiles,
            folderUploadBusy = folderUpload.busy,
            gitRepository = true, gitEnabled = push?.busy != true,
            onReviewScopedPush = onOpenPush, gitPushStatus = push?.message,
            onRepairLocalGit = onRepairGit,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun WorkspaceScreen(
    state: AppUiState,
    toolHandoff: WorkspaceToolHandoff? = null,
    onToolHandoffConsumed: () -> Unit = {},
    onBack: () -> Unit,
    selectedSkill: String?,
    onSelectSkill: (String) -> Unit,
    onClearSkill: () -> Unit,
    onSend: (String, String?) -> Boolean,
    onConfirmIdea: (String, Set<Int>, String) -> Unit,
    onStop: () -> Unit,
    onResumeInterruptedTask: () -> Unit,
    onSaveChatContext: (String, com.orqen.harness.intelligence.ContextLimitSettings) -> Unit,
    onSaveProjectPermissions: (String, String, com.orqen.harness.runtime.PermissionMode) -> Unit,
    composerModels: ComposerModelSettings?,
    projectDefaultModels: ComposerModelSettings?,
    projectComposerProvider: ProviderProfile,
    projectProviderPicker: ProjectProviderPicker,
    // Chat message long-press menu: edit a sent prompt, or an assistant answer's displayed copy.
    onEditMessage: (String) -> Unit,
    onReviseChatMessage: (String, String) -> Boolean = { _, _ -> false },
    onSendChatReply: (String, String, String?) -> Boolean = { _, _, _ -> false },
    onEditAssistantCopy: (String, String) -> Unit,
    onSteerFollowUp: (String) -> Unit,
    onRemoveFollowUp: (String) -> Unit,
    onApproval: (ToolRequest, Boolean, Boolean) -> Unit,
    onForgetManagedProjectEdits: () -> Unit,
    onRefreshFiles: () -> Unit,
    onLoadProjectDirectory: (String) -> Unit,
    onCreateWorkspaceEntry: (String, String, Boolean) -> Unit,
    onReviewFilesPush: (String) -> Unit,
    onRepairLocalGit: (String) -> Unit,
    onCancelFilesPush: (String, String) -> Unit,
    onConfirmFilesPush: (String, String, String, com.orqen.harness.cloud.FilesPushMode) -> Unit,
    onLinkGitHubRepository: () -> Unit,
    onRenameWorkspaceEntry: (String, String) -> Unit,
    onDeleteWorkspaceEntry: (String) -> Unit,
    onUploadSelectionToWorkspace: WorkspaceUploadHandler,
    listTransferFolders: WorkspaceFolderLoader,
    onTransferFiles: WorkspaceTransferHandler,
    onDeleteSelectedFiles: WorkspaceDeleteHandler,
    onShareWorkspaceFile: (String) -> Unit,
    onSurveyWorkspaceEntry: (String, Boolean) -> Unit,
    onSaveWorkspaceFileCopy: (String, Uri) -> Unit,
    onSaveWorkspaceFolderZip: (String, Uri) -> Unit,
    onOpenWorkspaceFileExternally: (String) -> Unit,
    onOpenFile: (WorkspaceEntry) -> Unit,
    onCloseFile: () -> Unit,
    onReviewGitDiff: (String) -> Unit,
    onCloseGitDiff: () -> Unit,
    onBeginFileEdit: () -> Unit,
    onUpdateFileDraft: (String) -> Unit,
    onCancelFileEdit: () -> Unit,
    onSaveFile: () -> Unit,
    onReloadFile: () -> Unit,
    onDismissFileConflict: () -> Unit,
    onUndoChanges: () -> Unit,
    onKeepChanges: () -> Unit,
    onUndoFileChange: (String) -> Unit,
    onKeepFileChange: (String) -> Unit,
    onCreateChat: () -> Unit,
    onSwitchChat: (String) -> Unit,
    onDeleteChat: (String) -> Unit,
    onDeleteChats: (Set<String>) -> Unit,
    onTerminalRun: (String) -> Unit,
    onTerminalInput: (String) -> Unit,
    onTerminalInterrupt: () -> Unit,
    onTerminalPrepare: (String) -> Unit,
    onTerminalDraftConsumed: () -> Unit,
    onTerminalOpened: () -> Unit,
    onTerminalStop: () -> Unit,
    onTerminalClear: () -> Unit,
    onUseSuggestedProjectRoot: () -> Unit,
    onExportProject: (Uri, ExportSelection) -> Unit,
    onReaTarget: (String) -> ReaTarget?,
    onAddAttachments: (List<Uri>) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onOpenAttachment: (ChatAttachment) -> Unit,
    onBuildAndRunAndroid: () -> Unit,
    onAndroidAction: (AndroidAction) -> Unit,
    onProjectGitHubActionsOnly: (Boolean?) -> Unit,
    onRebuildAndReinstall: () -> Unit,
    onImportOriginalSigningKey: (Uri, String, CharArray, CharArray?, String) -> Unit,
    onExplicitLocalAndroidBuild: () -> Unit,
    onExplicitCloudAndroidBuild: () -> Unit,
    onPrepareFlutterCi: () -> Unit,
    onRefreshAndroidDashboard: () -> Unit,
    onShareAndroidApk: () -> Unit,
    onSaveAndroidApk: (Uri) -> Unit,
    onOpenAndroidAppDetails: () -> Unit,
    onUninstallAndroidApp: () -> Unit,
    onOpenAndroidIssue: (AndroidBuildIssue) -> Unit,
    onAndroidHealthFix: (AndroidHealthFix) -> Unit,
    onRefreshAndroidHealth: () -> Unit,
    onStartAndroidLogcat: () -> Unit,
    onStopAndroidLogcat: () -> Unit,
    onToggleAndroidLogcatPause: () -> Unit,
    onClearAndroidLogcat: () -> Unit,
    onAndroidLogcatQuery: (String) -> Unit,
    onAndroidLogcatLevel: (AndroidLogLevel) -> Unit,
    onOpenAndroidLogLine: (AndroidLogLine) -> Unit,
    onCancelAndroidBuild: () -> Unit,
    onCleanAndroid: () -> Unit,
    onInstallAndroidTools: () -> Unit,
    onInstallCloudApk: () -> Unit = {},
    onDownloadCloudApk: () -> Unit = {},
    onInstallCloudApkPath: (String?) -> Unit = { onInstallCloudApk() },
    onDownloadCloudApkPath: (String?) -> Unit = { onDownloadCloudApk() },
    onRetryPendingCloudBuild: () -> Unit = {},
    onConfirmFirstApkRelease: (String, String) -> Unit = { _, _ -> },
    onReconnectGitHubForWorkflows: () -> Unit = {},
    onSyncLatestCloudBuild: () -> Unit = {},
    onLoadCloudStepLog: (suspend (com.orqen.harness.cloud.CloudStepLogTarget) -> String)? = null,
    onLoadCloudRunTimeline: (suspend (com.orqen.harness.cloud.CloudRunTimelineTarget) -> com.orqen.harness.cloud.CloudRunTimeline)? = null,
    onOpenCloudRun: (String) -> Unit = {},
    onUpdateChatDraft: (String) -> Unit = {},
    // Overflow menu / context indicator wiring. Every one of these is a real ViewModel action:
    // there is no menu entry that only dismisses itself.
    onToggleSwarms: () -> Unit = {},
    onSaveSwarmConfig: (com.orqen.harness.swarm.SwarmConfig) -> Unit = {},
) {
    // Leaving while a terminal command runs asks whether to stop it or keep it running.
    var confirmLeaveTerminal by rememberSaveable { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableStateOf(WorkspaceTab.CHAT) }
    var statusShowsChanges by rememberSaveable(state.activeProject?.id, state.activeChatId) { mutableStateOf(false) }
    val requestBack: () -> Unit = {
        when {
            selectedTab == WorkspaceTab.CHANGES && statusShowsChanges -> statusShowsChanges = false
            selectedTab !in setOf(WorkspaceTab.CHAT, WorkspaceTab.FILES, WorkspaceTab.CHANGES) -> selectedTab = WorkspaceTab.CHAT
            state.projectTerminalRunning -> confirmLeaveTerminal = true
            else -> onBack()
        }
    }
    BackHandler(onBack = requestBack)
    state.workspaceGitDiff?.let { WorkspaceGitDiffDialog(it, onCloseGitDiff) }
    if (confirmLeaveTerminal) {
        AlertDialog(
            onDismissRequest = { confirmLeaveTerminal = false },
            title = { Text(stringResource(R.string.ws_terminal_leave_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.ws_terminal_leave_body,
                        state.projectTerminalCommand ?: stringResource(R.string.workspace_project_terminal),
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeaveTerminal = false
                    onTerminalStop()
                    onBack()
                }) { Text(stringResource(R.string.ws_terminal_leave_stop)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { confirmLeaveTerminal = false }) { Text(stringResource(R.string.cancel)) }
                    TextButton(onClick = {
                        confirmLeaveTerminal = false
                        onBack()
                    }) { Text(stringResource(R.string.ws_terminal_leave_keep)) }
                }
            },
        )
    }
    val context = LocalContext.current
    val visibleLiveAnswer = remember(state.liveAnswer) { ProjectChatProse.filter(state.liveAnswer) }
    val webEngine = remember(context) { com.orqen.harness.browser.UniversalBrowserEngine.getInstance(context) }
    val browserAgentProjects by webEngine.projectBrowserActivity.collectAsStateWithLifecycle()
    val thisBrowserIsActive = state.activeProject?.id?.let(browserAgentProjects::containsKey) == true
    var pendingAndroidAction by remember {
        mutableStateOf<Pair<com.orqen.harness.workflow.WorkspaceWorkflowBinding, AndroidAction>?>(null)
    }
    // Overflow-menu surfaces. Each one is backed by real state, never a decorative item.
    var showWorkHistory by rememberSaveable { mutableStateOf(false) }
    var showFileRecovery by remember(state.activeProject?.id) { mutableStateOf(false) }
    if (showFileRecovery) state.activeProject?.let { project ->
        ProjectFileRecoveryDialog(project, busy = state.isRunning || state.projectTerminalRunning || state.androidBuildRunning,
            onRestored = onRefreshFiles, onDismiss = { showFileRecovery = false })
    }
    var showSwarmSettings by rememberSaveable { mutableStateOf(false) }
    var exportSelection by remember(state.activeProject?.id) { mutableStateOf(ExportSelection()) }
    var exportSelectionMode by remember(state.activeProject?.id) { mutableStateOf(false) }
    var showChatExport by remember { mutableStateOf(false) }
    var chatExportSnapshot by remember { mutableStateOf<String?>(null) }
    val transcriptScope = rememberCoroutineScope()
    val saveChatLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val transcript = chatExportSnapshot
        chatExportSnapshot = null
        if (uri != null) {
            transcriptScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(transcript)
                        requireNotNull(context.contentResolver.openOutputStream(uri, "w")).use {
                            it.write(transcript.toByteArray(Charsets.UTF_8))
                        }
                    }.isSuccess
                }
                Toast.makeText(context, AppStrings.get(context, if (saved) R.string.chat_export_saved else R.string.chat_export_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }
    if (showChatExport) {
        AlertDialog(
            onDismissRequest = { showChatExport = false; chatExportSnapshot = null },
            title = { Text(stringResource(R.string.overflow_export_chat)) },
            text = { Text(stringResource(R.string.chat_export_description)) },
            confirmButton = {
                TextButton(onClick = {
                    showChatExport = false
                    saveChatLauncher.launch("Orqen-chat.txt")
                }) { Text(stringResource(R.string.chat_export_save_file)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    val transcript = chatExportSnapshot ?: return@TextButton
                    showChatExport = false
                    chatExportSnapshot = null
                    transcriptScope.launch {
                        runCatching { shareChatTranscriptFile(context, transcript) }.onFailure {
                            Toast.makeText(context, AppStrings.get(context, R.string.chat_export_failed), Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text(stringResource(R.string.chat_export_share_file)) }
            },
        )
    }
    val exportProjectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
        onResult = { uri -> if (uri != null) onExportProject(uri, exportSelection) },
    )
    val attachmentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = onAddAttachments,
    )
    val folderUpload = rememberWorkspaceUpload(
        state.activeProject, !state.isRunning && !state.projectTerminalRunning &&
            !state.androidBuildRunning && !state.projectExportRunning,
        onUploadSelectionToWorkspace,
    )
    val currentFilesProjectId = state.activeProject?.id
    var pendingCopyPath by rememberSaveable(currentFilesProjectId) { mutableStateOf<String?>(null) }
    var pendingCopyProject by rememberSaveable(currentFilesProjectId) { mutableStateOf<String?>(null) }
    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
        onResult = { uri ->
            val path = pendingCopyPath
            if (uri != null && path != null && pendingCopyProject != null && pendingCopyProject == currentFilesProjectId) {
                onSaveWorkspaceFileCopy(path, uri)
            }
            pendingCopyPath = null
            pendingCopyProject = null
        },
    )
    var pendingFolderZip by rememberSaveable(currentFilesProjectId) { mutableStateOf<String?>(null) }
    var pendingZipProject by rememberSaveable(currentFilesProjectId) { mutableStateOf<String?>(null) }
    val saveFolderZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
        onResult = { uri ->
            val path = pendingFolderZip
            if (uri != null && path != null && pendingZipProject != null && pendingZipProject == currentFilesProjectId) {
                onSaveWorkspaceFolderZip(path, uri)
            }
            pendingFolderZip = null
            pendingZipProject = null
        },
    )
    var workspacePreviewOnly by rememberSaveable(currentFilesProjectId) { mutableStateOf(false) }
    var pendingPhotoUri by rememberSaveable { mutableStateOf<String?>(null) }
    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
        onResult = { saved ->
            val uri = pendingPhotoUri?.let(Uri::parse)
            pendingPhotoUri = null
            if (saved && uri != null) onAddAttachments(listOf(uri))
        },
    )
    val unknownAppsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()) {
                pendingAndroidAction?.takeIf { (binding, _) -> binding.matches(state.activeProject) }
                    ?.let { (_, action) -> onAndroidAction(action) }
            } else {
                Toast.makeText(context, context.getString(R.string.ws_allow_app_installs), Toast.LENGTH_LONG).show()
            }
            pendingAndroidAction = null
        },
    )
    val saveApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive"),
        onResult = { uri -> if (uri != null) onSaveAndroidApk(uri) },
    )
    val chatListState = rememberLazyListState()
    var userScrolledUp by rememberSaveable { mutableStateOf(false) }

    if (showWorkHistory) {
        ChatWorkHistoryDialog(messages = state.messages, onDismiss = { showWorkHistory = false })
    }
    if (showSwarmSettings) {
        SwarmSettingsDialog(
            config = state.swarmConfig,
            models = state.swarmModelChoices,
            providerSupported = state.swarmModelChoices.isNotEmpty(),
            onDismiss = { showSwarmSettings = false },
            onSave = { updated ->
                onSaveSwarmConfig(updated)
                showSwarmSettings = false
            },
        )
    }

    val waitingDiscussionIds = state.pendingDiscussionTurns[
        state.activeProject?.id.orEmpty() to state.activeChatId.orEmpty()
    ].orEmpty()
    val liveChatActivity = !state.cloudBuildRunning && (state.isRunning || state.liveThinking) ||
        state.telemetryDisplayConfig.showAgentActivity && state.liveProcess.isNotEmpty()
    val chatItemCount = state.messages.size +
        (if (visibleLiveAnswer.isNotBlank()) 1 else 0) +
        (if (liveChatActivity) 1 else 0) +
        (if (state.pendingApproval != null) 1 else 0)

    LaunchedEffect(state.activeChatId) {
        userScrolledUp = false
        if (chatItemCount > 0) chatListState.scrollToItem(chatItemCount - 1)
    }

    // Only a finger drag pauses follow mode; our own scrolls (and the Latest button) must not.
    val chatDragged by chatListState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(chatDragged) {
        if (chatDragged) userScrolledUp = true
    }
    // Reaching the bottom again, by hand or via Latest, re-enables follow mode.
    LaunchedEffect(chatListState.isScrollInProgress) {
        if (!chatListState.isScrollInProgress && !chatListState.canScrollForward) {
            userScrolledUp = false
        }
    }
    // A new run always starts following.
    LaunchedEffect(state.isRunning) {
        if (state.isRunning) userScrolledUp = false
    }

    // Follow new tokens/updates unless the user has scrolled up to read.
    LaunchedEffect(
        state.messages.size,
        state.messages.lastOrNull()?.text?.length,
        visibleLiveAnswer.length,
        state.liveProcess.size,
        state.liveProcess.lastOrNull()?.detail,
        state.pendingApproval,
        state.isRunning,
        waitingDiscussionIds,
        liveChatActivity,
    ) {
        if (chatItemCount <= 0 || userScrolledUp || chatDragged) return@LaunchedEffect
        // Don't gate on canScrollForward: this runs before the new item is laid out, so the list
        // still looks "at bottom". Scrolling past the end is clamped, so this is a no-op when already there.
        chatListState.scrollToItem(chatItemCount - 1)
        // The newest item can be taller than the screen; land on its end, not its top.
        chatListState.scrollBy(100_000f)
    }

    // Approvals must remain reachable while watching the live Browser or working in another tab.
    state.pendingApproval?.takeIf { selectedTab != WorkspaceTab.CHAT }?.let { approval ->
        AlertDialog(
            onDismissRequest = { },
            title = { Text(stringResource(R.string.ws_review_action)) },
            text = {
                Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                    Text(approval.explanation)
                    approval.affectedPaths.take(8).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Column {
                    TextButton(onClick = { onApproval(approval, true, false) }) { Text(stringResource(R.string.ws_allow_once)) }
                    if (approval.canRememberForProject) {
                        TextButton(onClick = { onApproval(approval, true, true) }) { Text(stringResource(if (approval.toolName == "verify_godot") R.string.godot_allow_this_game else R.string.ws_allow_project_edits)) }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { onApproval(approval, false, false) }) { Text(stringResource(R.string.ws_reject)) } },
        )
    }
    var showChats by rememberSaveable { mutableStateOf(false) }
    var showAndroidBuild by rememberSaveable(state.activeProject?.id, state.activeProject?.rootPath) { mutableStateOf(false) }
    var openGodotTools by remember(state.activeProject?.id) { mutableStateOf(false) }
    LaunchedEffect(toolHandoff, state.activeProject?.id, state.activeChatId) {
        val request = toolHandoff ?: return@LaunchedEffect
        if (request.matches(state.activeProject?.id, state.activeChatId) &&
            request.binding?.matches(state.activeProject) != false) {
            when (request.tool) {
                WorkspaceEntryTool.TERMINAL -> { selectedTab = WorkspaceTab.TERMINAL; onTerminalOpened() }
                WorkspaceEntryTool.SWARMS -> selectedTab = WorkspaceTab.SWARMS
                WorkspaceEntryTool.APK -> showAndroidBuild = true
                WorkspaceEntryTool.GODOT -> openGodotTools = true
                WorkspaceEntryTool.GITHUB -> onLinkGitHubRepository()
            }
        }
        onToolHandoffConsumed()
    }

    val pushProject = state.activeProject
    val scopedPush = pushProject?.id?.let(state.filesPushByProject::get)?.takeIf {
        it.requestedFromChat == null || it.requestedFromChat == state.activeChatId
    }
    LaunchedEffect(scopedPush?.ticket) {
        if (scopedPush?.requestedFromChat != null) selectedTab = WorkspaceTab.FILES
    }
    if (pushProject != null && selectedTab == WorkspaceTab.FILES) scopedPush?.destination?.let { destination ->
        GitCommitMessageDialog(
            requestKey = scopedPush.ticket,
            projectName = pushProject.name,
            description = stringResource(R.string.files_push_confirm_destination, destination.repository, destination.branch),
            detail = stringResource(R.string.files_push_confirm_changes) + "\n\n" +
                stringResource(R.string.files_push_mode_disclosure),
            onDismiss = { onCancelFilesPush(pushProject.id, scopedPush.ticket) },
            onCommitAndPush = {},
            buildAvailable = scopedPush.canTrackAndroidBuild,
            onScopedPush = { message, mode -> onConfirmFilesPush(pushProject.id, scopedPush.ticket, message, mode) },
        )
    }

    val activeChat = state.projectChats.firstOrNull { it.id == state.activeChatId }
    val requestAndroidAction: (AndroidAction) -> Unit = { action ->
        val mayInstall = action in setOf(AndroidAction.INSTALL, AndroidAction.RUN, AndroidAction.BUILD_AND_RUN)
        if (mayInstall && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            state.activeProject?.let { project ->
                pendingAndroidAction = com.orqen.harness.workflow.WorkspaceWorkflowBinding(project) to action
                unknownAppsLauncher.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            }
        } else {
            onAndroidAction(action)
        }
    }

    LaunchedEffect(state.projectExportSucceededAtMillis) {
        if (state.projectExportSucceededAtMillis != null) {
            exportSelectionMode = false
            exportSelection = ExportSelection()
        }
    }

    val projectAction = if (state.workspaceActionResolved) state.resolvedWorkspaceAction
        else projectTopBarAction(state.activeProject, androidDetected = false, godotDetected = false, webDetected = false)
    if (showAndroidBuild) {
        AndroidDashboardScreen(
            state = state,
            onProjectGitHubActionsOnly = onProjectGitHubActionsOnly,
            onClose = { onStopAndroidLogcat(); showAndroidBuild = false },
            onAction = requestAndroidAction,
            onRebuildAndReinstall = onRebuildAndReinstall.takeIf {
                projectAction == ProjectTopBarAction.ANDROID_APK
            },
            onImportOriginalSigningKey = onImportOriginalSigningKey.takeIf {
                projectAction == ProjectTopBarAction.ANDROID_APK
            },
            onBuildLocally = onExplicitLocalAndroidBuild.takeIf {
                projectAction == ProjectTopBarAction.ANDROID_APK
            },
            onBuildOnGitHub = onExplicitCloudAndroidBuild.takeIf {
                projectAction == ProjectTopBarAction.ANDROID_APK
            },
            buildDetails = if (projectAction == ProjectTopBarAction.ANDROID_APK) ({
                TopBarApkBuildManager(
                    state = state,
                    fullPage = true,
                    onConfirmFirstRelease = onConfirmFirstApkRelease,
                    onReconnectGitHub = onReconnectGitHubForWorkflows,
                    onCancelBuild = onCancelAndroidBuild.takeUnless {
                        state.cloudBuild?.filesPushObserved == true && !state.androidBuildRunning
                    },
                    onLoadRunTimeline = onLoadCloudRunTimeline,
                    onLoadStepLog = onLoadCloudStepLog,
                    onSyncLatest = { onRefreshAndroidDashboard(); onSyncLatestCloudBuild() },
                    onInstallApkPath = onInstallCloudApkPath,
                    onDownloadApkPath = onDownloadCloudApkPath,
                    onInstallLocalApk = { requestAndroidAction(AndroidAction.INSTALL) },
                    onSaveLocalApk = { state.androidApkInfo?.let { saveApkLauncher.launch(it.fileName) } },
                    onOpenRun = onOpenCloudRun,
                )
            }) else null,
            onCancelBuild = onCancelAndroidBuild,
            onRefresh = onRefreshAndroidDashboard,
            onInstallTools = onInstallAndroidTools,
            onShareApk = onShareAndroidApk,
            onSaveApk = { state.androidApkInfo?.let { saveApkLauncher.launch(it.fileName) } },
            onOpenAppDetails = onOpenAndroidAppDetails,
            onUninstallApp = onUninstallAndroidApp,
            onOpenIssue = { issue -> showAndroidBuild = false; onOpenAndroidIssue(issue) },
            onHealthFix = onAndroidHealthFix,
            onRefreshHealth = onRefreshAndroidHealth,
            onStartLogcat = onStartAndroidLogcat,
            onStopLogcat = onStopAndroidLogcat,
            onToggleLogcatPause = onToggleAndroidLogcatPause,
            onClearLogcat = onClearAndroidLogcat,
            onLogcatQuery = onAndroidLogcatQuery,
            onLogcatLevel = onAndroidLogcatLevel,
            onOpenLogLine = { line -> showAndroidBuild = false; onOpenAndroidLogLine(line) },
        )
        return
    }

    // If a file is open, show the FileViewerScreen on top
    if (state.openedFile != null) {
        FileViewerScreen(
            file = state.openedFile,
            editingAllowed = !workspacePreviewOnly && !state.isRunning && !state.projectTerminalRunning && !state.androidBuildRunning,
            onClose = {
                workspacePreviewOnly = false
                onCloseFile()
                selectedTab = WorkspaceTab.FILES
            },
            onBeginEdit = onBeginFileEdit,
            onDraftChange = onUpdateFileDraft,
            onCancelEdit = onCancelFileEdit,
            onSave = onSaveFile,
            onReload = onReloadFile,
            onDismissConflict = onDismissFileConflict,
        )
        return
    }

    if (showChats) {
        ProjectChatsSheet(
            chats = state.projectChats,
            activeChatId = state.activeChatId,
            switchingEnabled = !state.isRunning,
            onDismiss = { showChats = false },
            onCreate = {
                onCreateChat()
                showChats = false
                selectedTab = WorkspaceTab.CHAT
            },
            onSwitch = { chatId ->
                onSwitchChat(chatId)
                showChats = false
                selectedTab = WorkspaceTab.CHAT
            },
            onDelete = onDeleteChat,
            onDeleteMany = onDeleteChats,
        )
    }
    val previewInTopBar = projectAction == ProjectTopBarAction.WEBSITE || projectAction == ProjectTopBarAction.WEB_GAME
    var projectAiOpen by rememberSaveable(state.activeProject?.id) { mutableStateOf(false) }
    if (projectAiOpen) ComposerModelSheet(projectDefaultModels, projectProviderPicker, onDismiss = { projectAiOpen = false })
    val projectName = state.activeProject?.name.orEmpty()
    val projectPermissionControls = state.activeProject?.id?.let { projectId ->
        state.activeChatId?.let { chatId ->
            ComposerPermissionSettings(state.projectPermissionMode) { mode ->
                onSaveProjectPermissions(projectId, chatId, mode)
            }
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    ProjectWorkspaceHeading(projectName, activeChat, selectedTab,
                        state.activeProject?.id?.let(state.projectGitHubAccounts::get)) { showChats = true }
                },
                navigationIcon = { IconButton(onClick = requestBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.workspace_home_title)) } },
                actions = {
                    when (projectAction) {
                        ProjectTopBarAction.WEBSITE, ProjectTopBarAction.WEB_GAME -> state.activeProject?.let { project ->
                            WebWorkspaceToolIcon(project.id, projectAction == ProjectTopBarAction.WEB_GAME) {
                                selectedTab = WorkspaceTab.PREVIEW
                            }
                        }
                        ProjectTopBarAction.GODOT_GAME -> state.activeProject?.let { project ->
                            GodotLocalGameButton(project = project, editing = state.isRunning || state.projectTerminalRunning,
                                openRequested = openGodotTools, onOpenConsumed = { openGodotTools = false })
                        }
                        ProjectTopBarAction.ANDROID_APK -> state.activeProject?.let { project ->
                            AndroidBuildStatusIcon(state, project.id) { showAndroidBuild = true }
                        }
                        ProjectTopBarAction.APK_GAME -> TopBarApkBuildManager(
                            state = state,
                            gameIcon = true,
                            onConfirmFirstRelease = onConfirmFirstApkRelease,
                            onBuildNow = if (state.effectiveProjectGitHubActionsOnly) onRetryPendingCloudBuild else { { onAndroidAction(AndroidAction.FORCE_BUILD) } },
                            onReconnectGitHub = onReconnectGitHubForWorkflows,
                            onCancelBuild = onCancelAndroidBuild.takeUnless {
                                state.cloudBuild?.filesPushObserved == true && !state.androidBuildRunning
                            },
                            onLoadRunTimeline = onLoadCloudRunTimeline,
                            onLoadStepLog = onLoadCloudStepLog,
                            onSyncLatest = if (state.effectiveProjectGitHubActionsOnly || state.cloudBuild?.filesPushObserved == true)
                                onSyncLatestCloudBuild else onRefreshAndroidDashboard,
                            onInstallApkPath = onInstallCloudApkPath,
                            onDownloadApkPath = onDownloadCloudApkPath,
                            onOpenRun = onOpenCloudRun,
                        )
                        ProjectTopBarAction.NO_GAME_TARGET -> IconButton(onClick = {
                            Toast.makeText(context, R.string.project_game_target_not_detected, Toast.LENGTH_LONG).show()
                        }) {
                            Icon(Icons.Default.SportsEsports, stringResource(R.string.project_type_game))
                        }
                        null -> Unit
                    }
                    ProjectToolsMenu(
                        projectName = projectName,
                        workTools = buildList {
                            if (state.cloudRepository == null && !state.cloudRepositoryChecking)
                                add(WorkspaceTool(R.string.cloud_existing_title, R.string.cloud_existing_menu_desc, Icons.Default.Code) {
                                    onLinkGitHubRepository()
                                })
                            add(WorkspaceTool(R.string.flutter_ci_title, R.string.flutter_ci_description, Icons.Default.Cloud) {
                                onPrepareFlutterCi()
                            })
                            add(WorkspaceTool(R.string.project_ai_configuration, R.string.project_ai_configuration_desc, Icons.Default.Settings) {
                                projectAiOpen = true
                            })
                            add(WorkspaceTool(R.string.tab_terminal, R.string.workspace_tools_terminal_desc, WorkspaceTab.TERMINAL.icon) {
                                selectedTab = WorkspaceTab.TERMINAL
                                onTerminalOpened()
                            })
                            if (!previewInTopBar) {
                                add(WorkspaceTool(if (thisBrowserIsActive) R.string.browser_watch_ai else R.string.workspace_more_browser,
                                    R.string.workspace_tools_browser_desc, Icons.Default.Language) {
                                    selectedTab = WorkspaceTab.PREVIEW
                                })
                            }
                            add(WorkspaceTool(R.string.tab_swarms, R.string.workspace_tools_swarms_desc, WorkspaceTab.SWARMS.icon) {
                                selectedTab = WorkspaceTab.SWARMS
                            })
                            add(WorkspaceTool(R.string.project_recovery_title, R.string.project_recovery_desc, Icons.Default.History) {
                                showFileRecovery = true
                            })
                            add(WorkspaceTool(R.string.ws_forget_project_edits, R.string.ws_forget_project_edits_desc, Icons.Default.Lock) {
                                onForgetManagedProjectEdits()
                            })
                        },
                        chatTools = listOf(
                            WorkspaceTool(R.string.overflow_work_history, R.string.workspace_tools_history_desc, Icons.Default.History) {
                                showWorkHistory = true
                            },
                            WorkspaceTool(R.string.overflow_export_chat, R.string.workspace_tools_export_desc, Icons.Default.Share) {
                                chatExportSnapshot = chatExportText(context, state.messages, state)
                                showChatExport = true
                            },
                        ),
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            ProjectWorkspaceNavigation(selectedTab, state.isRunning) { tab ->
                selectedTab = tab
                if (tab == WorkspaceTab.CHANGES) statusShowsChanges = false
                if (tab == WorkspaceTab.FILES) onRefreshFiles()
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            when (selectedTab) {
                WorkspaceTab.CHAT -> ChatTab(
                    state.messages,
                    state.pendingApproval,
                    state.liveProcess,
                    state.isRunning,
                    onSend = onSend,
                    onStop = onStop,
                    onApproval = onApproval,
                    onResumeInterruptedTask = onResumeInterruptedTask.takeIf { state.interruptedTaskAvailable },
                    onReviewChanges = if (state.changes.isEmpty()) null else ({ statusShowsChanges = true; selectedTab = WorkspaceTab.CHANGES }),
                    listState = chatListState,
                    taskStartedAtMillis = state.workSegmentStartedAtMillis ?: state.taskStartedAtMillis,
                    taskFinishedAtMillis = state.taskFinishedAtMillis,
                    thinkingActive = state.liveThinking,
                    onConfirmIdea = onConfirmIdea,
                    waitingDiscussionIds = waitingDiscussionIds,
                    liveChatActivity = liveChatActivity,
                    liveTaskId = activityMessageId(state.activeSessionId, state.workSegmentStartedAtMillis ?: state.taskStartedAtMillis,
                        state.messages.count { it.workItems.isNotEmpty() }) ?: "transient:${state.taskStartedAtMillis}",
                    livePhaseTitle = state.statusRowTitle.takeIf { state.isRunning && !state.cloudBuildRunning },
                    callProvider = projectComposerProvider,
                    projectCallPermissions = projectPermissionControls,
                    composerModels = composerModels,
                    projectProviderPicker = projectProviderPicker,
                    onOpenSwarms = { showSwarmSettings = true },
                    agentKind = projectProviderPicker.runtime ?: state.agentKind,
                    pendingAttachments = state.pendingAttachments,
                    selectedSkill = selectedSkill,
                    skillProjectId = state.activeProject?.id,
                    onSelectSkill = onSelectSkill,
                    onClearSkill = onClearSkill,
                    onAttach = {
                        attachmentLauncher.launch(arrayOf("image/*", "text/*", "application/json", "application/xml", "application/zip", "application/x-zip-compressed"))
                    },
                    onTakePhoto = {
                        runCatching {
                            val uri = createCameraPhotoUri(context)
                            pendingPhotoUri = uri.toString()
                            takePhotoLauncher.launch(uri)
                        }.onFailure {
                            pendingPhotoUri = null
                            Toast.makeText(context, context.getString(R.string.chat_camera_unavailable), Toast.LENGTH_LONG).show()
                        }
                    },
                    onRemoveAttachment = onRemoveAttachment,
                    onOpenAttachment = onOpenAttachment,
                    onRunInTerminal = { command ->
                        selectedTab = WorkspaceTab.TERMINAL
                        onTerminalOpened()
                        onTerminalPrepare(command)
                    },
                    onEditMessage = onEditMessage,
                    onReviseMessage = onReviseChatMessage,
                    onSendReply = onSendChatReply,
                    onEditAssistantCopy = onEditAssistantCopy,
                    queuedFollowUps = state.queuedFollowUps,
                    onSteerFollowUp = onSteerFollowUp,
                    onRemoveFollowUp = onRemoveFollowUp,
                    activeCloudBuild = state.cloudBuild?.takeIf { it.status.isActive },
                    pendingCloudCompletion = state.pendingCloudCompletion,
                    onInstallCloudApk = onInstallCloudApk,
                    onDownloadCloudApk = onDownloadCloudApk,
                    onInstallCloudApkPath = onInstallCloudApkPath,
                    onDownloadCloudApkPath = onDownloadCloudApkPath,
                    onRetryPendingCloudBuild = onRetryPendingCloudBuild,
                    onOpenCloudRun = onOpenCloudRun,
                    liveAnswer = visibleLiveAnswer,
                    liveAnswerId = state.liveAnswerId,
                    draft = state.chatDraft,
                    draftKey = "${state.activeProject?.id.orEmpty()}/${state.activeChatId.orEmpty()}",
                    onDraftChange = onUpdateChatDraft,
                    chatContextSettings = state.activeProject?.let { project ->
                        state.activeChatId?.takeIf(String::isNotBlank)?.let { chatId ->
                            val key = "${project.id}/$chatId"
                            ChatContextQuickSettings(
                                key = key, chatOverride = state.contextSettings.chats[key],
                                effective = state.effectiveContext,
                                managed = (projectProviderPicker.runtime ?: state.agentKind) == AgentKind.DEEPSEEK_HARNESS &&
                                    !com.orqen.harness.runtime.ExternalRuntimeApproval.canExecuteTools(AgentKind.DEEPSEEK_HARNESS) &&
                                    com.orqen.harness.runtime.ManagedDshRoute.from(projectComposerProvider) != null,
                                onSave = { onSaveChatContext(key, it) },
                            )
                        }
                    },
                    telemetryDisplayConfig = state.telemetryDisplayConfig,
                    telemetryProvider = projectComposerProvider.connectionLabel,
                    telemetryModel = composerModels?.active ?: projectComposerProvider.model,
                    onAddAttachments = onAddAttachments,
                    swarmsActive = state.swarmConfig.enabled,
                    swarmWorkerCount = state.swarmConfig.workerCount,
                    swarmActivityGroups = state.swarmRun?.let { run ->
                        run.workers.values.map { worker ->
                            val member = state.swarmConfig.members.firstOrNull { it.id == worker.memberId }
                            ActivityAgentGroup(
                                agentId = worker.memberId,
                                label = member?.name ?: worker.memberId,
                                items = listOf(
                                    ActivityItem(
                                        title = member?.name ?: worker.memberId,
                                        detail = worker.error ?: worker.status.name,
                                        executionSucceeded = when (worker.status) {
                                            com.orqen.harness.swarm.SwarmWorkerStatus.COMPLETED -> true
                                            com.orqen.harness.swarm.SwarmWorkerStatus.FAILED -> false
                                            else -> null
                                        },
                                        isComplete = worker.status !=
                                            com.orqen.harness.swarm.SwarmWorkerStatus.RUNNING &&
                                            worker.status != com.orqen.harness.swarm.SwarmWorkerStatus.PENDING,
                                    ),
                                ),
                                isRunning = worker.status == com.orqen.harness.swarm.SwarmWorkerStatus.RUNNING,
                            )
                        }
                    }.orEmpty(),
                )
                WorkspaceTab.FILES -> FilesTab(
                    files = state.workspaceFiles,
                    loading = state.filesLoading,
                    fileActivity = state.workspaceFileActivity?.takeIf {
                        it.isVisibleFor(state.activeProject?.id, state.activeChatId, state.activeSessionId, state.isRunning)
                    },
                    suggestedProjectRoot = state.suggestedProjectRoot,
                    onRefresh = onRefreshFiles,
                    onReaTarget = onReaTarget,
                    onLoadDirectory = onLoadProjectDirectory,
                    onOpenFile = { entry -> workspacePreviewOnly = false; onOpenFile(entry) },
                    onPreviewFile = { entry -> workspacePreviewOnly = true; onOpenFile(entry) },
                    onOpenFileExternally = onOpenWorkspaceFileExternally,
                    onUseSuggestedProjectRoot = onUseSuggestedProjectRoot,
                    selectionMode = exportSelectionMode,
                    exportSelection = exportSelection,
                    exportRunning = state.projectExportRunning,
                    exportEnabled = !state.isRunning && !state.projectTerminalRunning && !state.androidBuildRunning,
                    onEnterSelection = {
                        exportSelection = ExportSelection()
                        exportSelectionMode = true
                    },
                    onCancelSelection = {
                        exportSelectionMode = false
                        exportSelection = ExportSelection()
                    },
                    onToggleSelection = { entry -> exportSelection = exportSelection.toggled(entry.path, entry.isDirectory) },
                    onSelectAll = { exportSelection = ExportSelection() },
                    onDownloadSelection = {
                        exportProjectLauncher.launch("${state.activeProject?.slug ?: "project"}.zip")
                    },
                    fileOpsEnabled = !folderUpload.busy && !state.isRunning && !state.projectTerminalRunning &&
                        !state.androidBuildRunning && !state.projectExportRunning,
                    transferAccess = state.activeProject?.let { project ->
                        FilesTransferAccess(project.id, project.rootPath,
                            !state.isRunning && !state.projectTerminalRunning && !state.androidBuildRunning &&
                                !state.projectExportRunning && state.filesPushByProject[project.id]?.busy != true,
                            listTransferFolders, onTransferFiles, onDeleteSelectedFiles)
                    },
                    onCreateEntry = onCreateWorkspaceEntry,
                    onRenameEntry = onRenameWorkspaceEntry,
                    onDeleteEntry = onDeleteWorkspaceEntry,
                    onUploadInto = folderUpload.openFiles,
                    onUploadFolderInto = folderUpload.openFolder,
                    folderUploadBusy = folderUpload.busy,
                    onShareFile = onShareWorkspaceFile,
                    onSurveyEntry = { path, directory ->
                        selectedTab = WorkspaceTab.CHAT
                        onSurveyWorkspaceEntry(path, directory)
                    },
                    onSaveFileCopy = { path ->
                        pendingCopyPath = path
                        pendingCopyProject = currentFilesProjectId
                        saveCopyLauncher.launch(path.substringAfterLast('/'))
                    },
                    onSaveFolderZip = { path ->
                        pendingFolderZip = path
                        pendingZipProject = currentFilesProjectId
                        saveFolderZipLauncher.launch(path.substringAfterLast('/') + ".zip")
                    },
                    commitProjectId = state.activeProject?.id.orEmpty(),
                    commitProjectName = state.activeProject?.name.orEmpty(),
                    gitRepository = state.activeProjectIsGitRepo,
                    gitStatus = state.workspaceGitStatus,
                    onReviewGitDiff = onReviewGitDiff,
                    gitEnabled = !state.isRunning && !state.projectTerminalRunning && !state.androidBuildRunning && scopedPush?.busy != true,
                    onReviewScopedPush = { pushProject?.let { onReviewFilesPush(it.id) } },
                    gitPushStatus = scopedPush?.message,
                    onRepairLocalGit = pushProject?.let { project -> { onRepairLocalGit(project.id) } },
                )
                WorkspaceTab.SWARMS -> SwarmInspectorTab(
                    config = state.swarmConfig,
                    run = state.swarmRun,
                    models = state.swarmModelChoices,
                    teamUsage = state.swarmTeamUsage,
                    runInProgress = state.isRunning,
                    onOpenSettings = { showSwarmSettings = true },
                    onSaveConfig = onSaveSwarmConfig,
                    onToggleEnabled = onToggleSwarms,
                    onStopTeam = onStop,
                )
                WorkspaceTab.TERMINAL -> TerminalScreen(
                    lines = state.projectTerminalLines,
                    isRunning = state.projectTerminalRunning,
                    onRun = onTerminalRun,
                    onInput = onTerminalInput,
                    onInterrupt = onTerminalInterrupt,
                    onClear = onTerminalClear,
                    onToggleTheme = {},
                    themeMode = state.themeMode,
                    title = stringResource(R.string.workspace_project_terminal),
                    subtitle = "${state.projectTerminalCwd} · Ubuntu PRoot",
                    liveOutput = state.projectTerminalLiveOutput,
                    currentCommand = state.projectTerminalCommand,
                    commandDraft = state.projectTerminalDraft,
                    onCommandDraftConsumed = onTerminalDraftConsumed,
                    promptPath = state.projectTerminalCwd,
                    onStop = onTerminalStop,
                    showThemeAction = false,
                    showQuickCommands = false,
                    compactHeader = true,
                )
                WorkspaceTab.CHANGES -> if (statusShowsChanges) {
                    Column(Modifier.fillMaxSize()) {
                        TextButton(onClick = { statusShowsChanges = false }) { Text(stringResource(R.string.ai_status_tab)) }
                        Box(Modifier.weight(1f)) {
                            ChangesTab(state.changes, onUndoChanges, onKeepChanges, onUndoFileChange, onKeepFileChange)
                        }
                    }
                } else AiStatusTab(
                    state, onViewChanges = { statusShowsChanges = true },
                    onShareLarge = ::shareChatTranscriptFile,
                    approvalContent = { state.pendingApproval?.let { ApprovalCard(it, onApproval, showUnavailableRemember = true) } },
                )
                WorkspaceTab.PREVIEW -> {
                    val activeProj = state.activeProject
                    val wsRoot = activeProj?.let { project ->
                        runCatching {
                            val root = java.io.File(context.filesDir, "workspaces/${project.id}").canonicalFile
                            val current = java.io.File(root, project.rootPath).canonicalFile
                            current.takeIf { it.isDirectory && it.toPath().startsWith(root.toPath()) }
                        }.getOrNull()
                    }
                    val gameEntryUrl = wsRoot?.takeIf { activeProj?.type == ProjectType.GAME }
                        ?.let(com.orqen.harness.runtime.GameProjectMarkers::browserEntry)
                        ?.let { com.orqen.harness.browser.WorkspacePathHandler.buildWorkspaceUrl(it) }
                    BrowserWorkspaceScreen(
                        projectId = activeProj?.id ?: com.orqen.harness.browser.UniversalBrowserEngine.DEFAULT_PROJECT_ID,
                        workspaceRoot = wsRoot,
                        initialPreviewUrl = gameEntryUrl ?: if (state.previewReady) state.previewUrl else null,
                        onSend = { prompt -> onSend(prompt, null) },
                        onStop = onStop,
                        isAgentRunning = state.isRunning,
                    )
                }
            }
        }
    }
}

private enum class AndroidDashboardSection { OVERVIEW, SIGNING, BUILD, LOGCAT, HEALTH }

@Composable
private fun androidStageLabel(stage: AndroidBuildStage): String = stringResource(
    when (stage) {
        AndroidBuildStage.IDLE -> R.string.android_stage_idle
        AndroidBuildStage.PREPARING -> R.string.android_stage_preparing
        AndroidBuildStage.RESOLVING -> R.string.android_stage_resolving
        AndroidBuildStage.COMPILING -> R.string.android_stage_compiling
        AndroidBuildStage.RESOURCES -> R.string.android_stage_resources
        AndroidBuildStage.PACKAGING -> R.string.android_stage_packaging
        AndroidBuildStage.FINDING_APK -> R.string.android_stage_finding_apk
        AndroidBuildStage.INSTALLING -> R.string.android_stage_installing
        AndroidBuildStage.LAUNCHING -> R.string.android_stage_launching
        AndroidBuildStage.COMPLETE -> R.string.android_stage_complete
        AndroidBuildStage.FAILED -> R.string.android_stage_failed
        AndroidBuildStage.CANCELLING -> R.string.android_stage_cancelling
        AndroidBuildStage.CANCELLED -> R.string.android_stage_cancelled
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AndroidDashboardScreen(
    state: AppUiState,
    onProjectGitHubActionsOnly: (Boolean?) -> Unit,
    onClose: () -> Unit,
    onAction: (AndroidAction) -> Unit,
    onRebuildAndReinstall: (() -> Unit)?,
    onImportOriginalSigningKey: ((Uri, String, CharArray, CharArray?, String) -> Unit)?,
    onBuildLocally: (() -> Unit)?,
    onBuildOnGitHub: (() -> Unit)?,
    buildDetails: (@Composable () -> Unit)?,
    onCancelBuild: () -> Unit,
    onRefresh: () -> Unit,
    onInstallTools: () -> Unit,
    onShareApk: () -> Unit,
    onSaveApk: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onUninstallApp: () -> Unit,
    onOpenIssue: (AndroidBuildIssue) -> Unit,
    onHealthFix: (AndroidHealthFix) -> Unit,
    onRefreshHealth: () -> Unit,
    onStartLogcat: () -> Unit,
    onStopLogcat: () -> Unit,
    onToggleLogcatPause: () -> Unit,
    onClearLogcat: () -> Unit,
    onLogcatQuery: (String) -> Unit,
    onLogcatLevel: (AndroidLogLevel) -> Unit,
    onOpenLogLine: (AndroidLogLine) -> Unit,
) {
    BackHandler(onBack = onClose)
    val clipboard = LocalClipboardManager.current
    var section by rememberSaveable { mutableStateOf(AndroidDashboardSection.OVERVIEW) }
    var showBuildMenu by remember { mutableStateOf(false) }
    val signingScope = state.activeProject?.let { it.id to it.rootPath }
    var confirmReinstall by remember(signingScope) { mutableStateOf(false) }
    var showSigningImport by remember(signingScope) { mutableStateOf(false) }
    if (showSigningImport && onImportOriginalSigningKey != null) {
        ProjectSigningImportDialog(
            onDismiss = { showSigningImport = false },
            onImport = onImportOriginalSigningKey,
            busy = state.projectSigningImportBusy,
            status = state.projectSigningImportStatus.takeIf { state.projectSigningImportScope == signingScope },
        )
    }
    val canReinstall = state.activeProject != null && !state.androidBuildRunning &&
        !state.cloudBuildRunning && !state.cloudPushRunning && !state.isRunning
    val cloudOnly = state.effectiveProjectGitHubActionsOnly
    if (confirmReinstall) {
        AlertDialog(
            onDismissRequest = { confirmReinstall = false },
            title = { Text(stringResource(R.string.project_rebuild_reinstall)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.cloudRepository?.let { repository ->
                        Text("${repository.fullName} · ${repository.defaultBranch}", fontWeight = FontWeight.SemiBold)
                    }
                    Text(stringResource(R.string.project_rebuild_reinstall_description))
                }
            },
            confirmButton = {
                TextButton(enabled = canReinstall, onClick = {
                    confirmReinstall = false
                    onRebuildAndReinstall?.invoke()
                }) { Text(stringResource(R.string.project_rebuild_reinstall)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReinstall = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    var showRawLog by rememberSaveable { mutableStateOf(false) }
    val liveElapsedSeconds = state.androidBuildStartedAtMillis?.let { rememberLiveElapsedSeconds(it) }
    LaunchedEffect(Unit) { onRefresh() }
    LaunchedEffect(section) { onStopLogcat() }
    DisposableEffect(Unit) { onDispose(onStopLogcat) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(if (buildDetails != null) R.string.cloud_build_manager_title else R.string.android_screen_title),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                        if (buildDetails == null) CloudBuildMethodBadge(state)
                        else state.cloudRepository?.takeIf { it.projectId == state.activeProject?.id }?.let {
                            Text("${it.fullName} · ${it.defaultBranch}", maxLines = 1,
                                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.close)) }
                },
                actions = {
                    IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, stringResource(R.string.refresh)) }
                    if (onRebuildAndReinstall != null) {
                        IconButton(enabled = canReinstall && !state.projectSigningImportBusy, onClick = { confirmReinstall = true }) {
                            Icon(Icons.Default.InstallMobile, stringResource(R.string.project_rebuild_reinstall))
                        }
                    }
                    Box {
                        IconButton(onClick = { showBuildMenu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more_options)) }
                        DropdownMenu(expanded = showBuildMenu, onDismissRequest = { showBuildMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.force_rebuild)) },
                                leadingIcon = { Icon(Icons.Default.Build, null) },
                                enabled = !cloudOnly && !state.androidBuildRunning,
                                onClick = { showBuildMenu = false; onAction(AndroidAction.FORCE_BUILD) },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.clean_project)) },
                                leadingIcon = { Icon(Icons.Default.Delete, null) },
                                enabled = !state.androidBuildRunning,
                                onClick = { showBuildMenu = false; onAction(AndroidAction.CLEAN) },
                            )
                            if (state.androidApkInfo != null) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.install)) },
                                    leadingIcon = { Icon(Icons.Default.InstallMobile, null) },
                                    enabled = !state.androidBuildRunning,
                                    onClick = { showBuildMenu = false; onAction(AndroidAction.INSTALL) },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.share)) },
                                    leadingIcon = { Icon(Icons.Default.Share, null) },
                                    onClick = { showBuildMenu = false; onShareApk() },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.save_copy)) },
                                    leadingIcon = { Icon(Icons.Default.Download, null) },
                                    onClick = { showBuildMenu = false; onSaveApk() },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.copy_path)) },
                                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                    onClick = {
                                        state.androidApkInfo?.path?.let { clipboard.setText(AnnotatedString(it)) }
                                        showBuildMenu = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.app_info)) },
                                    leadingIcon = { Icon(Icons.Default.Info, null) },
                                    enabled = state.androidApkInfo?.installed == true,
                                    onClick = { showBuildMenu = false; onOpenAppDetails() },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.uninstall)) },
                                    leadingIcon = { Icon(Icons.Default.Delete, null) },
                                    enabled = state.androidApkInfo?.installed == true,
                                    onClick = { showBuildMenu = false; onUninstallApp() },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val tabs = buildList {
                add(AndroidDashboardSection.OVERVIEW to R.string.android_build_tab)
                if (onImportOriginalSigningKey != null) add(AndroidDashboardSection.SIGNING to R.string.android_dashboard_signing_tab)
                add(AndroidDashboardSection.HEALTH to R.string.android_health_tab)
            }
            TabRow(selectedTabIndex = tabs.indexOfFirst { it.first == section }.coerceAtLeast(0)) {
                tabs.forEach { (value, label) ->
                    Tab(selected = section == value, onClick = { section = value },
                        text = { Text(stringResource(label)) })
                }
            }

            when (section) {
                AndroidDashboardSection.OVERVIEW -> {
                    if (buildDetails != null) {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
                            item { ProjectCloudOnlyControls(state, canReinstall, onProjectGitHubActionsOnly) }
                            if (onBuildOnGitHub != null) item {
                                Button(onClick = onBuildOnGitHub, enabled = canReinstall && !state.projectSigningImportBusy,
                                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp)) {
                                    Icon(Icons.Default.Cloud, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.android_dashboard_build_github))
                                }
                            }
                            item { buildDetails() }
                            item {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    HorizontalDivider()
                                    if (onBuildLocally != null) {
                                        OutlinedButton(enabled = !cloudOnly && canReinstall && !state.projectSigningImportBusy,
                                            onClick = onBuildLocally) {
                                            Icon(Icons.Default.Build, null, Modifier.size(16.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(stringResource(R.string.android_dashboard_build_local))
                                        }
                                        Text(stringResource(if (cloudOnly) R.string.project_ci_local_disabled else R.string.android_dashboard_build_local_hint),
                                            style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (DevStack.ANDROID !in state.installedDevStacks) {
                                        TextButton(onClick = onInstallTools) {
                                            Text(stringResource(R.string.android_dashboard_install_tools))
                                        }
                                    }
                                    TextButton(onClick = { section = AndroidDashboardSection.SIGNING }) {
                                        Text(stringResource(R.string.signing_import_choose))
                                    }
                                }
                            }
                        }
                    } else {
                        ProjectCloudOnlyControls(state, canReinstall, onProjectGitHubActionsOnly)
                        ProfessionalAndroidOverview(
                        state = state, liveElapsedSeconds = liveElapsedSeconds, showRawLog = showRawLog,
                        onToggleRawLog = { showRawLog = !showRawLog }, onAction = onAction,
                        onCancelBuild = onCancelBuild, onInstallTools = onInstallTools, onOpenIssue = onOpenIssue,
                        )
                    }
                }
                AndroidDashboardSection.SIGNING -> {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.signing_import_title), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.signing_import_help), style = MaterialTheme.typography.bodyMedium)
                        Button(enabled = onImportOriginalSigningKey != null && canReinstall && !state.projectSigningImportBusy,
                            onClick = { showSigningImport = true }) {
                            Icon(Icons.Default.Security, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.signing_import_choose))
                        }
                        state.projectSigningImportStatus.takeIf { state.projectSigningImportScope == signingScope }?.let {
                            Text(it, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                AndroidDashboardSection.BUILD -> {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))) {
                                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Android, null, tint = OrqenTeal)
                                        Spacer(Modifier.width(8.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(stringResource(R.string.build_progress), fontWeight = FontWeight.SemiBold)
                                            Text(androidStageLabel(state.androidBuildStage), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            liveElapsedSeconds?.let { live ->
                                                val seconds = if (state.androidBuildRunning) live.toLong() else {
                                                    ((state.androidBuildFinishedAtMillis ?: System.currentTimeMillis()) -
                                                        (state.androidBuildStartedAtMillis ?: System.currentTimeMillis())) / 1_000L
                                                }.coerceAtLeast(0L)
                                                Text(formatDuration(seconds), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        if (state.androidBuildRunning) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                    }
                                    if (state.androidBuildRunning) LinearProgressIndicator(Modifier.fillMaxWidth())
                                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(
                                            AndroidBuildStage.PREPARING, AndroidBuildStage.RESOLVING, AndroidBuildStage.COMPILING,
                                            AndroidBuildStage.RESOURCES, AndroidBuildStage.PACKAGING, AndroidBuildStage.INSTALLING,
                                            AndroidBuildStage.LAUNCHING, AndroidBuildStage.COMPLETE,
                                        ).forEach { stage ->
                                            val active = stage == state.androidBuildStage
                                            Surface(
                                                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                                shape = RoundedCornerShape(50),
                                            ) { Text(androidStageLabel(stage), Modifier.padding(horizontal = 9.dp, vertical = 5.dp), fontSize = 10.sp) }
                                        }
                                    }
                                }
                            }
                        }
                        if (DevStack.ANDROID !in state.installedDevStacks) {
                            item {
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(stringResource(R.string.android_tools_required), color = MaterialTheme.colorScheme.onErrorContainer)
                                        Button(onClick = onInstallTools) { Text(stringResource(R.string.install_android_tools)) }
                                    }
                                }
                            }
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onAction(AndroidAction.BUILD) },
                                        enabled = !cloudOnly && !state.androidBuildRunning && DevStack.ANDROID in state.installedDevStacks,
                                        modifier = Modifier.weight(1f),
                                    ) { Icon(Icons.Default.Build, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.build)) }
                                    OutlinedButton(
                                        onClick = { onAction(AndroidAction.INSTALL) }, enabled = !state.androidBuildRunning && state.androidApkInfo != null,
                                        modifier = Modifier.weight(1f),
                                    ) { Icon(Icons.Default.InstallMobile, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.install)) }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onAction(AndroidAction.RUN) }, enabled = !state.androidBuildRunning && state.androidApkInfo != null,
                                        modifier = Modifier.weight(1f),
                                    ) { Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.run)) }
                                    Button(
                                        onClick = { onAction(AndroidAction.BUILD_AND_RUN) },
                                        enabled = !cloudOnly && !state.androidBuildRunning && DevStack.ANDROID in state.installedDevStacks,
                                        modifier = Modifier.weight(1f),
                                    ) { Icon(Icons.Default.Launch, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.build_and_run)) }
                                }
                                if (state.androidBuildRunning) {
                                    OutlinedButton(onClick = onCancelBuild, modifier = Modifier.fillMaxWidth()) {
                                        Icon(Icons.Default.Stop, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.cancel_operation))
                                    }
                                }
                            }
                        }
                        if (state.androidBuildIssues.isNotEmpty()) {
                            item { Text(stringResource(R.string.build_issues), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                            items(state.androidBuildIssues) { rawIssue ->
                                val issue = rawIssue.localized(LocalContext.current)
                                Card(
                                    modifier = Modifier.fillMaxWidth().clickable(enabled = issue.filePath != null) { onOpenIssue(issue) },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(issue.title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                                        Text(issue.detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                                        issue.suggestion?.let { Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)) }
                                        if (issue.filePath != null) Text("${issue.filePath}${issue.line?.let { ":$it" }.orEmpty()}", fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                        state.androidApkInfo?.let { apk ->
                            item {
                                Card {
                                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Android, null, tint = OrqenTeal)
                                            Spacer(Modifier.width(8.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(apk.fileName, fontWeight = FontWeight.Bold)
                                                Text("${formatFileSize(apk.sizeBytes)} · ${apk.packageName ?: stringResource(R.string.unknown_package)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text(if (apk.installedMatches) stringResource(R.string.installed) else stringResource(R.string.not_installed), fontSize = 10.sp)
                                        }
                                        if (apk.stale) {
                                            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(8.dp)) {
                                                Text(stringResource(R.string.stale_apk_warning), Modifier.fillMaxWidth().padding(9.dp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                                            }
                                        }
                                        Text(
                                            stringResource(R.string.apk_version_info, apk.versionName ?: "—", apk.versionCode?.toString() ?: "—", apk.minSdk?.toString() ?: "—", apk.targetSdk?.toString() ?: "—"),
                                            fontSize = 11.sp,
                                        )
                                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TextButton(onClick = onShareApk) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.share)) }
                                            TextButton(onClick = onSaveApk) { Icon(Icons.Default.Download, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.save_copy)) }
                                            TextButton(onClick = { clipboard.setText(AnnotatedString(apk.path)) }) { Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.copy_path)) }
                                            TextButton(onClick = onOpenAppDetails, enabled = apk.installed) { Icon(Icons.Default.Info, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.app_info)) }
                                            TextButton(onClick = onUninstallApp, enabled = apk.installed) { Icon(Icons.Default.Delete, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.uninstall)) }
                                        }
                                    }
                                }
                            }
                        }
                        if (state.androidBuildLog.isNotBlank()) {
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { showRawLog = !showRawLog }, modifier = Modifier.weight(1f)) {
                                        Text(stringResource(if (showRawLog) R.string.hide_build_details else R.string.show_build_details))
                                    }
                                    TextButton(onClick = { clipboard.setText(AnnotatedString(state.androidBuildLog)) }) {
                                        Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(4.dp)); Text(stringResource(R.string.copy_log))
                                    }
                                }
                                if (showRawLog) Surface(color = Color(0xFF11141A), shape = RoundedCornerShape(12.dp)) {
                                    SelectionContainer {
                                        Text(
                                            state.androidBuildLog,
                                            Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()).padding(12.dp),
                                            color = Color(0xFFD7DEE9), fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 14.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                AndroidDashboardSection.LOGCAT -> {
                    val logcat = state.androidLogcat
                    val filtered = remember(logcat.lines, logcat.minimumLevel, logcat.query) {
                        logcat.lines.filter { line ->
                            line.level.ordinal >= logcat.minimumLevel.ordinal &&
                                (logcat.query.isBlank() || line.text.contains(logcat.query, ignoreCase = true))
                        }
                    }
                    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!logcat.available) {
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(stringResource(R.string.logcat_access_required), fontWeight = FontWeight.Bold)
                                    Text(logcat.message ?: stringResource(R.string.logcat_access_description), fontSize = 12.sp)
                                    val command = MainViewModel.LOGCAT_GRANT_COMMAND
                                    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(8.dp)) {
                                        Text(command, Modifier.fillMaxWidth().clickable { clipboard.setText(AnnotatedString(command)) }.padding(10.dp), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                                    }
                                    Button(onClick = { clipboard.setText(AnnotatedString(command)) }) { Text(stringResource(R.string.copy_command)) }
                                }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = logcat.query, onValueChange = onLogcatQuery,
                                    modifier = Modifier.weight(1f), singleLine = true,
                                    label = { Text(stringResource(R.string.search_logs)) },
                                )
                                IconButton(onClick = onToggleLogcatPause) { Icon(if (logcat.paused) Icons.Default.PlayArrow else Icons.Default.Pause, stringResource(if (logcat.paused) R.string.resume else R.string.pause)) }
                                IconButton(onClick = { clipboard.setText(AnnotatedString(filtered.joinToString("\n") { it.text })) }) {
                                    Icon(Icons.Default.ContentCopy, stringResource(R.string.copy_log))
                                }
                                IconButton(onClick = onClearLogcat) { Icon(Icons.Default.ClearAll, stringResource(R.string.clear)) }
                            }
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AndroidLogLevel.entries.forEach { level ->
                                    FilterChip(selected = logcat.minimumLevel == level, onClick = { onLogcatLevel(level) }, label = { Text(level.name.take(1)) })
                                }
                            }
                            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                items(filtered, key = { it.id }) { line ->
                                    Text(
                                        line.text,
                                        modifier = Modifier.fillMaxWidth().clickable(enabled = line.filePath != null) { onOpenLogLine(line) }.padding(vertical = 2.dp),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = when (line.level) {
                                            AndroidLogLevel.ERROR, AndroidLogLevel.FATAL -> MaterialTheme.colorScheme.error
                                            AndroidLogLevel.WARNING -> OrqenEmerald
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                AndroidDashboardSection.HEALTH -> {
                    LazyColumn(
                        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.project_health), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                IconButton(onClick = onRefreshHealth, enabled = !state.androidHealthRunning) {
                                    if (state.androidHealthRunning) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                    else Icon(Icons.Default.Refresh, stringResource(R.string.refresh))
                                }
                            }
                        }
                        items(state.androidHealthChecks, key = { it.id }) { check ->
                            AndroidHealthCheckCard(check, clipboard, onHealthFix)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectCloudOnlyControls(state: AppUiState, enabled: Boolean, onChange: (Boolean?) -> Unit) {
    if (state.activeProject == null) return
    val override = state.projectGitHubActionsOnlyOverride
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Text(stringResource(R.string.project_ci_title), fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = override == null, onClick = { onChange(null) },
                enabled = enabled, label = { Text(stringResource(R.string.project_ci_inherit)) })
            FilterChip(selected = override == true, onClick = { onChange(true) },
                enabled = enabled, label = { Text(stringResource(R.string.project_ci_on)) })
            FilterChip(selected = override == false, onClick = { onChange(false) },
                enabled = enabled, label = { Text(stringResource(R.string.project_ci_off)) })
        }
        if (state.effectiveProjectGitHubActionsOnly) {
            Text(stringResource(R.string.project_ci_local_disabled), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ProfessionalAndroidOverview(
    state: AppUiState,
    liveElapsedSeconds: Int?,
    showRawLog: Boolean,
    onToggleRawLog: () -> Unit,
    onAction: (AndroidAction) -> Unit,
    onCancelBuild: () -> Unit,
    onInstallTools: () -> Unit,
    onOpenIssue: (AndroidBuildIssue) -> Unit,
) {
    val apk = state.androidApkInfo
    val toolsInstalled = DevStack.ANDROID in state.installedDevStacks
    val primaryAction = when {
        apk == null -> AndroidAction.BUILD
        apk.stale -> AndroidAction.BUILD_AND_RUN
        apk.installedMatches -> AndroidAction.RUN
        else -> AndroidAction.INSTALL
    }
    val primaryLabel = when (primaryAction) {
        AndroidAction.BUILD -> R.string.build
        AndroidAction.INSTALL -> R.string.install
        AndroidAction.RUN -> R.string.run_app
        else -> R.string.build_and_run
    }
    val statusTitle = when {
        state.androidBuildRunning -> androidStageLabel(state.androidBuildStage)
        state.androidBuildStage == AndroidBuildStage.FAILED -> stringResource(R.string.android_build_failed_title)
        apk == null -> stringResource(R.string.android_ready_to_build)
        apk.stale -> stringResource(R.string.android_ready_to_rebuild)
        apk.installedMatches -> stringResource(R.string.android_ready_to_run)
        else -> stringResource(R.string.android_ready_to_install)
    }
    val statusDescription = when {
        state.androidBuildRunning -> state.androidBuildMessage ?: androidStageLabel(state.androidBuildStage)
        apk == null -> stringResource(R.string.android_no_apk_description)
        apk.stale -> stringResource(R.string.android_source_changed_short)
        apk.installedMatches -> stringResource(R.string.android_build_current_installed)
        else -> stringResource(R.string.android_build_current_not_installed)
    }
    val elapsedSeconds = state.androidBuildStartedAtMillis?.let { start ->
        if (state.androidBuildRunning) liveElapsedSeconds?.toLong()
        else ((state.androidBuildFinishedAtMillis ?: start) - start).coerceAtLeast(0L) / 1_000L
    }
    val expectedBuildSeconds = state.androidBuildRecentDurationsMillis
        .sorted()
        .takeIf { it.isNotEmpty() }
        ?.let { durations -> durations[durations.size / 2] / 1_000L }
        ?.coerceAtLeast(1L)
    val estimateText = when {
        state.androidBuildRunning && expectedBuildSeconds != null -> {
            val remaining = (expectedBuildSeconds - (elapsedSeconds ?: 0L)).coerceAtLeast(0L)
            if (remaining > 0L) stringResource(R.string.android_estimated_remaining, formatDuration(remaining))
            else stringResource(R.string.android_finishing_build)
        }
        state.androidBuildRunning -> stringResource(R.string.android_estimating_build)
        primaryAction in setOf(AndroidAction.BUILD, AndroidAction.BUILD_AND_RUN) && expectedBuildSeconds != null ->
            stringResource(R.string.android_usually_takes, formatDuration(expectedBuildSeconds))
        else -> null
    }
    val buildSummary = when {
        state.androidBuildRunning -> stringResource(R.string.android_build_in_progress, formatDuration(elapsedSeconds ?: 0L))
        state.androidBuildStage == AndroidBuildStage.FAILED -> state.androidBuildMessage ?: stringResource(R.string.android_build_failed_title)
        state.androidBuildFinishedAtMillis != null -> stringResource(R.string.android_completed_in, formatDuration(elapsedSeconds ?: 0L))
        else -> stringResource(R.string.android_no_build_yet)
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            modifier = Modifier.size(54.dp),
                            shape = CircleShape,
                            color = when {
                                state.androidBuildStage == AndroidBuildStage.FAILED -> MaterialTheme.colorScheme.errorContainer
                                apk?.stale == true -> OrqenEmerald.copy(alpha = 0.18f)
                                else -> OrqenTeal.copy(alpha = 0.18f)
                            },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (state.androidBuildRunning) {
                                    CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp)
                                } else {
                                    Icon(
                                        if (state.androidBuildStage == AndroidBuildStage.FAILED || apk?.stale == true) Icons.Default.Warning else Icons.Default.Check,
                                        null,
                                        tint = if (state.androidBuildStage == AndroidBuildStage.FAILED) MaterialTheme.colorScheme.error else if (apk?.stale == true) OrqenEmerald else OrqenTeal,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(statusTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(statusDescription, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                            apk?.let {
                                Text(
                                    "${it.fileName} · ${formatFileSize(it.sizeBytes)}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                    fontSize = 11.sp,
                                )
                            }
                            estimateText?.let {
                                Text(it, color = OrqenEmerald, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    if (state.androidBuildRunning) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (!toolsInstalled) {
                        Button(onClick = onInstallTools, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                            Text(stringResource(R.string.install_android_tools))
                        }
                    } else if (state.androidBuildRunning) {
                        OutlinedButton(onClick = onCancelBuild, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                            Icon(Icons.Default.Stop, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.cancel_operation))
                        }
                    } else {
                        Button(
                            onClick = { onAction(primaryAction) },
                            enabled = !state.effectiveProjectGitHubActionsOnly || primaryAction == AndroidAction.INSTALL || primaryAction == AndroidAction.RUN,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                        ) {
                            Icon(Icons.Default.PlayArrow, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(primaryLabel), fontWeight = FontWeight.SemiBold)
                        }
                        if (apk != null) {
                            TextButton(onClick = { onAction(AndroidAction.FORCE_BUILD) }, enabled = !state.effectiveProjectGitHubActionsOnly, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                                Text(stringResource(R.string.android_build_again))
                            }
                        }
                    }
                }
            }
        }

        if (state.androidBuildIssues.isNotEmpty()) {
            item { Text(stringResource(R.string.build_issues), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
            items(state.androidBuildIssues) { rawIssue ->
                val issue = rawIssue.localized(LocalContext.current)
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(enabled = issue.filePath != null) { onOpenIssue(issue) },
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(issue.title, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onErrorContainer)
                        Text(issue.detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                        issue.suggestion?.let { Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)) }
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(20.dp)) {
                AndroidDashboardSummaryRow(
                    icon = Icons.Default.Description,
                    title = stringResource(R.string.android_build_output),
                    subtitle = buildSummary,
                    trailing = stringResource(R.string.android_view),
                    tint = OrqenEmerald,
                    onClick = onToggleRawLog,
                )
            }
        }

        if (showRawLog) {
            item {
                Surface(color = Color(0xFF11141A), shape = RoundedCornerShape(16.dp)) {
                    SelectionContainer {
                        Text(
                            state.androidBuildLog.ifBlank { stringResource(R.string.android_no_build_output) },
                            Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()).padding(14.dp),
                            color = Color(0xFFD7DEE9),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AndroidDashboardSummaryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
        }
        trailing?.let {
            Text(it, color = OrqenEmerald, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(6.dp))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AndroidHealthCheckCard(
    check: AndroidHealthCheck,
    clipboard: androidx.compose.ui.platform.ClipboardManager,
    onFix: (AndroidHealthFix) -> Unit,
) {
    val tint = when (check.status) {
        AndroidHealthStatus.PASSED -> OrqenTeal
        AndroidHealthStatus.WARNING -> OrqenEmerald
        AndroidHealthStatus.FAILED -> MaterialTheme.colorScheme.error
        AndroidHealthStatus.RUNNING -> MaterialTheme.colorScheme.primary
    }
    Card {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (check.status == AndroidHealthStatus.PASSED) Icons.Default.Check else Icons.Default.Warning, null, tint = tint)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(check.title, fontWeight = FontWeight.SemiBold)
                Text(check.detail, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (check.fix != AndroidHealthFix.NONE) {
                TextButton(onClick = {
                    if (check.fix == AndroidHealthFix.COPY_LOGCAT_COMMAND) clipboard.setText(AnnotatedString(MainViewModel.LOGCAT_GRANT_COMMAND))
                    else onFix(check.fix)
                }) { Text(stringResource(if (check.fix == AndroidHealthFix.COPY_LOGCAT_COMMAND) R.string.copy_command else R.string.fix)) }
            }
        }
    }
}

/**
 * The one control that says which mode the viewer is in.
 *
 * View and Edit render the same text with the same colours and the same metrics; the bar is the
 * only thing that changes, which is what makes the two modes feel like one screen.
 */
@Composable
private fun FileViewerModeBar(
    editing: Boolean,
    canEdit: Boolean,
    dirty: Boolean,
    saving: Boolean,
    onSelectView: () -> Unit,
    onSelectEdit: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ViewerModeSegment(
                label = stringResource(R.string.fv_mode_view),
                icon = Icons.Default.Visibility,
                selected = !editing,
                enabled = true,
                onClick = onSelectView,
            )
            Spacer(Modifier.width(6.dp))
            ViewerModeSegment(
                label = stringResource(R.string.fv_mode_edit),
                icon = if (canEdit) Icons.Default.Edit else Icons.Default.Lock,
                selected = editing,
                enabled = canEdit,
                onClick = onSelectEdit,
            )
            Spacer(Modifier.weight(1f))
            if (!canEdit) {
                Text(
                    stringResource(R.string.fv_mode_locked),
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else if (editing) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = OrqenEmerald)
                } else {
                    Text(
                        stringResource(if (dirty) R.string.unsaved else R.string.saved),
                        fontSize = 11.sp,
                        color = if (dirty) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewerModeSegment(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val accent = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val alpha = if (enabled) 1f else 0.4f
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = accent.copy(alpha = alpha), modifier = Modifier.size(14.dp))
            Text(
                label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = accent.copy(alpha = alpha),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FileViewerScreen(
    file: OpenedFileState,
    editingAllowed: Boolean,
    onClose: () -> Unit,
    onBeginEdit: () -> Unit,
    onDraftChange: (String) -> Unit,
    onCancelEdit: () -> Unit,
    onSave: () -> Unit,
    onReload: () -> Unit,
    onDismissConflict: () -> Unit,
) {
    val fileName = file.path.substringAfterLast('/')
    val ext = fileName.substringAfterLast('.', "")
    val isMarkdown = ext == "md"
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var editorValue by remember(file.path, file.editing) { mutableStateOf(TextFieldValue(file.draft)) }
    var undoHistory by remember(file.path, file.editing) { mutableStateOf(emptyList<TextFieldValue>()) }
    var redoHistory by remember(file.path, file.editing) { mutableStateOf(emptyList<TextFieldValue>()) }
    val matches = remember(editorValue.text, findQuery) {
        if (findQuery.isBlank()) emptyList() else buildList {
            var start = 0
            while (start <= editorValue.text.length - findQuery.length) {
                val index = editorValue.text.indexOf(findQuery, start, ignoreCase = true)
                if (index < 0) break
                add(index)
                start = index + findQuery.length.coerceAtLeast(1)
            }
        }
    }
    val currentMatch = matches.indexOfFirst { it >= editorValue.selection.start }.let { if (it < 0 && matches.isNotEmpty()) 0 else it }

    fun leaveEditor() {
        if (file.dirty) showUnsavedDialog = true else onCancelEdit()
    }

    BackHandler {
        if (file.editing) leaveEditor() else onClose()
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text(stringResource(R.string.unsaved_changes)) },
            text = { Text(stringResource(R.string.unsaved_changes_description)) },
            confirmButton = {
                TextButton(onClick = { showUnsavedDialog = false; onSave() }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showUnsavedDialog = false; onCancelEdit() }) { Text(stringResource(R.string.discard)) }
                    TextButton(onClick = { showUnsavedDialog = false }) { Text(stringResource(R.string.keep_editing)) }
                }
            },
        )
    }

    if (file.conflict) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.file_changed_title)) },
            text = { Text(stringResource(R.string.file_changed_description)) },
            confirmButton = { TextButton(onClick = onReload) { Text(stringResource(R.string.reload)) } },
            dismissButton = { TextButton(onClick = onDismissConflict) { Text(stringResource(R.string.cancel)) } },
        )
    }

    // Code palette follows the app theme (light or dark) instead of a fixed dark scheme.
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val codeBackground = if (darkTheme) Color(0xFF0D1117) else MaterialTheme.colorScheme.surface
    val codeText = if (darkTheme) Color(0xFFE2E8F0) else MaterialTheme.colorScheme.onSurface
    val gutterText = if (darkTheme) Color(0xFF6E7681) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    val toolbarBackground = if (darkTheme) Color(0xFF161B22) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(fileName, fontWeight = FontWeight.SemiBold)
                        Text(file.path, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (file.editing) leaveEditor() else onClose() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.close_file))
                    }
                },
                actions = {
                    if (file.editing) {
                        TextButton(onClick = ::leaveEditor, enabled = !file.saving) { Text(stringResource(R.string.cancel)) }
                        IconButton(onClick = onSave, enabled = file.dirty && !file.saving && editingAllowed) {
                            if (file.saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Default.Save, stringResource(R.string.save_file))
                        }
                    } else if (file.content != null) {
                        // Empty files (e.g. just created) can still be edited; there is just nothing to copy.
                        if (file.content.isNotEmpty()) {
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(file.content))
                                copied = true
                                scope.launch { delay(2000); copied = false }
                            }) {
                                Icon(
                                    if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                                    stringResource(R.string.copy_file_contents),
                                    tint = if (copied) OrqenEmerald else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        // Switching to Edit is the mode bar's job; the viewer no longer carries a
                        // second, differently behaved pencil button here.
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // The two modes are a switch, not a hidden behaviour: the same content on screen,
            // one of them writable. A file with no readable text has no mode to pick.
            if (file.loading || file.content != null) {
                FileViewerModeBar(
                    editing = file.editing,
                    canEdit = editingAllowed && file.readOnlyReason == null && !file.loading,
                    dirty = file.dirty,
                    saving = file.saving,
                    onSelectView = { if (file.editing) leaveEditor() },
                    onSelectEdit = { if (!file.editing) onBeginEdit() },
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
            when {
                file.loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = OrqenEmerald)
                    }
                }
                file.content == null -> {
                    val reason = when (file.readOnlyReason) {
                        FileReadOnlyReason.BINARY -> R.string.file_binary_description
                        FileReadOnlyReason.INVALID_UTF8 -> R.string.file_invalid_utf8_description
                        FileReadOnlyReason.UNSAFE -> R.string.file_unsafe_description
                        else -> R.string.file_could_not_read
                    }
                    EmptyState(Icons.Default.Description, stringResource(R.string.no_content), stringResource(reason))
                }
                file.editing -> {
                    val vertical = rememberScrollState()
                    // No horizontal scrolling: the viewer wraps long lines, so the editable view
                    // wraps them exactly the same way instead of turning into a wide rail.
                    Column(Modifier.fillMaxSize().background(codeBackground)) {
                        CompositionLocalProvider(LocalContentColor provides codeText) {
                        Row(
                            Modifier.fillMaxWidth().background(toolbarBackground).padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    val previous = undoHistory.lastOrNull() ?: return@IconButton
                                    undoHistory = undoHistory.dropLast(1)
                                    redoHistory = (redoHistory + editorValue).takeLast(50)
                                    editorValue = previous
                                    onDraftChange(previous.text)
                                },
                                enabled = undoHistory.isNotEmpty(),
                            ) { Icon(Icons.Default.Undo, stringResource(R.string.undo)) }
                            IconButton(
                                onClick = {
                                    val next = redoHistory.lastOrNull() ?: return@IconButton
                                    redoHistory = redoHistory.dropLast(1)
                                    undoHistory = (undoHistory + editorValue).takeLast(50)
                                    editorValue = next
                                    onDraftChange(next.text)
                                },
                                enabled = redoHistory.isNotEmpty(),
                            ) { Icon(Icons.Default.Redo, stringResource(R.string.redo)) }
                            IconButton(onClick = { showFind = !showFind }) {
                                Icon(Icons.Default.Search, stringResource(R.string.find_in_file))
                            }
                            Text(
                                if (file.dirty) stringResource(R.string.unsaved) else stringResource(R.string.saved),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                            )
                        }
                        if (showFind) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = findQuery,
                                    onValueChange = { findQuery = it },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    label = { Text(stringResource(R.string.find)) },
                                )
                                Text(
                                    if (matches.isEmpty()) "0/0" else "${currentMatch + 1}/${matches.size}",
                                    Modifier.padding(horizontal = 8.dp),
                                    fontSize = 12.sp,
                                    color = codeText,
                                )
                                IconButton(onClick = {
                                    if (matches.isNotEmpty()) {
                                        val index = if (currentMatch <= 0) matches.lastIndex else currentMatch - 1
                                        editorValue = editorValue.copy(selection = TextRange(matches[index], matches[index] + findQuery.length))
                                    }
                                }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.previous_match)) }
                                IconButton(onClick = {
                                    if (matches.isNotEmpty()) {
                                        val index = if (currentMatch >= matches.lastIndex) 0 else currentMatch + 1
                                        editorValue = editorValue.copy(selection = TextRange(matches[index], matches[index] + findQuery.length))
                                    }
                                }) { Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.next_match)) }
                            }
                        }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Row(
                            Modifier.fillMaxSize().verticalScroll(vertical),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                (1..editorValue.text.count { it == '\n' } + 1).joinToString("\n"),
                                modifier = Modifier.width(48.dp).padding(start = 8.dp, end = 6.dp, top = 10.dp),
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                color = gutterText,
                                textAlign = TextAlign.End,
                            )
                            BasicTextField(
                                value = editorValue,
                                onValueChange = { next ->
                                    if (next.text != editorValue.text) {
                                        undoHistory = (undoHistory + editorValue).takeLast(50)
                                        redoHistory = emptyList()
                                    }
                                    editorValue = next
                                    onDraftChange(next.text)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 8.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = codeText,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                visualTransformation = remember(fileName, darkTheme) {
                                    codeHighlightTransformation(
                                        CodeLanguage.fromFileName(fileName),
                                        if (darkTheme) CodePalette.Dark else CodePalette.Light,
                                    )
                                },
                            )
                        }
                    }
                }
                isMarkdown -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item { MarkdownText(markdown = file.content, color = MaterialTheme.colorScheme.onSurface) }
                    }
                }
                else -> {
                    // Code / plain-text viewer
                    val codeListState = rememberLazyListState()
                    val targetIndex = file.targetLine?.minus(1)?.coerceAtLeast(0)
                    LaunchedEffect(file.path, targetIndex) {
                        if (targetIndex != null) codeListState.scrollToItem(targetIndex)
                    }
                    val lines = remember(file.content) { file.content.lines() }
                    val highlightedLines = remember(file.content, fileName, darkTheme) {
                        runCatching {
                            highlightCode(
                                lines,
                                CodeLanguage.fromFileName(fileName),
                                if (darkTheme) CodePalette.Dark else CodePalette.Light,
                            )
                        }.getOrNull()
                    }
                    LazyColumn(
                        state = codeListState,
                        // Matches the editor's top inset so both modes start on the same line.
                        contentPadding = PaddingValues(top = 10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .background(codeBackground),
                    ) {
                        items(lines.size) { idx ->
                            val isTargetLine = idx == targetIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isTargetLine) OrqenEmerald.copy(alpha = 0.18f) else Color.Transparent),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    modifier = Modifier
                                        .width(48.dp)
                                        .padding(start = 8.dp, end = 6.dp),
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = gutterText,
                                    textAlign = TextAlign.End,
                                )
                                Text(
                                    text = highlightedLines?.getOrNull(idx) ?: AnnotatedString(lines[idx]),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 8.dp, end = 12.dp),
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = codeText,
                                )
                            }
                        }
                    }
                }
            }
            if (!file.editing && file.readOnlyReason == FileReadOnlyReason.TOO_LARGE) {
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.file_too_large_description), Modifier.padding(12.dp), fontSize = 12.sp)
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilesTab(
    files: List<WorkspaceEntry>,
    loading: Boolean,
    suggestedProjectRoot: String?,
    fileActivity: WorkspaceFileActivity?,
    onRefresh: () -> Unit,
    onLoadDirectory: (String) -> Unit,
    onOpenFile: (WorkspaceEntry) -> Unit,
    onPreviewFile: (WorkspaceEntry) -> Unit,
    onOpenFileExternally: (String) -> Unit,
    onUseSuggestedProjectRoot: () -> Unit,
    selectionMode: Boolean,
    exportSelection: ExportSelection,
    exportRunning: Boolean,
    exportEnabled: Boolean,
    onEnterSelection: () -> Unit,
    onCancelSelection: () -> Unit,
    onToggleSelection: (WorkspaceEntry) -> Unit,
    onSelectAll: () -> Unit,
    onDownloadSelection: () -> Unit,
    fileOpsEnabled: Boolean = false,
    browseOnly: Boolean = false,
    transferAccess: FilesTransferAccess? = null,
    onCreateEntry: (parentPath: String, name: String, isDirectory: Boolean) -> Unit = { _, _, _ -> },
    onRenameEntry: (path: String, newName: String) -> Unit = { _, _ -> },
    onDeleteEntry: (path: String) -> Unit = {},
    onUploadInto: ((parentPath: String) -> Unit)? = null,
    onUploadFolderInto: ((parentPath: String) -> Unit)? = null,
    folderUploadBusy: Boolean = false,
    onShareFile: (path: String) -> Unit = {},
    onSurveyEntry: (path: String, directory: Boolean) -> Unit = { _, _ -> },
    onSaveFileCopy: (path: String) -> Unit = {},
    onSaveFolderZip: (path: String) -> Unit = {},
    commitProjectId: String = "",
    commitProjectName: String = "",
    gitRepository: Boolean = false,
    gitStatus: Map<String, com.orqen.harness.runtime.WorkspaceGitStatus> = emptyMap(),
    onReviewGitDiff: (String) -> Unit = {},
    gitEnabled: Boolean = false,
    onReviewScopedPush: (() -> Unit)? = null,
    gitPushStatus: String? = null,
    onRepairLocalGit: (() -> Unit)? = null,
    onCommitAndPush: (message: String) -> Unit = {},
    onReaTarget: (String) -> ReaTarget?,
) {
    val transferKey = transferAccess?.let { it.projectId to it.rootPath }
    var reviewLocalGitRepair by remember(transferKey) { mutableStateOf(false) }
    if (reviewLocalGitRepair && onRepairLocalGit != null) {
        AlertDialog(
            onDismissRequest = { reviewLocalGitRepair = false },
            title = { Text(stringResource(R.string.files_git_local_repair)) },
            text = { Text(stringResource(R.string.files_git_local_repair_scope)) },
            confirmButton = {
                TextButton(onClick = {
                    reviewLocalGitRepair = false
                    onRepairLocalGit()
                }, enabled = gitEnabled) { Text(stringResource(R.string.files_git_local_repair)) }
            },
            dismissButton = {
                TextButton(onClick = { reviewLocalGitRepair = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
    var transferSelectionMode by remember(transferKey) { mutableStateOf(false) }
    var transferPaths by remember(transferKey) { mutableStateOf(emptySet<String>()) }
    var transferMode by remember(transferKey) { mutableStateOf<WorkspaceTransfer.Mode?>(null) }
    var transferRunning by remember(transferKey) { mutableStateOf(false) }
    var deleteSelectionReview by remember(transferKey) { mutableStateOf<Set<String>?>(null) }
    var rangeAnchor by remember(transferKey) { mutableStateOf<String?>(null) }
    fun cancelTransferSelection() {
        transferMode = null
        deleteSelectionReview = null
        transferPaths = emptySet()
        rangeAnchor = null
        transferSelectionMode = false
    }
    fun toggleTransferPath(path: String) {
        if (transferRunning) return
        rangeAnchor = path.takeUnless { it in transferPaths }
        transferPaths = if (path in transferPaths) transferPaths - path else {
            (transferPaths.filterNot { WorkspaceTransfer.contains(path, it) } + path).toSet()
        }
    }
    if (transferAccess != null) {
        deleteSelectionReview?.let { paths ->
            WorkspaceBulkDeleteDialog(
                transferAccess.copy(enabled = transferAccess.enabled && !folderUploadBusy), paths,
                { transferRunning = it }, { deleteSelectionReview = null }, ::cancelTransferSelection,
            )
        }
        transferMode?.let { mode ->
            WorkspaceTransferPicker(
                transferAccess.copy(enabled = transferAccess.enabled && !folderUploadBusy),
                mode, transferPaths, { transferRunning = it }, { transferMode = null }, ::cancelTransferSelection,
            )
        }
    }
    val selecting = selectionMode || transferSelectionMode
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var expandedDirectories by rememberSaveable(transferKey?.first, transferKey?.second) { mutableStateOf(emptyList<String>()) }
    var showRea by remember { mutableStateOf(false) }
    var reaTarget by remember { mutableStateOf<ReaTarget?>(null) }
    if (showRea) ReaWorkspace(reaTarget) { showRea = false }
    var showCommitDialog by remember(commitProjectId) { mutableStateOf(false) }
    if (showCommitDialog) {
        GitCommitMessageDialog(
            requestKey = commitProjectId,
            projectName = commitProjectName,
            description = stringResource(R.string.git_commit_push_description),
            detail = stringResource(R.string.project_files_push_ci_disclosure_generic),
            onDismiss = { showCommitDialog = false },
            onCommitAndPush = {
                showCommitDialog = false
                onCommitAndPush(it)
            },
        )
    }
    var nameDialog by remember { mutableStateOf<FileNameDialog?>(null) }
    var deleteTarget by remember { mutableStateOf<WorkspaceEntry?>(null) }
    var rootMenuOpen by remember { mutableStateOf(false) }
    LaunchedEffect(files.map { it.path }) {
        val directories = files.asSequence().filter { it.isDirectory }.map { it.path }.toSet()
        expandedDirectories = expandedDirectories.filter { it in directories }
    }
    val expandedSet = expandedDirectories.toSet()
    val visibleFiles = files.filter { entry ->
        val segments = entry.path.split('/')
        segments.size == 1 || (1 until segments.size).all { depth ->
            segments.take(depth).joinToString("/") in expandedSet
        }
    }
    // One shared minute clock keeps every "5 นาทีที่แล้ว" label honest.
    val freshnessClock = rememberFreshnessClock()
    val fileAgeLocale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val fileAgeFormatter = remember(fileAgeLocale) {
        android.icu.text.MeasureFormat.getInstance(fileAgeLocale, android.icu.text.MeasureFormat.FormatWidth.WIDE)
    }
    val newestActivityAtMillis = files.maxOfOrNull { it.modifiedAtMillis } ?: 0L
    val newestEntry = remember(files, newestActivityAtMillis) {
        files.filter { it.modifiedAtMillis > 0L }.maxByOrNull { it.modifiedAtMillis }
    }
    // The panel keeps the project's own order — folders first, then names, the way every file
    // explorer does. Recency is shown as a status badge per row instead of reshuffling the tree,
    // so a file never jumps away from the spot the user expects it in.
    val displayFiles = visibleFiles
    val displayedPaths = displayFiles.map { it.path }
    val fileListState = rememberLazyListState()
    val transferSelectionAvailable = transferAccess?.enabled == true && !transferRunning && !folderUploadBusy
    val dragModifier = workspaceRangeDrag(
        enabled = transferSelectionMode && transferSelectionAvailable && transferMode == null && deleteSelectionReview == null,
        projectKey = transferKey, list = fileListState, ordered = displayedPaths, selected = transferPaths,
        onSelected = { transferPaths = it },
    )
    fun selectionState(entry: WorkspaceEntry): ToggleableState {
        if (!entry.isDirectory) return if (exportSelection.includes(entry.path)) ToggleableState.On else ToggleableState.Off
        val descendants = files.filter { it.path == entry.path || it.path.startsWith("${entry.path}/") }
        val selected = descendants.count { exportSelection.includes(it.path) }
        return when {
            selected == 0 -> ToggleableState.Off
            selected == descendants.size -> ToggleableState.On
            else -> ToggleableState.Indeterminate
        }
    }
    val hasSelection = files.any { !it.isDirectory && exportSelection.includes(it.path) } ||
        files.any { it.isDirectory && selectionState(it) != ToggleableState.Off }

    LazyColumn(
        modifier = dragModifier,
        state = fileListState,
        contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                ),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(when {
                                transferSelectionMode -> R.string.fm_transfer_select
                                selectionMode -> R.string.select_files
                                else -> R.string.workspace_files
                            }),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (transferSelectionMode) {
                            TextButton(onClick = ::cancelTransferSelection, enabled = !transferRunning) {
                                Text(stringResource(R.string.cancel))
                            }
                        } else if (selectionMode) {
                            TextButton(onClick = onSelectAll) { Text(stringResource(R.string.select_all), fontSize = 11.sp) }
                            TextButton(onClick = onCancelSelection, enabled = !exportRunning) { Text(stringResource(R.string.cancel), fontSize = 11.sp) }
                        } else if (expandedDirectories.isNotEmpty()) {
                            TextButton(onClick = { expandedDirectories = emptyList() }) {
                                Icon(Icons.Default.KeyboardArrowUp, null, Modifier.size(17.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(stringResource(R.string.collapse_all), fontSize = 11.sp)
                            }
                        }
                        if (!selecting && gitRepository) {
                            IconButton(onClick = { onReviewScopedPush?.invoke() ?: run { showCommitDialog = true } }, enabled = gitEnabled) {
                                Icon(Icons.Default.CloudUpload, stringResource(R.string.git_commit_push_title))
                            }
                        }
                        if (!selecting) {
                            Box {
                                IconButton(onClick = { rootMenuOpen = true }, enabled = !folderUploadBusy && (fileOpsEnabled || onUploadFolderInto != null || onUploadInto != null)) {
                                    Icon(Icons.Default.Add, stringResource(R.string.fm_new))
                                }
                                DropdownMenu(expanded = rootMenuOpen, onDismissRequest = { rootMenuOpen = false }) {
                                    FolderActionItems(
                                        onNewFile = if (fileOpsEnabled && !folderUploadBusy) {
                                            { rootMenuOpen = false; nameDialog = FileNameDialog.Create("", isDirectory = false) }
                                        } else null,
                                        onNewFolder = if (fileOpsEnabled && !folderUploadBusy) {
                                            { rootMenuOpen = false; nameDialog = FileNameDialog.Create("", isDirectory = true) }
                                        } else null,
                                        onUpload = onUploadInto?.takeUnless { folderUploadBusy }?.let { upload ->
                                            { rootMenuOpen = false; upload("") }
                                        },
                                        onUploadFolder = onUploadFolderInto?.let { upload ->
                                            { rootMenuOpen = false; upload("") }
                                        },
                                    )
                                }
                            }
                        }
                        if (!selecting && !loading && files.any { !it.isDirectory }) {
                            IconButton(onClick = onEnterSelection, enabled = exportEnabled) {
                                Icon(Icons.Default.Download, stringResource(R.string.export_project_zip))
                            }
                        }
                        if (loading || folderUploadBusy) {
                            CircularProgressIndicator(Modifier.padding(12.dp).size(20.dp), strokeWidth = 2.dp)
                        } else {
                            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, stringResource(R.string.ws_refresh_files)) }
                        }
                    }
                    if (!selecting && onRepairLocalGit != null && (gitRepository || gitPushStatus != null)) {
                        TextButton(onClick = { reviewLocalGitRepair = true }, enabled = gitEnabled,
                            modifier = Modifier.padding(start = 8.dp)) {
                            Text(stringResource(R.string.files_git_local_repair))
                        }
                    }
                    if (!selecting && gitPushStatus != null) {
                        Text(gitPushStatus, Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!selecting && files.isNotEmpty()) {
                        val activityTier = freshnessTier(newestActivityAtMillis, freshnessClock)
                        val activityColor = freshnessHeatColor(newestActivityAtMillis, freshnessClock)
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                FreshnessDot(activityColor)
                                Text(
                                    if (newestActivityAtMillis <= 0L) {
                                        stringResource(R.string.fm_never_modified)
                                    } else {
                                        stringResource(
                                            R.string.fm_last_change_relative,
                                            relativeTimeLabel(context, newestActivityAtMillis, freshnessClock),
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = activityColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                FreshnessChip(activityTier, activityColor)
                            }
                            if (newestEntry != null) {
                                Text(
                                    stringResource(R.string.fm_newest_entry, newestEntry.path),
                                    modifier = Modifier.padding(start = 15.dp),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            FreshnessLegend(Modifier.padding(start = 15.dp))
                        }
                    }
                }
            }
            if (!selecting) {
                if (transferAccess != null && files.any { WorkspaceTransfer.allowed(it.path) }) {
                    TextButton(onClick = { transferSelectionMode = true }, enabled = transferAccess.enabled && !folderUploadBusy) {
                        Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.fm_transfer_select))
                    }
                }
                TextButton(onClick = { reaTarget = null; showRea = true }) {
                    Icon(Icons.Default.Search, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.rea_analyze))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        if (transferSelectionMode) stickyHeader(key = WORKSPACE_RANGE_HEADER) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val enabled = transferPaths.isNotEmpty() && transferAccess?.enabled == true &&
                        !transferRunning && !folderUploadBusy
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.fm_transfer_selected, transferPaths.size),
                            modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        TextButton(enabled = transferSelectionAvailable && displayedPaths.any(WorkspaceTransfer::allowed),
                            onClick = { transferPaths = WorkspaceRangeSelection(displayedPaths, transferPaths).allShown() }) {
                            Text(stringResource(R.string.fm_transfer_select_shown))
                        }
                        TextButton(enabled = transferSelectionAvailable && transferPaths.isNotEmpty(),
                            onClick = { transferPaths = emptySet(); rangeAnchor = null }) {
                            Text(stringResource(R.string.fm_transfer_clear_selection))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = enabled, onClick = { transferMode = WorkspaceTransfer.Mode.COPY }) {
                            Text(stringResource(R.string.fm_transfer_copy))
                        }
                        Button(enabled = enabled, onClick = { transferMode = WorkspaceTransfer.Mode.MOVE }) {
                            Text(stringResource(R.string.fm_transfer_move))
                        }
                        IconButton(
                            onClick = { deleteSelectionReview = WorkspaceTransfer.topLevel(transferPaths) }, enabled = enabled,
                        ) {
                            Icon(Icons.Default.Delete, stringResource(R.string.fm_transfer_delete_action),
                                tint = if (enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(stringResource(R.string.fm_transfer_drag_hint), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.fm_transfer_folder_hint), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (!selecting && suggestedProjectRoot != null) {
            item(key = "suggested-project-root") {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.ws_project_folder_detected), fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(R.string.ws_use_project_root_desc, suggestedProjectRoot),
                            fontSize = 13.sp,
                        )
                        Button(onClick = onUseSuggestedProjectRoot, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.ws_use_project_root, suggestedProjectRoot))
                        }
                    }
                }
            }
        }
        if (!loading && files.isEmpty()) {
            item { EmptyState(Icons.Default.Folder, stringResource(R.string.workspace_no_files), stringResource(R.string.workspace_no_files_description)) }
        }
        items(displayFiles, key = { it.path }) { entry ->
            var entryMenuOpen by remember { mutableStateOf(false) }
            val expanded = entry.path in expandedSet
            val transferAllowed = WorkspaceTransfer.allowed(entry.path)
            val underSelectedFolder = transferPaths.any { path ->
                path != entry.path && WorkspaceTransfer.contains(path, entry.path)
            }
            fun openFolder() {
                if (!expanded) {
                    onLoadDirectory(entry.path)
                    expandedDirectories = expandedDirectories + entry.path
                }
            }
            fun toggleFolder() {
                if (expanded) {
                    expandedDirectories = expandedDirectories.filterNot { it == entry.path || it.startsWith("${entry.path}/") }
                } else openFolder()
            }
            val palette = MaterialTheme.colorScheme
            val dark = palette.background.luminance() < 0.5f
            val folderTint = if (dark) Color(0xFFFFB747) else Color(0xFF815400)
            val fileTint = if (entry.name.substringAfterLast('.', "").lowercase() in setOf("md", "txt")) {
                palette.onSurfaceVariant
            } else palette.primary
            val glyphTint = if (entry.isDirectory) folderTint else fileTint
            val age = entry.modifiedAtMillis.takeIf { it > 0L }?.let {
                val minutes = freshnessAgeMillis(it, freshnessClock) / 60_000
                val (amount, unit) = when {
                    minutes >= 1440L -> minutes / 1440L to android.icu.util.MeasureUnit.DAY
                    minutes >= 60L -> minutes / 60L to android.icu.util.MeasureUnit.HOUR
                    else -> minutes to android.icu.util.MeasureUnit.MINUTE
                }
                fileAgeFormatter.format(android.icu.util.Measure(amount, unit))
            }
            val activeUse = fileActivity?.takeIf { it.matches(entry.path, entry.isDirectory) }
            val activeUseLabel = activeUse?.let { activity ->
                val name = androidx.core.text.BidiFormatter.getInstance(fileAgeLocale).unicodeWrap(
                    ChatTranscriptExport.redact(activity.basename).take(100),
                )
                val label = stringResource(when (activity.operation) {
                    WorkspaceFileOperation.READ -> R.string.fm_active_read
                    WorkspaceFileOperation.EDIT -> R.string.fm_active_edit
                    WorkspaceFileOperation.COPY -> R.string.fm_active_copy
                    WorkspaceFileOperation.DELETE -> R.string.fm_active_delete
                    WorkspaceFileOperation.CHECK -> R.string.fm_active_check
                }, name)
                age?.let { stringResource(R.string.fm_active_age, it, label) } ?: label
            }
            val itemCount = entry.childCount
            val metadata = if (entry.isDirectory && itemCount != null) {
                androidx.compose.ui.res.pluralStringResource(R.plurals.fm_entry_count, itemCount, itemCount)
            } else if (entry.isDirectory) stringResource(R.string.fm_count_pending) else formatFileSize(entry.sizeBytes)
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (entry.isDirectory) palette.surfaceVariant.copy(alpha = if (dark) .45f else .65f) else Color.Transparent)
                    .combinedClickable(onLongClick = {
                        if (transferSelectionMode && transferSelectionAvailable && transferAllowed) {
                            val anchor = rangeAnchor ?: entry.path
                            val range = WorkspaceRangeSelection(displayedPaths, transferPaths)
                            transferPaths = range.range(anchor, entry.path) ?: range.range(entry.path, entry.path) ?: transferPaths
                            rangeAnchor = entry.path
                        } else if (!selecting) {
                            if (transferSelectionAvailable && transferAllowed) {
                                transferPaths = setOf(entry.path)
                                rangeAnchor = entry.path
                                transferSelectionMode = true
                            } else entryMenuOpen = true
                        }
                    }) {
                        if (transferSelectionMode) {
                            if (transferAllowed && !underSelectedFolder) toggleTransferPath(entry.path)
                        } else if (selectionMode) onToggleSelection(entry)
                        else if (entry.isDirectory) toggleFolder()
                        else onOpenFile(entry)
                    }
                    .padding(start = (10 + entry.depth.coerceAtMost(9) * 14).dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (transferSelectionMode) {
                    Checkbox(
                        checked = entry.path in transferPaths || underSelectedFolder,
                        onCheckedChange = { toggleTransferPath(entry.path) },
                        enabled = transferAllowed && !underSelectedFolder && !transferRunning,
                    )
                    if (entry.isDirectory) IconButton(
                        onClick = ::toggleFolder,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(if (expanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            stringResource(R.string.fm_transfer_expand, entry.name))
                    }
                } else if (selectionMode) {
                    if (entry.isDirectory) TriStateCheckbox(state = selectionState(entry), onClick = { onToggleSelection(entry) })
                    else Checkbox(checked = exportSelection.includes(entry.path), onCheckedChange = { onToggleSelection(entry) })
                } else if (entry.isDirectory) {
                    Icon(
                        if (expanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        null, Modifier.size(20.dp),
                        tint = if (expanded) palette.primary else palette.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(5.dp))
                } else Spacer(Modifier.width(25.dp))
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(glyphTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (entry.isDirectory) {
                            if (expanded) Icons.Default.FolderOpen else Icons.Default.Folder
                        } else {
                            when (entry.name.substringAfterLast('.', "").lowercase()) {
                                "png", "jpg", "jpeg", "webp", "gif", "svg" -> Icons.Default.Image
                                "kt", "kts", "java", "js", "ts", "tsx", "json", "yaml", "yml", "xml", "html", "css", "py" -> Icons.Default.Code
                                else -> Icons.Default.Description
                            }
                        },
                        null, Modifier.size(20.dp), tint = glyphTint,
                    )
                }
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (entry.isDirectory) palette.onSurface else palette.primary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(metadata, color = palette.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
                        val freshness = freshnessHeatColor(entry.modifiedAtMillis, freshnessClock)
                        if (activeUseLabel == null) {
                            FreshnessDot(freshness, 5.dp)
                            Text(age ?: stringResource(R.string.fm_never_modified), color = freshness,
                                fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (activeUseLabel != null) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            FreshnessDot(palette.primary, 5.dp)
                            Text(activeUseLabel, color = palette.primary, fontSize = 11.sp, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                gitStatus[entry.path]?.let { WorkspaceGitBadge(it) }
                if (transferSelectionMode && transferAllowed) {
                    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.DragHandle, null, modifier = Modifier.size(20.dp),
                            tint = palette.onSurfaceVariant)
                    }
                }
                if (!selecting) {
                    Box {
                        IconButton(
                            onClick = { entryMenuOpen = true },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                stringResource(R.string.fm_more_actions, entry.name),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(expanded = entryMenuOpen, onDismissRequest = { entryMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.fm_open)) },
                                leadingIcon = { Icon(if (entry.isDirectory) Icons.Default.FolderOpen else Icons.AutoMirrored.Filled.OpenInNew, null) },
                                onClick = { entryMenuOpen = false; if (entry.isDirectory) openFolder() else onOpenFileExternally(entry.path) },
                            )
                            if (!browseOnly && com.orqen.harness.runtime.WorkspaceSurvey.fromFiles(entry.path, entry.isDirectory) != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (entry.isDirectory) R.string.survey_file_menu_plan else R.string.survey_file_menu_unpack)) },
                                    leadingIcon = { Icon(Icons.Default.Search, null) },
                                    enabled = fileOpsEnabled,
                                    onClick = { entryMenuOpen = false; onSurveyEntry(entry.path, entry.isDirectory) },
                                )
                            }
                            if (entry.isDirectory && !browseOnly) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.fm_download_folder_zip)) },
                                    leadingIcon = { Icon(Icons.Default.Download, null) },
                                    enabled = exportEnabled && !exportRunning,
                                    onClick = { entryMenuOpen = false; onSaveFolderZip(entry.path) },
                                )
                            } else if (!entry.isDirectory) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.fm_preview)) },
                                    leadingIcon = { Icon(Icons.Default.Visibility, null) },
                                    onClick = { entryMenuOpen = false; onPreviewFile(entry) },
                                )
                                if (!browseOnly) DropdownMenuItem(
                                    text = { Text(stringResource(R.string.fm_download)) },
                                    leadingIcon = { Icon(Icons.Default.Download, null) },
                                    onClick = { entryMenuOpen = false; onSaveFileCopy(entry.path) },
                                )
                                if (!browseOnly) DropdownMenuItem(
                                    text = { Text(stringResource(R.string.fm_share)) },
                                    leadingIcon = { Icon(Icons.Default.Share, null) },
                                    onClick = { entryMenuOpen = false; onShareFile(entry.path) },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.fm_copy_path)) },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                onClick = { entryMenuOpen = false; clipboard.setText(AnnotatedString(entry.path)) },
                            )
                            if (transferAccess != null && transferAllowed) DropdownMenuItem(
                                text = { Text(stringResource(R.string.fm_transfer_select)) },
                                leadingIcon = { Icon(Icons.Default.Check, null) },
                                enabled = transferAccess.enabled && !folderUploadBusy,
                                onClick = { entryMenuOpen = false; transferPaths = setOf(entry.path); rangeAnchor = entry.path; transferSelectionMode = true },
                            )
                            if (!browseOnly) DropdownMenuItem(
                                text = { Text(stringResource(R.string.fm_rename)) },
                                leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, null) },
                                enabled = fileOpsEnabled,
                                onClick = { entryMenuOpen = false; nameDialog = FileNameDialog.Rename(entry.path, entry.name) },
                            )
                            if (!browseOnly) DropdownMenuItem(
                                text = { Text(stringResource(R.string.fm_delete), color = if (fileOpsEnabled) palette.error else palette.onSurfaceVariant) },
                                leadingIcon = { Icon(Icons.Default.Delete, null, tint = if (fileOpsEnabled) palette.error else palette.onSurfaceVariant) },
                                enabled = fileOpsEnabled,
                                onClick = { entryMenuOpen = false; deleteTarget = entry },
                            )
                            if (entry.isDirectory && !folderUploadBusy && (fileOpsEnabled || onUploadFolderInto != null || onUploadInto != null)) {
                                HorizontalDivider()
                                FolderActionItems(
                                    onNewFile = if (fileOpsEnabled) {
                                        { entryMenuOpen = false; nameDialog = FileNameDialog.Create(entry.path, isDirectory = false) }
                                    } else null,
                                    onNewFolder = if (fileOpsEnabled) {
                                        { entryMenuOpen = false; nameDialog = FileNameDialog.Create(entry.path, isDirectory = true) }
                                    } else null,
                                    onUpload = onUploadInto?.let { upload ->
                                        { entryMenuOpen = false; upload(entry.path) }
                                    },
                                    onUploadFolder = onUploadFolderInto?.let { upload ->
                                        { entryMenuOpen = false; upload(entry.path) }
                                    },
                                )
                            } else if (!entry.isDirectory && !browseOnly) {
                                HorizontalDivider()
                                if (gitStatus.containsKey(entry.path)) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.ws_git_view_diff)) },
                                        leadingIcon = { Icon(Icons.Default.Code, null) },
                                        onClick = { entryMenuOpen = false; onReviewGitDiff(entry.path) },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.rea_analyze)) },
                                    leadingIcon = { Icon(Icons.Default.Search, null) },
                                    onClick = { entryMenuOpen = false; reaTarget = onReaTarget(entry.path); showRea = true },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (selectionMode) {
            item(key = "download-selection") {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onDownloadSelection,
                    enabled = hasSelection && !exportRunning && exportEnabled,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                ) {
                    if (exportRunning) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Download, null)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (exportRunning) R.string.creating_zip else R.string.download_zip))
                }
            }
        }
    }

    nameDialog?.let { dialog ->
        var name by remember(dialog) {
            val initial = (dialog as? FileNameDialog.Rename)?.currentName.orEmpty()
            // Preselect the stem so typing replaces the name but keeps the extension.
            mutableStateOf(TextFieldValue(initial, TextRange(0, initial.substringBeforeLast('.', initial).length)))
        }
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(dialog) { focusRequester.requestFocus() }
        val title = when (dialog) {
            is FileNameDialog.Create -> stringResource(if (dialog.isDirectory) R.string.fm_new_folder else R.string.fm_new_file)
            is FileNameDialog.Rename -> stringResource(R.string.fm_rename)
        }
        val confirm = {
            when (dialog) {
                is FileNameDialog.Create -> onCreateEntry(dialog.parentPath, name.text, dialog.isDirectory)
                is FileNameDialog.Rename -> onRenameEntry(dialog.path, name.text)
            }
            nameDialog = null
        }
        AlertDialog(
            onDismissRequest = { nameDialog = null },
            title = { Text(title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val parent = when (dialog) {
                        is FileNameDialog.Create -> dialog.parentPath
                        is FileNameDialog.Rename -> dialog.path.substringBeforeLast('/', "")
                    }
                    Text(
                        "/" + parent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.fm_name)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (name.text.isNotBlank()) confirm() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = confirm, enabled = name.text.isNotBlank()) {
                    Text(stringResource(if (dialog is FileNameDialog.Rename) R.string.fm_rename else R.string.fm_create))
                }
            },
            dismissButton = { TextButton(onClick = { nameDialog = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    deleteTarget?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.fm_delete_title, entry.name)) },
            text = { Text(stringResource(if (entry.isDirectory) R.string.fm_delete_folder_desc else R.string.fm_delete_file_desc)) },
            confirmButton = {
                TextButton(enabled = fileOpsEnabled, onClick = { deleteTarget = null; onDeleteEntry(entry.path) }) {
                    Text(stringResource(R.string.fm_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private sealed interface FileNameDialog {
    data class Create(val parentPath: String, val isDirectory: Boolean) : FileNameDialog
    data class Rename(val path: String, val currentName: String) : FileNameDialog
}

/** The coloured status light that makes a stale file obvious without reading any text. */
@Composable
private fun FreshnessDot(color: Color, size: androidx.compose.ui.unit.Dp = 8.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/** Small tinted pill naming the freshness bucket, e.g. "เพิ่งแก้ไข" or "นานแล้ว". */
@Composable
private fun FreshnessChip(tier: FreshnessTier, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(50),
    ) {
        Text(
            freshnessTierLabel(tier),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
        )
    }
}

/**
 * Three-stop key for the green → red ramp, so the colours on every row need no guessing. The dots
 * come from the same [freshnessHeatArgb] the rows use, so they can never drift apart.
 */
@Composable
private fun FreshnessLegend(modifier: Modifier = Modifier) {
    val stops = listOf(
        freshnessHeatArgb(0L) to stringResource(R.string.fm_legend_fresh),
        freshnessHeatArgb(FRESHNESS_RECENT_MS) to stringResource(R.string.fm_legend_today),
        freshnessHeatArgb(FRESHNESS_OLD_MS) to stringResource(R.string.fm_legend_stale),
    )
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        stops.forEach { (argb, label) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(Color(argb)))
                Text(
                    label,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** "แก้ไขล่าสุด 5 นาทีที่แล้ว" for a folder: the newest change found anywhere inside it. */
@Composable
private fun DirectoryFreshnessStamp(modifiedAtMillis: Long, nowMillis: Long) {
    val color = freshnessHeatColor(modifiedAtMillis, nowMillis)
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        FreshnessDot(color, 7.dp)
        Text(
            if (modifiedAtMillis <= 0L) {
                stringResource(R.string.fm_never_modified)
            } else {
                stringResource(R.string.fm_updated_ago, relativeTimeLabel(context, modifiedAtMillis, nowMillis))
            },
            fontSize = 10.sp,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "5 นาทีที่แล้ว" for a file, tinted by the same green → red ramp. */
@Composable
private fun FileFreshnessStamp(modifiedAtMillis: Long, nowMillis: Long) {
    val color = freshnessHeatColor(modifiedAtMillis, nowMillis)
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        FreshnessDot(color, 6.dp)
        Text(
            relativeTimeLabel(context, modifiedAtMillis, nowMillis),
            fontSize = 10.sp,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FolderActionItems(
    onNewFile: (() -> Unit)?, onNewFolder: (() -> Unit)?,
    onUpload: (() -> Unit)?, onUploadFolder: (() -> Unit)?,
) {
    if (onNewFile != null) DropdownMenuItem(
        text = { Text(stringResource(R.string.fm_new_file)) },
        leadingIcon = { Icon(Icons.Default.NoteAdd, null) },
        onClick = onNewFile,
    )
    if (onNewFolder != null) DropdownMenuItem(
        text = { Text(stringResource(R.string.fm_new_folder)) },
        leadingIcon = { Icon(Icons.Default.CreateNewFolder, null) },
        onClick = onNewFolder,
    )
    if (onUpload != null) DropdownMenuItem(
        text = { Text(stringResource(R.string.fm_upload_here)) },
        leadingIcon = { Icon(Icons.Default.Upload, null) },
        onClick = onUpload,
    )
    if (onUploadFolder != null) DropdownMenuItem(
        text = { Text(stringResource(R.string.fm_upload_folder_here)) },
        leadingIcon = { Icon(Icons.Default.Folder, null) },
        onClick = onUploadFolder,
    )
}

private typealias WorkspaceUploadHandler =
    suspend (String, String, String, List<Uri>, Boolean, suspend (WorkspaceUpload.Conflict) -> WorkspaceUpload.Choice) -> Boolean

private data class WorkspaceFileUploadUi(
    val busy: Boolean,
    val openFolder: ((String) -> Unit)?,
    val openFiles: ((String) -> Unit)?,
)

@Composable
private fun rememberWorkspaceUpload(
    project: Project?,
    enabled: Boolean,
    upload: WorkspaceUploadHandler,
    onImported: (String) -> Unit = {},
): WorkspaceFileUploadUi {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = project?.id
    val root = project?.rootPath
    var pending by rememberSaveable(id, root) { mutableStateOf<String?>(null) }
    var pendingFolder by rememberSaveable(id, root) { mutableStateOf<Boolean?>(null) }
    var pendingId by rememberSaveable(id, root) { mutableStateOf<String?>(null) }
    var pendingRoot by rememberSaveable(id, root) { mutableStateOf<String?>(null) }
    var busy by remember(id, root) { mutableStateOf(false) }
    var conflict by remember(id, root) { mutableStateOf<WorkspaceUpload.Conflict?>(null) }
    var decision by remember(id, root) { mutableStateOf<kotlinx.coroutines.CompletableDeferred<WorkspaceUpload.Choice>?>(null) }

    fun receive(uris: List<Uri>, isFolder: Boolean) {
        if (pendingFolder != isFolder) return
        val parent = pending.takeIf { pendingId == id && pendingRoot == root }
        pending = null
        pendingFolder = null
        pendingId = null
        pendingRoot = null
        if (parent != null && id != null && root != null && uris.isNotEmpty() && !busy) {
            scope.launch {
                busy = true
                try {
                    if (upload(id, root, parent, uris, isFolder) { next ->
                            val response = kotlinx.coroutines.CompletableDeferred<WorkspaceUpload.Choice>()
                            conflict = next
                            decision = response
                            try { response.await() } finally {
                                conflict = null
                                decision = null
                            }
                        }) onImported(parent)
                } finally { busy = false }
            }
        }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        receive(listOfNotNull(uri), true)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        receive(uris, false)
    }

    fun launch(parent: String, isFolder: Boolean) {
        if (!enabled || busy || pending != null || id == null || root == null) return
        pending = parent
        pendingFolder = isFolder
        pendingId = id
        pendingRoot = root
        try {
            if (isFolder) folderPicker.launch(null) else filePicker.launch(arrayOf("*/*"))
        } catch (_: android.content.ActivityNotFoundException) {
            receive(emptyList(), isFolder)
            Toast.makeText(context, AppStrings.get(context, R.string.vm_no_app_for_attachment), Toast.LENGTH_SHORT).show()
        }
    }

    conflict?.let { pendingConflict ->
        fun complete(choice: WorkspaceUpload.Choice) { decision?.complete(choice) }
        AlertDialog(
            onDismissRequest = { complete(WorkspaceUpload.Choice.SKIP) },
            title = { Text(stringResource(if (pendingConflict.folder) R.string.fm_upload_folder_changed else R.string.fm_upload_file_changed)) },
            text = {
                Text(if (!pendingConflict.canReplace) stringResource(R.string.fm_upload_type_conflict, pendingConflict.name)
                else if (pendingConflict.folder) stringResource(R.string.fm_upload_folder_merge, pendingConflict.name, pendingConflict.changes)
                else stringResource(R.string.fm_upload_file_replace, pendingConflict.name))
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    if (pendingConflict.canReplace) TextButton(onClick = { complete(WorkspaceUpload.Choice.REPLACE) }) {
                        Text(stringResource(if (pendingConflict.folder) R.string.fm_upload_merge_action else R.string.fm_upload_replace_action))
                    }
                    TextButton(onClick = { complete(WorkspaceUpload.Choice.KEEP_BOTH) }) {
                        Text(stringResource(R.string.fm_upload_keep_both))
                    }
                }
            },
            dismissButton = { TextButton(onClick = { complete(WorkspaceUpload.Choice.SKIP) }) {
                Text(stringResource(R.string.fm_upload_skip))
            } },
        )
    }
    val available = id != null && root != null && enabled && pending == null && !busy
    return WorkspaceFileUploadUi(
        busy, if (available) ({ launch(it, true) }) else null, if (available) ({ launch(it, false) }) else null,
    )
}

/** Creates an empty file in the app cache for the camera app to write into, shared via FileProvider. */
private fun createCameraPhotoUri(context: Context): Uri {
    val folder = File(context.cacheDir, "camera").apply { mkdirs() }
    // Photos are copied into the project as attachments, so older captures are no longer needed.
    val staleBefore = System.currentTimeMillis() - 60 * 60 * 1000L
    folder.listFiles()?.filter { it.lastModified() < staleBefore }?.forEach { it.delete() }
    val file = File(folder, "photo-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}

/** The lazy list can recycle rows without restarting the reveal clock. */
private class AnswerArrivalState {
    var ids: List<String>? = null
    var liveId: String? = null
    var revealAt: Long? = null
    var revealId: String? = null
}

@Composable
private fun ChatTab(
    messages: List<ChatMessage>,
    approval: ToolRequest?,
    liveProcess: List<ActivityItem>,
    isRunning: Boolean,
    onSend: (String, String?) -> Boolean,
    onStop: () -> Unit,
    onApproval: (ToolRequest, Boolean, Boolean) -> Unit,
    listState: LazyListState,
    taskStartedAtMillis: Long?,
    taskFinishedAtMillis: Long?,
    thinkingActive: Boolean,
    onConfirmIdea: ((String, Set<Int>, String) -> Unit)? = null,
    waitingDiscussionIds: Set<String> = emptySet(),
    liveChatActivity: Boolean = false,
    livePhaseTitle: String? = null,
    agentKind: AgentKind,
    pendingAttachments: List<ChatAttachment>,
    onAttach: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onOpenAttachment: (ChatAttachment) -> Unit,
    onRunInTerminal: (String) -> Unit,
    // Long-press message menu: "Edit" puts a sent prompt back into the composer, or edits a
    // display-only copy of an assistant answer.
    onResumeInterruptedTask: (() -> Unit)? = null,
    onReviewChanges: (() -> Unit)? = null,
    onEditMessage: (String) -> Unit = {},
    onReviseMessage: ((String, String) -> Boolean)? = null,
    onSendReply: ((String, String, String?) -> Boolean)? = null,
    onEditAssistantCopy: (String, String) -> Unit = { _, _ -> },
    onTakePhoto: () -> Unit = {},
    selectedSkill: String? = null,
    skillProjectId: String? = null,
    onSelectSkill: (String) -> Unit = {},
    onClearSkill: () -> Unit = {},
    // Composer tools menu. Every picked Uri goes through the same attachment pipeline the app
    // already used, so the "+" button replaces the old attach icon, never the plumbing.
    onAddAttachments: (List<android.net.Uri>) -> Unit = {},
    swarmsActive: Boolean = false,
    swarmWorkerCount: Int = 0,
    /** Per-agent activity slices while a swarm runs, so each worker collapses on its own. */
    swarmActivityGroups: List<ActivityAgentGroup> = emptyList(),
    liveTaskId: String = "live-activity",
    queuedFollowUps: List<QueuedFollowUp> = emptyList(),
    onSteerFollowUp: (String) -> Unit = {},
    onRemoveFollowUp: (String) -> Unit = {},
    /** Instructions added while the run was already working, still waiting to be applied. */
    readOnly: Boolean = false,
    readOnlyBlocked: Boolean = false,
    onContinueHere: () -> Unit = {},
    activeCloudBuild: CloudBuildRecord? = null,
    pendingCloudCompletion: com.orqen.harness.cloud.PendingCloudCompletion? = null,
    onInstallCloudApk: () -> Unit = {},
    onDownloadCloudApk: () -> Unit = {},
    onInstallCloudApkPath: (String?) -> Unit = { onInstallCloudApk() },
    onDownloadCloudApkPath: (String?) -> Unit = { onDownloadCloudApk() },
    onRetryPendingCloudBuild: () -> Unit = {},
    onSyncLatestCloudBuild: () -> Unit = {},
    onOpenCloudRun: (String) -> Unit = {},
    liveAnswer: String = "",
    liveAnswerId: String = "",
    draft: String = "",
    draftKey: String = "",
    onDraftChange: (String) -> Unit = {},
    telemetryDisplayConfig: com.orqen.harness.intelligence.TelemetryDisplayConfig =
        com.orqen.harness.intelligence.TelemetryDisplayConfig.DEFAULT,
    telemetryProvider: String = "",
    telemetryModel: String = "",
    chatContextSettings: ChatContextQuickSettings? = null,
    callProvider: ProviderProfile? = null,
    projectCallPermissions: ComposerPermissionSettings? = null,
    projectProviderPicker: ProjectProviderPicker? = null,
    composerModels: ComposerModelSettings? = null,
    onOpenSwarms: (() -> Unit)? = null,
    attachmentsBusy: Boolean = false,
    onOpenComposerModels: (() -> Unit)? = null,
    composerSendEnabled: Boolean = true,
    interceptSend: ((String, () -> Unit) -> Boolean)? = null,
) {
    val view = LocalView.current
    // Keep the screen on while the selected agent is working in this chat. Released automatically
    // when the task finishes or the user leaves the chat tab.
    DisposableEffect(isRunning) {
        view.keepScreenOn = isRunning
        onDispose { view.keepScreenOn = false }
    }
    // Seeded from the draft stored on disk, and re-seeded whenever the active chat changes so
    // each conversation keeps its own unsent text.
    var prompt by rememberSaveable(draftKey) { mutableStateOf(draft) }
    var replyId by rememberSaveable(draftKey) { mutableStateOf<String?>(null) }
    // A revision is not a new draft: cancelling or replacing the original must not
    // overwrite the unsent text, reply target, skill, or attachments already in the composer.
    var revisionId by rememberSaveable(draftKey) { mutableStateOf<String?>(null) }
    var revisionText by rememberSaveable(draftKey) { mutableStateOf("") }
    val editorFocus = remember { FocusRequester() }
    fun closeRevision() {
        revisionId = null
        revisionText = ""
    }
    val activeMessages = remember(messages) { ProjectChatRevisions.active(messages) }
    val archivedCount = messages.size - activeMessages.size
    var showArchived by rememberSaveable(draftKey) { mutableStateOf(false) }
    val displayedMessages = if (showArchived) messages else activeMessages
    val activeIds = remember(activeMessages) { activeMessages.map { it.id } }
    val motionContext = LocalContext.current
    val motionAccessibility = remember(motionContext) {
        motionContext.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
    }
    val allowVisualReveal = !readOnly && !showArchived &&
        android.animation.ValueAnimator.areAnimatorsEnabled() && motionAccessibility?.isEnabled != true
    val revealCandidate = activeMessages.lastOrNull { it.workItems.isEmpty() }?.takeUnless {
        it.fromUser || it.superseded || it.text.isBlank() || ChatTranscriptExport.isWelcome(it)
    }
    val arrivals = remember(draftKey) { AnswerArrivalState() }
    val liveId = liveAnswerId.takeIf { liveAnswer.isNotBlank() && it.isNotBlank() }
    val startsReveal = ChatAnswerReveal.shouldStart(
        arrivals.ids, activeIds, revealCandidate?.id, arrivals.liveId ?: liveId, allowVisualReveal,
    )
    val revealAt = if (startsReveal) android.os.SystemClock.elapsedRealtime() else arrivals.revealAt
    val revealId = if (startsReveal) revealCandidate?.id else arrivals.revealId
    SideEffect {
        arrivals.ids = activeIds
        arrivals.liveId = liveId
        arrivals.revealAt = revealAt.takeIf { allowVisualReveal }
        arrivals.revealId = revealId.takeIf { allowVisualReveal }
    }
    val revising = revisionId != null
    val revisionOriginal = remember(activeMessages, revisionId) {
        activeMessages.firstOrNull { it.id == revisionId && it.fromUser && !it.superseded }
    }
    val canStartRevision = !readOnly && !isRunning && !liveChatActivity && approval == null && onReviseMessage != null
    val replyingTo = remember(activeMessages, replyId) { replyId?.let { ProjectChatRevisions.reply(activeMessages, it) } }
    val replyAction: ((String) -> Unit)? = if (!readOnly && !revising && onSendReply != null) ({ id -> replyId = id }) else null
    // Only the current unanswered offer can prefill the composer, including after reopening.
    val currentIdeaOffer = remember(activeMessages, isRunning, readOnly) {
        val answer = activeMessages.lastOrNull()
        val request = activeMessages.getOrNull(activeMessages.size - 2)
        if (isRunning || readOnly || answer == null || answer.fromUser || request?.fromUser != true) null
        else ProjectIdeaPicker.forMessage(request.id, request.text, answer.id)
    }
    // Persist what was typed, coalesced: a write per keystroke would hammer the disk.
    val currentSavedDraft by androidx.compose.runtime.rememberUpdatedState(draft)
    val persistDraft by androidx.compose.runtime.rememberUpdatedState(onDraftChange)
    LaunchedEffect(draftKey) {
        androidx.compose.runtime.snapshotFlow { prompt }.collectLatest { text ->
            if (text != currentSavedDraft) {
                delay(300)
                persistDraft(text)
            }
        }
    }
    var showCloudLogs by rememberSaveable { mutableStateOf(false) }
    val chatScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    DisposableEffect(Unit) {
        onDispose { focusManager.clearFocus(force = true) }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            // The IME must never come back on its own when the user returns to the app.
            if (event == Lifecycle.Event.ON_STOP) {
                focusManager.clearFocus(force = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var inspectedCloudLogsRecord by remember { mutableStateOf<CloudBuildRecord?>(null) }
    inspectedCloudLogsRecord?.let { record ->
        CloudBuildLogDialog(record = record, onDismiss = { inspectedCloudLogsRecord = null })
    }
    // True while the newest item (message, live panel, or approval card) is on screen.
    val readerAtBottom by remember {
        derivedStateOf {
            !listState.canScrollForward
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        if (!readOnly && telemetryDisplayConfig.showContextIndicator && draftKey.contains('/')) {
            SessionContextBarHost(draftKey, telemetryProvider, telemetryModel, activeMessages, chatSettings = chatContextSettings)
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (archivedCount > 0) {
                    item(key = "archived-branch-switch") {
                        TextButton(onClick = { showArchived = !showArchived }) {
                            Text(stringResource(if (showArchived) R.string.message_archive_hide
                                else R.string.message_archive_show, archivedCount))
                        }
                    }
                }
                items(displayedMessages, key = { it.id }) { message ->
                    if (message.workItems.isNotEmpty()) {
                        val normalWork = message.workItems.filterNot { it.recoveryPlanPayload != null }
                        if (telemetryDisplayConfig.showAgentActivity && normalWork.isNotEmpty()) {
                            // One collapsible card per task, collapsed by default. Tool calls and
                            // results stay inside it instead of flooding the transcript.
                            CollapsibleActivityCard(
                                taskId = message.id,
                                scopeKey = draftKey,
                                items = normalWork,
                                isRunning = false,
                                durationMillis = message.workedMillis,
                                modifier = Modifier.padding(vertical = 2.dp),
                            )
                        }
                    } else {
                        Column(Modifier.fillMaxWidth()) {
                            MessageBubble(
                                message = message,
                                onRunInTerminal = onRunInTerminal,
                                onOpenAttachment = onOpenAttachment,
                                onEdit = if (canStartRevision && message.fromUser && !message.superseded) {
                                    {
                                        revisionId = message.id
                                        revisionText = message.text
                                        editorFocus.requestFocus()
                                    }
                                } else null,
                                onReply = replyAction?.takeUnless { message.superseded },
                                revealStartedAt = revealAt.takeIf { allowVisualReveal && message.id == revealId },
                            )
                            if (message.fromUser && message.steeringRead) {
                                Text(stringResource(R.string.message_steering_read),
                                    modifier = Modifier.align(Alignment.End).padding(end = 4.dp, top = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (message.id in waitingDiscussionIds) {
                                Row(
                                    modifier = Modifier.padding(top = 7.dp, start = 4.dp).testTag("discussion-waiting"),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp)
                                    Text(stringResource(R.string.discussion_waiting),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (currentIdeaOffer != null && onConfirmIdea != null && message.id == activeMessages.lastOrNull()?.id) {
                                ProjectIdeaChecklist(message.id, currentIdeaOffer, onConfirmIdea)
                            }
                            if (onReviewChanges != null && (message.workReport?.fileCount ?: 0) > 0 &&
                                message.id == activeMessages.lastOrNull { it.workReport != null }?.id) {
                                TextButton(onClick = onReviewChanges) { Text(stringResource(R.string.ws_tap_review_diff)) }
                            }
                            if (!message.fromUser && message.turnTelemetry != null) {
                                CompactTurnUsageFooter(
                                    telemetry = message.turnTelemetry,
                                    config = telemetryDisplayConfig,
                                )
                            }
                        }
                    }
                }
                // The answer still arriving. It carries the id it will be committed with, so the
                // row is reused instead of being torn down and re-added when the run ends.
                if (liveAnswer.isNotBlank()) {
                    item(key = liveAnswerId.ifEmpty { "live-answer" }) {
                        MessageBubble(
                            ChatMessage(id = liveAnswerId, fromUser = false, text = liveAnswer),
                            onRunInTerminal,
                            onOpenAttachment,
                            onEdit = null, onReply = null,
                        )
                    }
                }
                // APK build status, logs, and Download/Install actions live exclusively in
                // the Top App Bar APK Build Manager popup — keeping the chat timeline clean.
                // One live Activity Card for the running task. It starts as "Thinking…" and is
                // updated in place, so the transcript gains no tool-call rows while it runs.
                if (liveChatActivity) {
                    item(key = "live-activity") {
                        val started = taskStartedAtMillis ?: System.currentTimeMillis()
                        val ended = taskFinishedAtMillis ?: System.currentTimeMillis()
                        CollapsibleActivityCard(
                            taskId = liveTaskId,
                            scopeKey = draftKey,
                            startedAtMillis = taskStartedAtMillis,
                            items = liveProcess.filterNot { it.recoveryPlanPayload != null },
                            isRunning = isRunning || thinkingActive,
                            durationMillis = (ended - started).coerceAtLeast(0L),
                            agentGroups = swarmActivityGroups,
                            modifier = Modifier.padding(vertical = 2.dp),
                            detailsEnabled = telemetryDisplayConfig.showAgentActivity,
                            headline = livePhaseTitle.takeIf { liveProcess.isEmpty() || !telemetryDisplayConfig.showAgentActivity },
                        )
                    }
                }
                approval?.let { request -> item { ApprovalCard(request, onApproval) } }
            }
            if (!readerAtBottom) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .clickable {
                            chatScope.launch {
                                listState.animateScrollToItem(
                                    (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0),
                                )
                            }
                        },
                    shape = CircleShape,
                    shadowElevation = 4.dp,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Row(
                        Modifier.padding(start = 13.dp, end = 15.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            stringResource(R.string.ws_latest),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
        if (readOnly) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Default.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.ws_readonly_history), fontWeight = FontWeight.SemiBold)
                        Text(
                            if (readOnlyBlocked) {
                                stringResource(R.string.ws_readonly_blocked)
                            } else {
                                stringResource(R.string.ws_readonly_finished)
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!readOnlyBlocked) {
                        TextButton(onClick = onContinueHere) { Text(stringResource(R.string.ws_open)) }
                    }
                }
            }
        } else Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                if (queuedFollowUps.isNotEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        queuedFollowUps.forEach { followUp ->
                            QueuedFollowUpCard(
                                followUp = followUp,
                                onSteer = { onSteerFollowUp(followUp.id) },
                                onRemove = { onRemoveFollowUp(followUp.id) },
                            )
                        }
                    }
                }
                if (!revising && pendingAttachments.isNotEmpty()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pendingAttachments.forEach { attachment ->
                            AttachmentChip(
                                attachment = attachment,
                                onOpen = null,
                                onRemove = { onRemoveAttachment(attachment.id) },
                            )
                        }
                    }
                }

                selectedSkill?.takeUnless { revising }?.let { name ->
                    val title = com.orqen.harness.runtime.featuredSkills.firstOrNull { it.name == name }?.title ?: name
                    androidx.compose.material3.InputChip(
                        selected = true,
                        onClick = onClearSkill,
                        label = { Text(title, maxLines = 1) },
                        trailingIcon = {
                            Icon(Icons.Default.Close, stringResource(R.string.skills_remove_draft), Modifier.size(16.dp))
                        },
                    )
                }
                val skillQuery = if (revising) null else skillProjectId?.let { slashSkillQuery(prompt) }
                if (skillProjectId != null && skillQuery != null) {
                    ChatSkillPicker(skillProjectId, skillQuery, onChoose = { skill ->
                        onSelectSkill(skill)
                        prompt = ""
                    })
                    Spacer(Modifier.height(8.dp))
                }

                val canSend = composerSendEnabled && if (revising) {
                    canStartRevision && revisionOriginal != null && revisionText.isNotBlank() &&
                        revisionText.trim() != revisionOriginal.text.trim()
                } else {
                    (prompt.isNotBlank() && prompt != "/") || pendingAttachments.isNotEmpty()
                }
                val composerText = if (revising) revisionText else prompt

                fun submitComposerText(text: String): Boolean {
                    val quote = replyingTo
                    fun accepted() {
                        replyId = null
                        prompt = ""
                        onDraftChange("")
                        onClearSkill()
                    }
                    if (interceptSend?.invoke(text, ::accepted) == true) return false
                    val sent = if (quote != null && onSendReply != null) {
                        onSendReply(quote.messageId, text, selectedSkill)
                    } else {
                        onSend(text, selectedSkill)
                    }
                    if (sent) accepted()
                    return sent
                }

                if (swarmsActive) {
                    SwarmStatusChip(
                        workerCount = swarmWorkerCount,
                        running = isRunning,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }

                CompactComposerFrame(canSend) {
                    Column(Modifier.fillMaxWidth()) {
                        if (revising) {
                            Row(
                                modifier = Modifier.fillMaxWidth().testTag("project-composer-revision")
                                    .padding(start = 12.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    stringResource(R.string.project_composer_edit_original),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                IconButton(onClick = ::closeRevision) {
                                    Icon(Icons.Default.Close, stringResource(R.string.project_composer_cancel_edit), Modifier.size(18.dp))
                                }
                            }
                        } else if (replyingTo != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.message_replying_to), fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                    Text(replyingTo.preview, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { replyId = null }) {
                                    Icon(Icons.Default.Close, stringResource(R.string.action_cancel), Modifier.size(17.dp))
                                }
                            }
                        }
                        CompactComposerInput(
                            text = composerText,
                            onChange = { if (revising) revisionText = it else prompt = it },
                            placeholder = if (revising) stringResource(R.string.message_edit_hint)
                                else stringResource(R.string.chat_message_agent, "Orqen Harness"),
                            modifier = Modifier.testTag("project-composer-input").focusRequester(editorFocus),
                        )
                        CompactComposerActions(Modifier.testTag("project-composer-actions")) {
                            if (!revising) key(draftKey) { ChatToolsButton(
                                attachmentLimitReached = attachmentsBusy || pendingAttachments.size >= 5,
                                onPickedUris = onAddAttachments,
                                onTakePhoto = onTakePhoto,
                                onOpenSwarms = onOpenSwarms,
                            ) }
                            if (!revising) key(draftKey) {
                                projectCallPermissions?.let { ComposerPermissionsButton(it, compact = true) }
                            }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (!revising) {
                                    if (onOpenComposerModels != null) ComposerProviderLabel(
                                        composerModels?.agentLabel ?: telemetryProvider,
                                        composerModels?.active ?: telemetryModel, Modifier, onOpenComposerModels)
                                    else ComposerModelControl(composerModels, telemetryModel,
                                        callProvider?.connectionLabel.orEmpty(), projectProviderPicker)
                                }
                            }
                            if (!revising && callProvider != null && draftKey.contains('/')) {
                                androidx.compose.runtime.key(draftKey) {
                                    ChatCallButton(draftKey, modelSettings = composerModels, providerPicker = projectProviderPicker,
                                        projectPermissions = projectCallPermissions)
                                }
                            }
                            if (isRunning) {
                                CompactComposerIcon(
                                    icon = Icons.Default.Stop,
                                    label = stringResource(R.string.ws_stop_ai_task),
                                    background = MaterialTheme.colorScheme.error,
                                    foreground = MaterialTheme.colorScheme.onError,
                                    onClick = onStop,
                                )
                            }
                            if (!isRunning && !revising && onResumeInterruptedTask != null) {
                                Box(
                                    Modifier.height(46.dp).testTag("resume-interrupted-task")
                                        .clickable(role = Role.Button, onClick = onResumeInterruptedTask)
                                        .padding(horizontal = 2.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        Modifier.heightIn(min = 29.dp)
                                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(13.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                        Text(stringResource(R.string.chat_resume_interrupted),
                                            fontSize = 11.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                    }
                                }
                            }
                            if (!isRunning || canSend) {
                                CompactComposerIcon(
                                    icon = Icons.Default.ArrowUpward,
                                    label = stringResource(if (revising) R.string.project_composer_send_revision else R.string.chat_send),
                                    background = if (canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    foreground = if (canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    enabled = canSend,
                                    onClick = {
                                        val editedMessageId = revisionId
                                        if (canSend && editedMessageId != null) {
                                            if (onReviseMessage?.invoke(editedMessageId, revisionText) == true) closeRevision()
                                        } else if (canSend) {
                                            submitComposerText(prompt)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shows one instruction that was added while the agent was already working.
 *
 * It is visually distinct from a queued follow-up on purpose: this text is folded into the running
 * task, so it is already being acted on rather than waiting for the current task to end.
 */
@Composable
internal fun CompactComposerIcon(
    icon: ImageVector,
    label: String,
    background: Color,
    foreground: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(Modifier.width(40.dp).height(46.dp).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(29.dp).background(background, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = foreground, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun InterjectionCard(
    interjection: LiveInterjection,
    onRemove: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.size(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.an_interjection_title),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    interjection.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    stringResource(R.string.an_interjection_pending),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(R.string.an_interjection_remove),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun QueuedFollowUpCard(
    followUp: QueuedFollowUp,
    onSteer: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    followUp.prompt,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (followUp.attachments.isNotEmpty()) {
                    Text(
                        pluralStringResource(R.plurals.an_attachments, followUp.attachments.size, followUp.attachments.size),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(onClick = onSteer) { Text(stringResource(R.string.an_steer)) }
            IconButton(onClick = onRemove, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(R.string.an_remove_queued_follow_up),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LiveClaudeProcess(
    processItems: List<ActivityItem>,
    isRunning: Boolean,
    startedAtMillis: Long?,
    finishedAtMillis: Long?,
    thinkingActive: Boolean,
) {
    val elapsedSeconds = startedAtMillis?.let { rememberLiveElapsedSeconds(it).toLong() } ?: 0L
    ClaudeActivityDisclosure(
        items = processItems,
        headline = activityHeadline(processItems, elapsedSeconds, thinkingActive),
        isRunning = isRunning,
    )
}

@Composable
private fun WorkBlockCard(message: ChatMessage) {
    val seconds = (message.workedMillis / 1_000L).coerceAtLeast(1L)
    Column {
        ClaudeActivityDisclosure(
            items = message.workItems,
            headline = activityHeadline(message.workItems, seconds, message.workItems.isEmpty()),
        )
        if (message.workItems.lastOrNull()?.title?.startsWith("Task stopped") == true) {
            Text(
                text = stringResource(R.string.ws_worked_for, formatDuration(seconds)),
                modifier = Modifier.padding(start = 29.dp, bottom = 6.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun ClaudeActivityDisclosure(
    items: List<ActivityItem>,
    headline: String,
    isRunning: Boolean = false,
) {
    var expandedItems by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    // Older saved chats may contain hundreds of polling steps. Rendering all of them inside
    // one lazy-list item can monopolize the UI thread, so show the latest useful window.
    val visibleItems = items.asSequence().filter { it.recoveryPlanPayload == null }.toList().takeLast(32)
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
        if (visibleItems.isEmpty()) {
            ActivitySummaryRow(
                item = null,
                text = headline,
                expanded = 0 in expandedItems,
                showProgress = isRunning,
                onToggle = {
                    expandedItems = if (0 in expandedItems) expandedItems - 0 else expandedItems + 0
                },
            )
            if (0 in expandedItems) ActivityExpandedDetail(null, stringResource(R.string.ws_activity_reviewing_request))
        } else {
            visibleItems.forEachIndexed { index, item ->
                ActivitySummaryRow(
                    item = item,
                    text = compactActivityText(item),
                    expanded = index in expandedItems,
                    showProgress = isRunning && !item.isComplete,
                    onToggle = {
                        expandedItems = if (index in expandedItems) expandedItems - index else expandedItems + index
                    },
                )
                if (index in expandedItems) ActivityExpandedDetail(item, activityDetail(item))
            }
        }
    }
}

@Composable
private fun AnimatedThinkingDots(
    modifier: Modifier = Modifier,
    dotColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val transition = rememberInfiniteTransition(label = "thinking_dots")
    val dot1Offset = transition.animateFloat(
        initialValue = 0f,
        targetValue = -3.5f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1200
                0f at 0
                -3.5f at 240
                0f at 480
                0f at 1200
            },
            repeatMode = RepeatMode.Restart,
            initialStartOffset = StartOffset(0),
        ),
        label = "dot1",
    )
    val dot2Offset = transition.animateFloat(
        initialValue = 0f,
        targetValue = -3.5f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1200
                0f at 0
                -3.5f at 240
                0f at 480
                0f at 1200
            },
            repeatMode = RepeatMode.Restart,
            initialStartOffset = StartOffset(200),
        ),
        label = "dot2",
    )
    val dot3Offset = transition.animateFloat(
        initialValue = 0f,
        targetValue = -3.5f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1200
                0f at 0
                -3.5f at 240
                0f at 480
                0f at 1200
            },
            repeatMode = RepeatMode.Restart,
            initialStartOffset = StartOffset(400),
        ),
        label = "dot3",
    )

    val dot1Alpha = transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1200
                0.35f at 0
                1f at 240
                0.35f at 480
                0.35f at 1200
            },
            repeatMode = RepeatMode.Restart,
            initialStartOffset = StartOffset(0),
        ),
        label = "dot1_alpha",
    )
    val dot2Alpha = transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1200
                0.35f at 0
                1f at 240
                0.35f at 480
                0.35f at 1200
            },
            repeatMode = RepeatMode.Restart,
            initialStartOffset = StartOffset(200),
        ),
        label = "dot2_alpha",
    )
    val dot3Alpha = transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 1200
                0.35f at 0
                1f at 240
                0.35f at 480
                0.35f at 1200
            },
            repeatMode = RepeatMode.Restart,
            initialStartOffset = StartOffset(400),
        ),
        label = "dot3_alpha",
    )

    Row(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(3.5.dp)
                .graphicsLayer {
                    translationY = dot1Offset.value * density
                    alpha = dot1Alpha.value
                }
                .background(dotColor, CircleShape),
        )
        Box(
            Modifier
                .size(3.5.dp)
                .graphicsLayer {
                    translationY = dot2Offset.value * density
                    alpha = dot2Alpha.value
                }
                .background(dotColor, CircleShape),
        )
        Box(
            Modifier
                .size(3.5.dp)
                .graphicsLayer {
                    translationY = dot3Offset.value * density
                    alpha = dot3Alpha.value
                }
                .background(dotColor, CircleShape),
        )
    }
}

@Composable
private fun ActivitySummaryRow(
    item: ActivityItem?,
    text: String,
    expanded: Boolean,
    showProgress: Boolean,
    onToggle: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            activityIcon(item),
            null,
            Modifier.size(16.dp),
            tint = muted,
        )
        Spacer(Modifier.width(9.dp))
        Text(text, Modifier.weight(1f), fontSize = 13.sp, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (showProgress) {
            AnimatedThinkingDots(dotColor = muted)
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
            if (expanded) stringResource(R.string.ws_collapse_activity) else stringResource(R.string.ws_expand_activity),
            Modifier.size(18.dp),
            tint = muted,
        )
    }
}

@Composable
private fun activityIcon(item: ActivityItem?): ImageVector {
    // "Files changed" is stored in the language active when it was recorded; match both
    // the current translation and the English title kept in older chat history.
    val filesChangedTitle = stringResource(R.string.vm_files_changed)
    if (item == null) return Icons.Default.AutoAwesome
    val task = item.title
        .removePrefix("Running ")
        .removeSuffix(" completed")
        .trim()
    return when {
        item.isCommand || task.equals("Bash", ignoreCase = true) -> Icons.Default.Terminal
        task.equals("Write", ignoreCase = true) ||
            task.equals("Edit", ignoreCase = true) ||
            task.equals("NotebookEdit", ignoreCase = true) -> Icons.Default.Edit
        task.equals("Read", ignoreCase = true) -> Icons.Default.Description
        task.equals("Glob", ignoreCase = true) ||
            task.equals("Grep", ignoreCase = true) -> Icons.Default.Search
        item.title == filesChangedTitle || task.contains("file", ignoreCase = true) -> Icons.Default.Description
        else -> Icons.Default.AutoAwesome
    }
}

@Composable
private fun ActivityExpandedDetail(item: ActivityItem?, detail: String) {
    if (item?.isCommand == true) {
        Text(
            detail,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 25.dp, end = 8.dp, bottom = 8.dp),
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
        )
    } else {
        MarkdownText(
            markdown = detail,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 25.dp, end = 8.dp, bottom = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun compactActivityText(item: ActivityItem): String {
    val detail = activityDetail(item)
    // While a model is thinking, show the newest words: the opening of a reasoning block never
    // changes, so showing it made live thinking look frozen until the next step (#88).
    val shown = if (item.title == "Think" && !item.isComplete) liveTail(detail, 105)
    else detail.take(180).replace(Regex("\\s+"), " ").take(105)
    return "${activityDisplayName(item)} · $shown"
}

/** The last [max] characters of [text] on one line, with a leading ellipsis when cut. */
internal fun liveTail(text: String, max: Int): String {
    val flat = text.replace(Regex("\\s+"), " ").trim()
    return if (flat.length <= max) flat else "…" + flat.takeLast(max - 1).trimStart()
}

@Composable
private fun activityDetail(item: ActivityItem): String {
    if (item.title == "Think" && item.detail.contains("reasoning tokens processed", true)) {
        return stringResource(R.string.ws_activity_reviewed_request)
    }
    return item.detail.ifBlank { activityDisplayName(item) }
}

@Composable
private fun activityHeadline(items: List<ActivityItem>, seconds: Long, thinking: Boolean): String {
    val latest = items.lastOrNull { it.recoveryPlanPayload == null }
    val thinkLabel = stringResource(R.string.ws_activity_think)
    if (latest == null) return "$thinkLabel · ${stringResource(R.string.ws_activity_analyzing_request)} · ${formatDuration(seconds)}"
    if (thinking && latest.title == "Think") return "$thinkLabel · ${liveTail(latest.detail, 100)} · ${formatDuration(seconds)}"
    val latestName = activityDisplayName(latest)
    val detail = latest.detail.take(180).replace(Regex("\\s+"), " ").trim().ifBlank { latestName }
    return "$latestName · ${detail.take(100)} · ${formatDuration(seconds)}"
}

/**
 * Activity titles are stored as written: internal English markers ("Think", "Task stopped",
 * "Running <tool>", "<tool> completed") that the logic above parses, titles already localized
 * by MainViewModel, or English titles persisted by older versions. Translate at display time.
 */
@Composable
private fun activityDisplayName(item: ActivityItem): String {
    val legacyRes = legacyActivityTitles[item.title]
    return when {
        item.title == "Think" -> stringResource(R.string.ws_activity_think)
        item.title.startsWith("Task stopped") -> stringResource(R.string.ws_task_stopped)
        legacyRes != null -> stringResource(legacyRes)
        // "Running <tool>" / "<tool> completed" display as the tool name (a language-neutral ID).
        else -> activityName(item)
    }
}

/** English activity titles emitted by runtime bridges or saved by earlier app versions. */
private val legacyActivityTitles: Map<String, Int> = mapOf(
    "Understanding your request" to R.string.vm_understanding_request,
    "Changes kept" to R.string.vm_changes_kept,
    "Changes undone" to R.string.vm_changes_undone,
    "Undo unavailable" to R.string.vm_undo_unavailable,
    "Waiting for approval" to R.string.vm_waiting_approval,
    "Applying approved changes" to R.string.vm_applying_approved,
    "Action approved" to R.string.vm_action_approved,
    "Action rejected" to R.string.vm_action_rejected,
    "Files changed" to R.string.vm_files_changed,
    "Preview ready" to R.string.vm_preview_ready,
    "Task completed" to R.string.vm_task_completed,
    "Task interrupted" to R.string.vm_task_interrupted,
    "API key switched" to R.string.vm_api_key_switched,
    "Permission denied" to R.string.md_activity_permission_denied,
)

private fun activityName(item: ActivityItem): String = item.title
    .removePrefix("Running ")
    .removeSuffix(" completed")
    .replaceFirstChar { it.uppercase() }

@Composable
private fun completedProcessSummary(
    processItems: List<ActivityItem>,
    startedAtMillis: Long?,
    finishedAtMillis: Long?,
): String {
    val stopped = processItems.lastOrNull()?.title?.startsWith("Task stopped") == true
    val outcome = if (stopped) stringResource(R.string.ws_task_stopped) else stringResource(R.string.ws_task_completed)
    val steps = if (processItems.size == 1) stringResource(R.string.ws_steps_one) else stringResource(R.string.ws_steps_many, processItems.size)
    val duration = startedAtMillis?.let { start ->
        val end = finishedAtMillis ?: System.currentTimeMillis()
        formatDuration(((end - start) / 1000L).coerceAtLeast(0))
    }
    return if (duration != null) "$outcome · $duration · $steps" else "$outcome · $steps"
}

@Composable
private fun rememberLiveElapsedSeconds(startedAtMillis: Long): Int {
    var seconds by remember(startedAtMillis) {
        mutableIntStateOf(((System.currentTimeMillis() - startedAtMillis) / 1000L).toInt().coerceAtLeast(0))
    }
    LaunchedEffect(startedAtMillis) {
        while (true) {
            delay(1_000)
            seconds = ((System.currentTimeMillis() - startedAtMillis) / 1000L).toInt().coerceAtLeast(0)
        }
    }
    return seconds
}

@Composable
private fun formatDuration(totalSeconds: Long): String = when {
    totalSeconds >= 3_600 -> stringResource(R.string.ws_duration_hm, totalSeconds / 3_600, (totalSeconds % 3_600) / 60)
    totalSeconds >= 60 -> stringResource(R.string.ws_duration_ms, totalSeconds / 60, totalSeconds % 60)
    else -> stringResource(R.string.ws_duration_s, totalSeconds)
}

/**
 * The end-of-run account of what changed, grouped by the part of the project it belongs to.
 *
 * The activity list above scrolls past while the agent works; this card stays in the chat so the
 * result can be read later without replaying the whole run.
 */
@Composable
private fun WorkReportCard(report: WorkReport, messageId: String, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable(messageId) { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(if (expanded) R.string.wr_collapse else R.string.wr_expand),
                ) { expanded = !expanded }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.wr_title),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (report.fileCount > 0) {
                    Text(
                        text = if (report.fileCount == 1) stringResource(R.string.wr_summary_files_one)
                            else stringResource(R.string.wr_summary_files_many, report.fileCount),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                    if (report.durationMillis > 0L) {
                        Text(
                            text = stringResource(
                                R.string.wr_duration_label,
                                formatDuration((report.durationMillis / 1_000L).coerceAtLeast(1L)),
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    report.sections.forEach { section ->
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = workAreaLabel(section.area),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (section.files.size == 1) {
                                    stringResource(R.string.wr_section_summary_one, section.additions, section.deletions)
                                } else {
                                    stringResource(R.string.wr_section_summary_many, section.files.size, section.additions, section.deletions)
                                },
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        section.files.forEach { file -> WorkReportFileRow(file) }
                    }
                    if (report.steps.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.wr_commands_title),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        report.steps.forEach { step ->
                            Text(
                                text = "$ ${step.command}",
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkReportFileRow(file: WorkReportFile) {
    val (letter, color, label) = when (file.kind) {
        ChangeStatus.ADDED -> Triple("A", Color(0xFF83E6B8), stringResource(R.string.wr_kind_added))
        ChangeStatus.DELETED -> Triple("D", Color(0xFFFFA4A4), stringResource(R.string.wr_kind_deleted))
        ChangeStatus.MODIFIED -> Triple("M", Color(0xFFFFD48A), stringResource(R.string.wr_kind_modified))
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 2.dp, top = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = letter,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.semantics { contentDescription = label },
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = file.path,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (file.additions > 0) {
            Text(text = "+${file.additions}", fontSize = 10.sp, color = Color(0xFF83E6B8))
        }
        if (file.deletions > 0) {
            Spacer(Modifier.width(4.dp))
            Text(text = "−${file.deletions}", fontSize = 10.sp, color = Color(0xFFFFA4A4))
        }
    }
}

@Composable
private fun workAreaLabel(area: WorkArea): String = stringResource(
    when (area) {
        WorkArea.INTERFACE -> R.string.wr_area_interface
        WorkArea.CODE -> R.string.wr_area_code
        WorkArea.TESTS -> R.string.wr_area_tests
        WorkArea.DOCS -> R.string.wr_area_docs
        WorkArea.BUILD -> R.string.wr_area_build
        WorkArea.RESOURCES -> R.string.wr_area_resources
        WorkArea.NATIVE -> R.string.wr_area_native
        WorkArea.CONFIG -> R.string.wr_area_config
        WorkArea.OTHER -> R.string.wr_area_other
    },
)


/**
 * The "when" line under a message.
 *
 * A user message shows the time it was sent; an answer shows when it started, when it finished
 * and how long it took. Without it a long task is indistinguishable from a dead one: the bubble
 * looks the same at minute one and minute thirty.
 */
@Composable
private fun MessageTimeCaption(message: ChatMessage) {
    val clock = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val sentLabel = remember(message.id, message.createdAt) {
        clock.format(Date.from(message.createdAt))
    }
    val completed = message.completedAt
    val caption = when {
        message.fromUser -> stringResource(R.string.message_sent_at, sentLabel)
        completed != null && message.workedMillis > 0L -> {
            val startedLabel = remember(message.id, completed, message.workedMillis) {
                clock.format(Date.from(Instant.ofEpochMilli(completed.toEpochMilli() - message.workedMillis)))
            }
            val finishedLabel = remember(message.id, completed) { clock.format(Date.from(completed)) }
            stringResource(
                R.string.message_run_timeline,
                startedLabel,
                finishedLabel,
                formatDuration((message.workedMillis / 1_000L).coerceAtLeast(1L)),
            )
        }
        completed != null -> {
            val finishedLabel = remember(message.id, completed) { clock.format(Date.from(completed)) }
            stringResource(R.string.message_finished_at, finishedLabel)
        }
        else -> ""
    }
    if (caption.isBlank()) return
    Text(
        text = caption,
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 10.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 10.sp,
    )
}

@Composable
internal fun MessageBubbleSurface(fromUser: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        color = if (fromUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        content = content,
    )
}

@Composable
private fun MessageBubbleBody(
    fromUser: Boolean,
    displayedText: String,
    onRunCode: ((String) -> Unit)? = null,
    revealStartedAt: Long? = null,
) {
    val padding = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 8.dp)
    if (fromUser) {
        Text(
            text = displayedText,
            modifier = padding,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    } else {
        MarkdownText(
            markdown = displayedText,
            modifier = padding,
            color = MaterialTheme.colorScheme.onSurface,
            onRunCode = onRunCode,
            revealStartedAt = revealStartedAt,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun MessageBubble(
    message: ChatMessage,
    onRunInTerminal: ((String) -> Unit)?,
    onOpenAttachment: (ChatAttachment) -> Unit,
    onEdit: (() -> Unit)? = null,
    onReply: ((String) -> Unit)? = null,
    revealStartedAt: Long? = null,
    allowSaveToMemory: Boolean = true,
) {
    val displayedText = if (ChatTranscriptExport.isWelcome(message)) {
        stringResource(R.string.chat_welcome)
    } else {
        message.text
    }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val copiedMessage = stringResource(R.string.message_menu_copied)
    var menuOpen by remember(message.id) { mutableStateOf(false) }
    var menuPoint by remember(message.id) { mutableStateOf(Offset.Zero) }
    var showSelectDialog by remember(message.id) { mutableStateOf(false) }
    var saveMemory by remember(message.id) { mutableStateOf(false) }
    val canRevise = message.fromUser && !message.superseded && onEdit != null
    val canReply = !message.superseded && message.text.isNotBlank() && onReply != null
    val menuLabel = stringResource(R.string.message_menu_subtitle)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start) {
        // Wrapping the bubble in a Box anchors the long-press menu to the bubble itself.
        Box(Modifier.fillMaxWidth(if (message.fromUser) .82f else .92f)) {
            MessageBubbleSurface(
                fromUser = message.fromUser,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(message.id) {
                        detectTapGestures(onLongPress = { offset ->
                            menuPoint = offset
                            menuOpen = true
                        })
                    }
                    .semantics {
                        onLongClick(label = menuLabel) {
                            menuPoint = Offset.Zero
                            menuOpen = true
                            true
                        }
                    },
            ) {
                Column(Modifier.padding(top = 12.dp)) {
                    if (message.superseded) {
                        Text(stringResource(R.string.message_before_edit_label), fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 5.dp))
                    }
                    message.replyTo?.let { ref ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .7f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                        ) {
                            Column(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                Text(stringResource(R.string.message_replying_to), fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.primary)
                                Text(ref.preview, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    MessageBubbleBody(message.fromUser, displayedText, onRunInTerminal, revealStartedAt)
                    if (message.edited) {
                        Text(
                            text = stringResource(R.string.message_edited_label),
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 4.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                        )
                    }
                    if (!message.fromUser && message.workedMillis > 0L) {
                        Text(
                            text = stringResource(R.string.ws_worked_for, formatDuration((message.workedMillis / 1_000L).coerceAtLeast(1L))),
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                        )
                    }
                    // Sent / finished clock times. The bubble itself answers "what", this answers
                    // "when": the time the message left the composer and, for an answer, the time
                    // the run ended together with how long it really took.
                    MessageTimeCaption(message)
                    if (message.attachments.isNotEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            message.attachments.forEach { attachment ->
                                AttachmentChip(attachment = attachment, onOpen = { onOpenAttachment(attachment) }, onRemove = null)
                            }
                        }
                    }
                    message.workReport?.let { report ->
                        if (!report.isEmpty) {
                            WorkReportCard(
                                report = report,
                                messageId = message.id,
                                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            Box(Modifier.absoluteOffset { IntOffset(menuPoint.x.toInt(), menuPoint.y.toInt()) }.size(1.dp)) {
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    modifier = Modifier.widthIn(min = 158.dp, max = 230.dp),
                ) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.message_menu_copy)) }, onClick = {
                        menuOpen = false
                        clipboard.setText(AnnotatedString(displayedText))
                        Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                    })
                    if (canRevise) DropdownMenuItem(text = { Text(stringResource(R.string.message_menu_edit)) }, onClick = {
                        menuOpen = false
                        onEdit?.invoke()
                    })
                    if (canReply) DropdownMenuItem(text = { Text(stringResource(R.string.message_menu_reply)) }, onClick = {
                        menuOpen = false
                        onReply?.invoke(message.id)
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.message_menu_select_text)) }, onClick = {
                        menuOpen = false
                        showSelectDialog = true
                    })
                }
            }
        }
    }
    if (saveMemory) SaveMemoryMessageDialog(message.text, !message.fromUser) { saveMemory = false }
    if (showSelectDialog) {
        AlertDialog(
            onDismissRequest = { showSelectDialog = false },
            title = { Text(stringResource(R.string.message_select_title)) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    MessageBubbleSurface(message.fromUser, Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                            // The same renderer as the original bubble, without animation,
                            // terminal actions, or a long-press menu competing with selection.
                            SelectionContainer {
                                MessageBubbleBody(message.fromUser, displayedText)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(displayedText))
                    showSelectDialog = false
                }) { Text(stringResource(R.string.message_copy_all)) }
                TextButton(onClick = { showSelectDialog = false }) { Text(stringResource(R.string.message_select_close)) }
            },
            dismissButton = {
                if (allowSaveToMemory && !message.superseded && message.text.isNotBlank() && !message.id.startsWith("orqen-idea-")) {
                    TextButton(onClick = { showSelectDialog = false; saveMemory = true }) {
                        Text(stringResource(R.string.memory_manual_excerpt))
                    }
                }
            },
        )
    }
}

@Composable
private fun AttachmentChip(
    attachment: ChatAttachment,
    onOpen: (() -> Unit)?,
    onRemove: (() -> Unit)?,
) {
    val icon = when {
        attachment.mimeType.startsWith("image/") -> Icons.Default.Image
        else -> Icons.Default.Description
    }
    Surface(
        modifier = Modifier.then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.padding(start = 9.dp, end = if (onRemove == null) 10.dp else 3.dp, top = 7.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(17.dp), tint = OrqenEmerald)
            Spacer(Modifier.width(7.dp))
            Column(Modifier.widthIn(max = 180.dp)) {
                Text(attachment.displayName, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatFileSize(attachment.sizeBytes), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Close, stringResource(R.string.ws_remove_attachment), Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
private fun ApprovalCard(
    request: ToolRequest,
    onApproval: (ToolRequest, Boolean, Boolean) -> Unit,
    showUnavailableRemember: Boolean = false,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, null, tint = OrqenEmerald)
                Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.ws_review_action), fontWeight = FontWeight.Bold)
            }
            Text(request.explanation)
            request.affectedPaths.forEach { Text("• $it", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onApproval(request, false, false) }, Modifier.weight(1f)) { Text(stringResource(R.string.ws_reject)) }
                Button(onClick = { onApproval(request, true, false) }, Modifier.weight(1f)) {
                    Text(stringResource(R.string.ws_allow_once))
                }
            }
            if (request.canRememberForProject || showUnavailableRemember && request.toolName != "verify_godot") {
                OutlinedButton(
                    onClick = { onApproval(request, true, true) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = request.canRememberForProject,
                ) { Text(stringResource(if (request.toolName == "verify_godot") R.string.godot_allow_this_game else R.string.ws_allow_project_edits)) }
                if (!request.canRememberForProject && request.toolName != "verify_godot") {
                    Text(stringResource(R.string.ai_status_remember_unavailable),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun FilesTab(files: List<WorkspaceEntry>, loading: Boolean, onRefresh: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ws_project_files), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (loading) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, stringResource(R.string.ws_refresh_files)) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (!loading && files.isEmpty()) {
            item { EmptyState(Icons.Default.Folder, stringResource(R.string.workspace_no_files), stringResource(R.string.workspace_no_files_description)) }
        }
        items(files, key = { it.path }) { entry ->
            Row(
                Modifier.fillMaxWidth().padding(start = (entry.depth * 20).dp).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                    null,
                    tint = if (entry.isDirectory) OrqenEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(11.dp))
                Text(entry.name, Modifier.weight(1f))
                if (!entry.isDirectory) {
                    Text(formatFileSize(entry.sizeBytes), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes < 1_024 -> "$bytes B"
    bytes < 1_048_576 -> "%.1f KB".format(bytes / 1_024.0)
    else -> "%.1f MB".format(bytes / 1_048_576.0)
}

@Composable
private fun ChangesTab(
    changes: List<ChangeItem>,
    onUndo: () -> Unit,
    onKeep: () -> Unit,
    onUndoFile: (String) -> Unit,
    onKeepFile: (String) -> Unit,
) {
    var selectedPath by rememberSaveable { mutableStateOf<String?>(null) }
    if (changes.isEmpty()) {
        EmptyState(Icons.Default.Code, stringResource(R.string.ws_no_changes_yet), stringResource(R.string.ws_no_changes_desc))
        return
    }
    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.ws_changed_file_count, changes.size),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
        HorizontalDivider()
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(changes, key = { it.path }) { change ->
                val parent = change.path.substringBeforeLast('/', "")
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 49.dp)
                        .clickable(role = Role.Button) { selectedPath = change.path }
                        .padding(horizontal = 16.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Description, null, Modifier.size(17.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text(change.path.substringAfterLast('/'), style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        if (parent.isNotBlank()) {
                            Text(parent, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (change.additions > 0) Text("+${change.additions}", style = MaterialTheme.typography.labelSmall, color = OrqenTeal)
                    if (change.deletions > 0) Text("-${change.deletions}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(Modifier.padding(start = 42.dp))
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onUndo) { Text(stringResource(R.string.ws_undo_task)) }
            TextButton(onClick = onKeep) { Text(stringResource(R.string.chat_keep_changes)) }
        }
    }
    changes.firstOrNull { it.path == selectedPath }?.let { change ->
        AlertDialog(
            onDismissRequest = { selectedPath = null },
            title = { Text(change.path.substringAfterLast('/'), maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(change.path, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 340.dp).background(Color(0xFF0B0E14))) {
                        items(change.diffLines) { line ->
                            Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) { DiffLineRow(line) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedPath = null; onKeepFile(change.path) }) {
                    Text(stringResource(R.string.ws_keep_file))
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedPath = null; onUndoFile(change.path) }) {
                    Text(stringResource(R.string.ws_undo_file))
                }
            },
        )
    }
}

@Composable
private fun DiffLineRow(line: DiffLine) {
    val marker = when (line.type) {
        DiffLineType.ADDITION -> "+"
        DiffLineType.DELETION -> "-"
        DiffLineType.CONTEXT -> " "
        DiffLineType.INFO -> "·"
    }
    val background = when (line.type) {
        DiffLineType.ADDITION -> Color(0xFF123226)
        DiffLineType.DELETION -> Color(0xFF3A1D22)
        else -> Color.Transparent
    }
    val foreground = when (line.type) {
        DiffLineType.ADDITION -> Color(0xFF83E6B8)
        DiffLineType.DELETION -> Color(0xFFFFA4A4)
        DiffLineType.INFO -> Color(0xFF8993A4)
        DiffLineType.CONTEXT -> Color(0xFFD5DAE3)
    }
    val oldNumber = line.oldLine?.toString().orEmpty().padStart(4)
    val newNumber = line.newLine?.toString().orEmpty().padStart(4)
    Text(
        text = "$oldNumber $newNumber  $marker ${line.text}",
        modifier = Modifier.fillMaxWidth().background(background).padding(horizontal = 8.dp, vertical = 2.dp),
        color = foreground,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        softWrap = false,
    )
}

@Composable
private fun PreviewTab(ready: Boolean, url: String?) {
    var address by rememberSaveable(url) { mutableStateOf(if (ready) url.orEmpty() else "") }
    var activeUrl by rememberSaveable(url) { mutableStateOf(if (ready) url else null) }
    var addressError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val localUrlError = stringResource(R.string.ws_preview_use_local_url)
    val externalBlockedError = stringResource(R.string.ws_preview_external_blocked)

    val navigate = {
        val normalized = normalizePreviewUrl(address)
        if (normalized == null) {
            addressError = localUrlError
        } else {
            addressError = null
            address = normalized
            activeUrl = normalized
        }
    }

    LaunchedEffect(ready, url) {
        if (ready && !url.isNullOrBlank() && activeUrl == null) {
            normalizePreviewUrl(url)?.let {
                address = it
                activeUrl = it
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            tonalElevation = 1.dp,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = address,
                        onValueChange = {
                            address = it
                            addressError = null
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text(stringResource(R.string.workspace_preview_url)) },
                        placeholder = { Text("localhost:3000") },
                        leadingIcon = {
                            Box(
                                Modifier.size(8.dp).background(
                                    if (activeUrl != null) OrqenTeal else MaterialTheme.colorScheme.outline,
                                    CircleShape,
                                ),
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = navigate) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = stringResource(R.string.ws_open_url))
                            }
                        },
                        isError = addressError != null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go,
                        ),
                        keyboardActions = KeyboardActions(onGo = { navigate() }),
                    )
                    IconButton(
                        onClick = { webView?.reload() ?: navigate() },
                        enabled = address.isNotBlank(),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.ws_refresh_preview))
                    }
                }
                if (addressError != null) {
                    Text(
                        addressError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 16.dp, top = 3.dp),
                    )
                } else if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 5.dp))
                }
            }
        }
        val targetUrl = activeUrl
        if (targetUrl == null) {
            EmptyState(Icons.Default.PlayArrow, stringResource(R.string.workspace_preview_not_running), stringResource(R.string.workspace_preview_not_running_description))
        } else {
            AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        webView = this
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loading = newProgress < 100
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val target = request?.url ?: return true
                                if (!target.isLoopbackPreviewUrl()) {
                                    addressError = externalBlockedError
                                    return true
                                }
                                address = target.toString()
                                return false
                            }

                            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                val target = request?.url ?: return blockedPreviewResponse()
                                return if (target.isLoopbackPreviewUrl()) null else blockedPreviewResponse()
                            }
                        }
                        loadUrl(targetUrl)
                    }
                },
                update = { current ->
                    webView = current
                    if (current.url != targetUrl) current.loadUrl(targetUrl)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun normalizePreviewUrl(input: String): String? {
    val raw = input.trim()
    if (raw.isBlank()) return null
    val withScheme = if ("://" in raw) raw else "http://$raw"
    val parsed = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
    if (!parsed.isLoopbackPreviewUrl() || parsed.host.isNullOrBlank()) return null
    return if (parsed.host == "0.0.0.0") {
        parsed.buildUpon().encodedAuthority(
            buildString {
                append("127.0.0.1")
                if (parsed.port >= 0) append(":${parsed.port}")
            },
        ).build().toString()
    } else {
        parsed.toString()
    }
}

private fun Uri.isLoopbackPreviewUrl(): Boolean =
    scheme in setOf("data", "blob", "about") ||
        (scheme in setOf("http", "https", "ws", "wss") && host in setOf("127.0.0.1", "localhost", "0.0.0.0"))

private fun blockedPreviewResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))

@Composable
private fun EmptyState(icon: ImageVector, title: String, body: String) {
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            Text(title, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/**
 * The Orqen brand mark shown across the app: startup screen, onboarding, top bars.
 *
 * It uses the official mark from the brand asset pack, vectorised to
 * `drawable/ic_orqen_mark.xml`, tinted with the primary accent so it reads on both
 * dark and light surfaces without shipping a second asset.
 */
@Composable
private fun BrandMark(modifier: Modifier = Modifier, compact: Boolean = false) {
    val size = if (compact) 30.dp else 46.dp
    Icon(
        painter = painterResource(R.drawable.ic_orqen_mark),
        contentDescription = "Orqen",
        modifier = modifier.size(size),
        tint = MaterialTheme.colorScheme.primary,
    )
}

/**
 * Work history for the current chat, built from what the runs actually recorded: each completed
 * task's activity count, duration and file report. Nothing here is synthesised.
 */
@Composable
private fun ChatWorkHistoryDialog(messages: List<ChatMessage>, onDismiss: () -> Unit) {
    val entries = messages.filter { it.workItems.isNotEmpty() || it.workReport != null }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.overflow_work_history), fontWeight = FontWeight.SemiBold) },
        text = {
            if (entries.isEmpty()) {
                Text(stringResource(R.string.overflow_work_history) + " · ∅", fontSize = 13.sp)
            } else {
                Column(
                    modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    entries.forEach { message ->
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                val report = message.workReport
                                Text(
                                    text = message.createdAt.atZone(java.time.ZoneId.systemDefault())
                                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.activity_summary_line,
                                        message.workItems.size,
                                        formatActivityDuration(message.workedMillis),
                                    ),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                if (report != null && report.files.isNotEmpty()) {
                                    Text(
                                        text = report.files.joinToString(", ") { it.path }.take(200),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun chatExportText(context: android.content.Context, messages: List<ChatMessage>, state: AppUiState): String =
    ChatTranscriptExport.format(
        messages,
        ChatTranscriptExport.Labels(
            you = AppStrings.get(context, R.string.chat_export_you),
            ai = AppStrings.get(context, R.string.chat_export_ai),
            welcome = AppStrings.get(context, R.string.chat_welcome),
            empty = AppStrings.get(context, R.string.chat_export_empty),
            activity = AppStrings.get(context, R.string.chat_export_activity),
            finished = AppStrings.get(context, R.string.chat_export_finished),
        ),
    ) + ChatTranscriptExport.activeRun(
        active = state.isRunning,
        header = AppStrings.get(context, R.string.chat_export_active_run),
        phase = state.runPhase.id,
        status = state.statusRowTitle,
        elapsedSeconds = state.taskStartedAtMillis?.let { (System.currentTimeMillis() - it).coerceAtLeast(0) / 1000 },
    )

/** Share one private-cache TXT file, not a plain-text clipboard payload. */
private suspend fun shareChatTranscriptFile(context: android.content.Context, transcript: String) {
    val uri = withContext(Dispatchers.IO) {
        val temp = java.io.File(context.cacheDir, "chat-exports").apply { mkdirs() }
        val now = System.currentTimeMillis()
        temp.listFiles()?.filter { now - it.lastModified() > 24L * 60 * 60 * 1000 }?.forEach { it.delete() }
        val file = java.io.File.createTempFile("Orqen-chat-", ".txt", temp)
        file.writeText(transcript, Charsets.UTF_8)
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        clipData = android.content.ClipData.newRawUri("Orqen chat", uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(android.content.Intent.createChooser(intent, AppStrings.get(context, R.string.overflow_export_chat)))
}
