package com.orqen.harness.ui

import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.Cloud
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orqen.harness.BuildConfig
import com.orqen.harness.data.ApiKeyInfo
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.DEEPSEEK_HARNESS_PROVIDERS
import com.orqen.harness.model.DSH_PROTOCOL_PROVIDERS
import com.orqen.harness.model.DevStack
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.providersForAgent
import com.orqen.harness.network.ConnectionValidation
import com.orqen.harness.network.DiscoveredModel
import com.orqen.harness.network.ModelDiscoveryResult
import androidx.compose.material.icons.filled.Language
import androidx.compose.ui.res.stringResource
import com.orqen.harness.R
import com.orqen.harness.runtime.AntigravityAuthStatus
import com.orqen.harness.ui.theme.AppLanguage
import com.orqen.harness.ui.theme.AppThemeMode
import com.orqen.harness.ui.theme.OrqenEmerald
import kotlinx.coroutines.launch

private enum class SettingsSection(@StringRes val label: Int) {
    INTELLIGENCE(R.string.settings_token_savings),
    CONTEXT(R.string.settings_section_context),
    CODING(R.string.settings_section_coding),
    PROVIDERS(R.string.settings_category_providers),
    TOOLS(R.string.settings_tools),
    RUNTIME(R.string.settings_runtime),
    APPEARANCE(R.string.settings_appearance),
    APP_COLORS(R.string.palette_title),
    LANGUAGE(R.string.settings_language),
    CALL_WAKE(R.string.call_wake_settings_title),
    GITHUB(R.string.settings_category_github),
    BACKUP(R.string.backup_title),
    DIAGNOSTICS(R.string.diagnostics_title),
    UPDATE_CHANNEL(R.string.st_update_channel),
}


private enum class TokenSettingsTab(@StringRes val label: Int) {
    SAVINGS(R.string.settings_token_savings),
    MEMORY(R.string.settings_token_memory),
    USAGE(R.string.settings_token_usage),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: AppUiState,
    onSaveProvider: (ProviderProfile, String) -> Unit,
    onDiscoverModels: suspend (ProviderProfile, String) -> ModelDiscoveryResult,
    onValidateProvider: suspend (ProviderProfile, String, List<DiscoveredModel>) -> ConnectionValidation,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSetLanguage: (String) -> Unit = {},
    onPing: () -> Unit,
    onClearTerminal: () -> Unit,
    getSavedApiKey: (ProviderKind) -> String,
    getSavedApiKeys: (ProviderKind) -> List<ApiKeyInfo>,
    onAddApiKey: (ProviderKind, String, String) -> List<ApiKeyInfo>,
    onActivateApiKey: (ProviderKind, String) -> List<ApiKeyInfo>,
    onRemoveApiKey: (ProviderKind, String) -> List<ApiKeyInfo>,
    onInstallDevStacks: (List<DevStack>) -> Unit = {},
    onRemoveDevStack: (DevStack) -> Unit = {},
    onInstallAgent: (AgentKind) -> Unit = {},
    onCheckAgentUpdates: () -> Unit = {},
    onUpdateAgent: (AgentKind) -> Unit = {},
    onStartAntigravityLogin: () -> Unit = {},
    onCancelAntigravityLogin: () -> Unit = {},
    onSubmitAntigravityCode: (String) -> Unit = {},
    onLogoutAntigravity: () -> Unit = {},
    onRefreshAntigravityModels: () -> Unit = {},
    onSetAntigravityModel: (String) -> Unit = {},
    onSetAntigravityEffort: (String) -> Unit = {},
    initialDebugUpdateManifestUrl: String = "",
    onSetDebugUpdateManifestUrl: (String) -> Unit = {},
    onClearDebugUpdateManifestUrl: () -> Unit = {},
    onRefreshDiagnostics: () -> Unit = {},
    onStopInactiveProcesses: () -> Unit = {},
    onClearRuntimeCache: () -> Unit = {},
    showBackupDot: Boolean = false,
    onBackupOpened: () -> Unit = {},
    onOpenSkills: () -> Unit,
    onOpenMcpServers: () -> Unit,
    intelligenceSnapshot: () -> com.orqen.harness.intelligence.MetricsSnapshot,
    onSetIntelligenceConfig: (com.orqen.harness.intelligence.IntelligenceConfig) -> Unit,
    onResetIntelligenceMetrics: () -> Unit,
    onOpenProviders: () -> Unit,
    onSetTelemetryDisplayConfig: (com.orqen.harness.intelligence.TelemetryDisplayConfig) -> Unit = {},
    onDismissCloudBuildConnectDialog: () -> Unit = {},
    onSetBuildOnly: (Boolean) -> Unit = {},
    onConnectGitHub: () -> Unit = {},
    onConnectGitHubForBuild: () -> Unit = {},
    onDisconnectGitHub: () -> Unit = {},
    onAddGitHubAccount: () -> Unit = {},
    onSwitchGitHubAccount: (String) -> Unit = {},
    onRefreshCloudRepository: () -> Unit = {},
    onManageProjectRepository: (String) -> Unit = {},
    onDismissCloudRepositoryDialog: () -> Unit = {},
    onStartCloudBuild: () -> Unit = {},
    onCancelCloudBuild: () -> Unit = {},
    onOpenCloudRun: (String) -> Unit = {},
    onInstallCloudApk: () -> Unit = {},
    onDownloadCloudApk: () -> Unit = {},
    onPushCloudRepository: () -> Unit = {},
    onOpenCloudRepository: () -> Unit = {},
    onSetAiReplyLanguage: (String) -> Unit = {},
    onSaveContextSettings: (com.orqen.harness.intelligence.ContextSettingsScope, String, com.orqen.harness.intelligence.ContextLimitSettings) -> Unit = { _, _, _ -> },
    onResetContextSettings: (com.orqen.harness.intelligence.ContextSettingsScope, String) -> Unit = { _, _ -> },
    onCompactContext: () -> Unit = {},
    contextScopeKey: (com.orqen.harness.intelligence.ContextSettingsScope) -> String = { "" },
    onSaveResumePrompt: (String) -> Unit = {},
    onSaveChatResumePrompt: (String?) -> Unit = {},
    onResetResumePrompt: (Boolean) -> Unit = { _ -> },
    requestedSection: String? = null,
    requestedSectionId: Int = 0,
) {
    val context = LocalContext.current
    val indexListState = rememberLazyListState()
    var section by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    var tokenTab by rememberSaveable { mutableStateOf(TokenSettingsTab.SAVINGS) }
    var lastRequestId by rememberSaveable { mutableStateOf<Int?>(null) }
    var lastRequestName by rememberSaveable { mutableStateOf<String?>(null) }
    var terminalCleared by remember { mutableStateOf(false) }
    var showReliabilityHelp by rememberSaveable { mutableStateOf(false) }
    var stackPendingRemoval by remember { mutableStateOf<DevStack?>(null) }
    var showCloudLogs by rememberSaveable { mutableStateOf(false) }
    fun chooseSection(target: SettingsSection) { section = target }
    fun goBack() { section = null }
    BackHandler(enabled = section != null, onBack = ::goBack)
    LaunchedEffect(requestedSection, requestedSectionId) {
        if (lastRequestId == requestedSectionId && lastRequestName == requestedSection) return@LaunchedEffect
        lastRequestId = requestedSectionId
        lastRequestName = requestedSection
        // Keep old entry points alive while exposing these tools in a single destination.
        tokenTab = when (requestedSection) {
            "TELEMETRY" -> TokenSettingsTab.USAGE
            "CENTRAL_MEMORY" -> TokenSettingsTab.MEMORY
            "INTELLIGENCE" -> TokenSettingsTab.SAVINGS
            else -> tokenTab
        }
        val target = when (requestedSection) {
            "TELEMETRY", "CENTRAL_MEMORY" -> SettingsSection.INTELLIGENCE
            else -> SettingsSection.entries.firstOrNull { it.name == requestedSection }
        }
        if (target != null) chooseSection(target)
    }
    LaunchedEffect(section) {
        when (section) {
            SettingsSection.BACKUP -> onBackupOpened()
            SettingsSection.DIAGNOSTICS -> onRefreshDiagnostics()
            else -> Unit
        }
    }
    // Scope edited by the Context section; each scope persists separately.
    var contextScope by rememberSaveable {
        mutableStateOf(com.orqen.harness.intelligence.ContextSettingsScope.GLOBAL)
    }
    // Whether the resume prompt editor writes the global or the per-chat value.
    var resumeChatScope by rememberSaveable { mutableStateOf(false) }

    stackPendingRemoval?.let { stack ->
        AlertDialog(
            onDismissRequest = { stackPendingRemoval = null },
            title = { Text(stringResource(R.string.tools_remove_dialog_title, stack.localizedLabel())) },
            text = {
                Text(stringResource(R.string.tools_remove_dialog_desc))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        stackPendingRemoval = null
                        onRemoveDevStack(stack)
                    },
                ) { Text(stringResource(R.string.action_remove), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { stackPendingRemoval = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    val openSection = section
    val titleRes = openSection?.label ?: R.string.settings_title

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        if (openSection != null) {
                            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(stringResource(titleRes), style = MaterialTheme.typography.titleLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    if (openSection != null) IconButton(onClick = ::goBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        key(openSection, tokenTab.takeIf { openSection == SettingsSection.INTELLIGENCE }) {
            val detailListState = rememberLazyListState()
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
                state = if (openSection == null) indexListState else detailListState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                settingsHeading(openSection, R.string.settings_category_ai)
                sectionItem(openSection, SettingsSection.INTELLIGENCE) {
                    SettingsDestination(
                        title = stringResource(R.string.settings_token_savings),
                        subtitle = stringResource(R.string.settings_token_group_summary),
                        icon = Icons.Default.AutoAwesome,
                        showContent = openSection == SettingsSection.INTELLIGENCE,
                        onClick = {
                            tokenTab = TokenSettingsTab.SAVINGS
                            chooseSection(SettingsSection.INTELLIGENCE)
                        },
                    ) {
                        TabRow(selectedTabIndex = tokenTab.ordinal) {
                            TokenSettingsTab.entries.forEach { candidate ->
                                Tab(
                                    selected = tokenTab == candidate,
                                    onClick = { tokenTab = candidate },
                                    text = {
                                        Text(
                                            stringResource(candidate.label),
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    },
                                )
                            }
                        }
                        when (tokenTab) {
                            TokenSettingsTab.SAVINGS, TokenSettingsTab.USAGE -> TokenSavingsContent(
                                config = state.intelligenceConfig,
                                snapshotProvider = intelligenceSnapshot,
                                onSetConfig = onSetIntelligenceConfig,
                                onReset = onResetIntelligenceMetrics,
                                showUsage = tokenTab == TokenSettingsTab.USAGE,
                            )
                            TokenSettingsTab.MEMORY -> CentralMemorySettings()
                        }
                        if (tokenTab == TokenSettingsTab.SAVINGS) {
                            var diagnosticsExpanded by rememberSaveable { mutableStateOf(false) }
                            OutlinedButton(
                                onClick = { diagnosticsExpanded = !diagnosticsExpanded },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    if (diagnosticsExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(
                                    if (diagnosticsExpanded) R.string.settings_savings_hide_diagnostics
                                    else R.string.settings_savings_show_diagnostics,
                                ))
                            }
                            if (diagnosticsExpanded) RuntimeDiagnosticsSection(state)
                        }
                        if (tokenTab == TokenSettingsTab.USAGE) {
                            HorizontalDivider()
                            Text(
                                stringResource(R.string.settings_usage_display_section),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            TelemetryDisplaySettingsContent(
                                config = state.telemetryDisplayConfig,
                                onUpdate = onSetTelemetryDisplayConfig,
                            )
                        }
                    }
                }
                sectionItem(openSection, SettingsSection.CONTEXT) {
                    SettingsDestination(
                        title = stringResource(R.string.settings_section_context),
                        subtitle = formatTokenCount(state.effectiveContext.effectiveWindowTokens) + " · " +
                            state.effectiveContext.sourceScope.name.lowercase(),
                        icon = Icons.Default.Memory,
                        showContent = openSection == SettingsSection.CONTEXT,
                        onClick = { chooseSection(SettingsSection.CONTEXT) },
                    ) {
                        ContextSettingsPanel(
                            current = state.contextSettings.forScope(contextScope, contextScopeKey(contextScope)),
                            scope = contextScope,
                            effective = state.effectiveContext,
                            telemetry = null,
                            onScopeChange = { contextScope = it },
                            onSave = { settings ->
                                onSaveContextSettings(contextScope, contextScopeKey(contextScope), settings)
                            },
                            onReset = { onResetContextSettings(contextScope, contextScopeKey(contextScope)) },
                            onCompact = onCompactContext,
                        )
                    }
                }
                sectionItem(openSection, SettingsSection.CODING) {
                    SettingsDestination(
                        title = stringResource(R.string.settings_section_coding),
                        subtitle = stringResource(R.string.settings_coding_summary),
                        icon = Icons.Default.Code,
                        showContent = openSection == SettingsSection.CODING,
                        onClick = { chooseSection(SettingsSection.CODING) },
                    ) {
                        SettingsExplanation(
                            title = stringResource(R.string.settings_coding_how_header),
                            paragraphs = listOf(
                                stringResource(R.string.ai_behavior_plan_then_edit),
                                stringResource(R.string.ai_behavior_finish_evidence),
                                stringResource(R.string.ai_behavior_continuity),
                                stringResource(R.string.ai_behavior_when_stalled),
                                stringResource(R.string.settings_coding_sensitive_actions),
                            ),
                        )
                        HorizontalDivider()
                        ResumePromptPanel(
                            current = state.resumePrompt,
                            isCustom = state.resumePromptIsCustom,
                            chatOverride = resumeChatScope && state.activeProject != null && state.activeChatId != null,
                            canEditChatOverride = state.activeProject != null && state.activeChatId != null,
                            onChatScopeChange = { resumeChatScope = it },
                            onSaveGlobal = onSaveResumePrompt,
                            onSaveChat = onSaveChatResumePrompt,
                            onReset = {
                                onResetResumePrompt(resumeChatScope && state.activeProject != null && state.activeChatId != null)
                            },
                        )
                    }
                }

                settingsHeading(openSection, R.string.settings_group_connections)
                sectionItem(openSection, SettingsSection.PROVIDERS) {
                    SettingsDestination(
                        title = stringResource(R.string.settings_category_providers),
                        subtitle = stringResource(R.string.settings_index_providers),
                        icon = Icons.Default.SmartToy,
                        showContent = openSection == SettingsSection.PROVIDERS,
                        onClick = { chooseSection(SettingsSection.PROVIDERS) },
                    ) {
                        ProviderOverviewCard(state)
                        OutlinedButton(onClick = onOpenProviders, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.settings_manage_providers))
                        }
                    }
                }


                sectionItem(openSection, SettingsSection.GITHUB) {
                    SettingsDestination(
                        title = stringResource(R.string.settings_category_github),
                        subtitle = if (state.githubActionsBuildOnly) {
                            stringResource(R.string.cloud_build_only_on)
                        } else {
                            stringResource(R.string.cloud_build_only_off)
                        },
                        icon = Icons.Default.Cloud,
                        showContent = openSection == SettingsSection.GITHUB,
                        onClick = { chooseSection(SettingsSection.GITHUB) },
                    ) {
                        GitHubBuildSettingsSection(
                            state = state,
                            onSetBuildOnly = onSetBuildOnly,
                            onConnectGitHub = onConnectGitHub,
                            onDisconnectGitHub = onDisconnectGitHub,
                            onAddGitHubAccount = onAddGitHubAccount,
                            onSwitchGitHubAccount = onSwitchGitHubAccount,
                            onRefreshRepository = onRefreshCloudRepository,
                            onManageProjectRepository = onManageProjectRepository,
                            onStartBuild = onStartCloudBuild,
                            onCancelBuild = onCancelCloudBuild,
                            onOpenRun = onOpenCloudRun,
                            onInstallApk = onInstallCloudApk,
                            onDownloadApk = onDownloadCloudApk,
                            onOpenLogs = { showCloudLogs = true },
                            onPushRepository = onPushCloudRepository,
                            onOpenRepository = onOpenCloudRepository,
                        )
                    }
                }


                settingsHeading(openSection, R.string.settings_category_development)
                if (openSection == null) item(key = "skills") {
                    SettingsListLink(
                        title = stringResource(R.string.skills_title),
                        subtitle = stringResource(R.string.skills_settings_summary),
                        icon = Icons.Default.Extension,
                        onClick = onOpenSkills,
                    )
                }
                if (openSection == null) item(key = "mcp") {
                    SettingsListLink(
                        title = stringResource(R.string.mcp_title),
                        subtitle = stringResource(R.string.mcp_settings_summary),
                        icon = Icons.Default.Link,
                        onClick = onOpenMcpServers,
                    )
                }
                sectionItem(openSection, SettingsSection.TOOLS) {
                    val installedCount = state.installedDevStacks.count { it != DevStack.WEB }
                    SettingsDestination(
                        title = stringResource(R.string.settings_tools),
                        subtitle = stringResource(R.string.tools_subtitle, installedCount),
                        icon = Icons.Default.Code,
                        showContent = openSection == SettingsSection.TOOLS,
                        onClick = { chooseSection(SettingsSection.TOOLS) },
                    ) {
                        DeveloperToolsPanel(
                            state = state,
                            onInstall = onInstallDevStacks,
                            onRemove = { stackPendingRemoval = it },
                        )
                    }
                }
                sectionItem(openSection, SettingsSection.RUNTIME) {
                    SettingsDestination(
                        title = stringResource(R.string.settings_runtime),
                        subtitle = "Ubuntu 20.04 PRoot · ARM64",
                        icon = Icons.Default.Terminal,
                        showContent = openSection == SettingsSection.RUNTIME,
                        onClick = { chooseSection(SettingsSection.RUNTIME) },
                    ) {
                        RuntimeInfoRow(stringResource(R.string.runtime_architecture), "ARM64 (aarch64)")
                        RuntimeInfoRow(stringResource(R.string.runtime_environment), "Ubuntu 20.04 PRoot")
                        RuntimeInfoRow(
                            stringResource(R.string.runtime_active_agent),
                            state.agentKind.localizedTitle() + if (state.installedAgentVersions.containsKey(state.agentKind)) "" else " · " + stringResource(R.string.st_not_installed),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Text(
                            stringResource(R.string.runtime_installed_agents),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.installedAgentVersions.isEmpty()) {
                            RuntimeInfoRow(stringResource(R.string.st_status), stringResource(R.string.st_no_verified_agent))
                        } else {
                            AgentKind.entries.forEach { agent ->
                                state.installedAgentVersions[agent]?.let { version ->
                                    RuntimeInfoRow(agent.localizedTitle(), "v$version")
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onClearTerminal(); terminalCleared = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.DeleteSweep, null, Modifier.size(17.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(if (terminalCleared) stringResource(R.string.runtime_history_cleared) else stringResource(R.string.runtime_clear_history))
                        }
                        OutlinedButton(
                            onClick = { showReliabilityHelp = !showReliabilityHelp },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.runtime_advanced_reliability))
                        }
                        AnimatedVisibility(showReliabilityHelp) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    stringResource(R.string.st_reliability_help),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = {
                                        runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
                                            .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text(stringResource(R.string.st_open_developer_options)) }
                            }
                        }
                    }
                }

                settingsHeading(openSection, R.string.settings_category_appearance)
                sectionItem(openSection, SettingsSection.APPEARANCE) {
                    SettingsDestination(
                        title = stringResource(R.string.settings_appearance),
                        subtitle = when (state.themeMode) {
                            AppThemeMode.DARK -> stringResource(R.string.theme_dark_subtitle)
                            AppThemeMode.LIGHT -> stringResource(R.string.theme_light_subtitle)
                            AppThemeMode.SYSTEM -> stringResource(R.string.theme_system_subtitle)
                        },
                        icon = Icons.Default.Tune,
                        showContent = openSection == SettingsSection.APPEARANCE,
                        onClick = { chooseSection(SettingsSection.APPEARANCE) },
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ModernThemeChoice(stringResource(R.string.theme_dark), Icons.Default.DarkMode, state.themeMode == AppThemeMode.DARK, { onSetThemeMode(AppThemeMode.DARK) }, Modifier.weight(1f))
                            ModernThemeChoice(stringResource(R.string.theme_light), Icons.Default.LightMode, state.themeMode == AppThemeMode.LIGHT, { onSetThemeMode(AppThemeMode.LIGHT) }, Modifier.weight(1f))
                            ModernThemeChoice(stringResource(R.string.theme_system), Icons.Default.PhoneAndroid, state.themeMode == AppThemeMode.SYSTEM, { onSetThemeMode(AppThemeMode.SYSTEM) }, Modifier.weight(1f))
                        }
                        if (android.os.Build.VERSION.SDK_INT >= 36) {
                            RuntimeChipAppearanceSetting()
                        }
                    }
                }
                sectionItem(openSection, SettingsSection.APP_COLORS) {
                    SettingsDestination(
                        title = stringResource(R.string.palette_title),
                        subtitle = stringResource(R.string.palette_description),
                        icon = Icons.Default.Palette,
                        showContent = openSection == SettingsSection.APP_COLORS,
                        onClick = { chooseSection(SettingsSection.APP_COLORS) },
                    ) {
                        AppearancePaletteSettings()
                    }
                }
                sectionItem(openSection, SettingsSection.LANGUAGE) {
                    // Two panes keep this section short. App language and AI reply language
                    // used to sit in one 16-row column, which meant a lot of scrolling to
                    // reach the AI options at the bottom.
                    var aiPane by rememberSaveable { mutableStateOf(false) }
                    val currentLang = AppLanguage.fromCode(state.languageCode)
                    val appLabel = if (currentLang == AppLanguage.SYSTEM) {
                        stringResource(R.string.language_system_default)
                    } else {
                        "${currentLang.displayName} (${currentLang.nativeName})"
                    }
                    val aiLabel = if (state.aiReplyLanguage.isBlank()) {
                        stringResource(R.string.ai_language_automatic)
                    } else {
                        com.orqen.harness.runtime.AiReplyLanguage.nativeName(state.aiReplyLanguage)
                            ?: state.aiReplyLanguage
                    }
                    val aiTabLabel = stringResource(R.string.settings_language_tab_ai)
                    SettingsDestination(
                        title = stringResource(R.string.settings_language),
                        subtitle = "$appLabel · $aiTabLabel: $aiLabel",
                        icon = Icons.Default.Language,
                        showContent = openSection == SettingsSection.LANGUAGE,
                        onClick = { chooseSection(SettingsSection.LANGUAGE) },
                    ) {
                        LanguagePaneSelector(
                            aiSelected = aiPane,
                            onSelect = { aiPane = it },
                        )
                        if (aiPane) {
                            Text(
                                text = stringResource(R.string.settings_ai_language_description),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                // Automatic keeps the historical behaviour: the model chooses.
                                val aiAutomatic = state.aiReplyLanguage.isBlank()
                                AiReplyLanguageRow(
                                    title = stringResource(R.string.ai_language_automatic),
                                    subtitle = stringResource(R.string.ai_language_automatic_description),
                                    selected = aiAutomatic,
                                    onClick = { onSetAiReplyLanguage("") },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                com.orqen.harness.runtime.AiReplyLanguage.choices.forEachIndexed { index, code ->
                                    val selected = !aiAutomatic && state.aiReplyLanguage.equals(code, ignoreCase = true)
                                    AiReplyLanguageRow(
                                        title = com.orqen.harness.runtime.AiReplyLanguage.nativeName(code) ?: code,
                                        subtitle = com.orqen.harness.runtime.AiReplyLanguage.languageName(code) ?: code,
                                        selected = selected,
                                        onClick = { onSetAiReplyLanguage(code) },
                                    )
                                    if (index != com.orqen.harness.runtime.AiReplyLanguage.choices.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.settings_app_language_description),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                AppLanguage.entries.forEachIndexed { index, lang ->
                                    val isSelected = (state.languageCode == lang.code) ||
                                        (state.languageCode.isBlank() && lang == AppLanguage.SYSTEM)
                                    AiReplyLanguageRow(
                                        title = if (lang == AppLanguage.SYSTEM) {
                                            stringResource(R.string.language_system_default)
                                        } else {
                                            lang.nativeName
                                        },
                                        subtitle = if (lang == AppLanguage.SYSTEM) null else lang.displayName,
                                        selected = isSelected,
                                        onClick = { onSetLanguage(lang.code) },
                                    )
                                    if (index != AppLanguage.entries.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    }
                                }
                            }
                        }
                    }
                }

                sectionItem(openSection, SettingsSection.CALL_WAKE) {
                    SettingsDestination(
                        title = stringResource(R.string.call_wake_settings_title),
                        subtitle = stringResource(R.string.call_wake_settings_subtitle),
                        icon = Icons.Default.Mic,
                        showContent = openSection == SettingsSection.CALL_WAKE,
                        onClick = { chooseSection(SettingsSection.CALL_WAKE) },
                    ) { CallWakePhraseSettings() }
                }

                settingsHeading(openSection, R.string.settings_category_data)
                sectionItem(openSection, SettingsSection.BACKUP) {
                    SettingsDestination(
                        title = stringResource(R.string.backup_title),
                        subtitle = stringResource(R.string.backup_subtitle),
                        icon = Icons.Default.Backup,
                        showContent = openSection == SettingsSection.BACKUP,
                        onClick = { chooseSection(SettingsSection.BACKUP) },
                        showDot = showBackupDot,
                    ) {
                        BackupRestoreSection(
                            busy = state.isRunning || state.projectTerminalRunning || state.androidBuildRunning ||
                                state.projectExportRunning || state.agentInstalling != null || state.devStackInstalling != null,
                        )
                    }
                }
                sectionItem(openSection, SettingsSection.DIAGNOSTICS) {
                    SettingsDestination(
                        title = stringResource(R.string.diagnostics_title),
                        subtitle = stringResource(R.string.diagnostics_subtitle),
                        icon = Icons.Default.Memory,
                        showContent = openSection == SettingsSection.DIAGNOSTICS,
                        onClick = { chooseSection(SettingsSection.DIAGNOSTICS) },
                    ) {
                        DeveloperDiagnosticsContent(
                            state = state,
                            onRefresh = onRefreshDiagnostics,
                            onStopInactiveProcesses = onStopInactiveProcesses,
                            onClearRuntimeCache = onClearRuntimeCache,
                        )
                    }
                }
                if (BuildConfig.DEBUG) {
                    sectionItem(openSection, SettingsSection.UPDATE_CHANNEL) {
                        SettingsDestination(
                            title = stringResource(R.string.st_update_channel),
                            subtitle = stringResource(
                                if (initialDebugUpdateManifestUrl.isNotBlank()) R.string.st_update_channel_overridden
                                else R.string.st_update_channel_default,
                            ),
                            icon = Icons.Default.Tune,
                            showContent = openSection == SettingsSection.UPDATE_CHANNEL,
                            onClick = { chooseSection(SettingsSection.UPDATE_CHANNEL) },
                        ) {
                            DebugUpdateChannelSection(
                                initialUrl = initialDebugUpdateManifestUrl,
                                onSave = onSetDebugUpdateManifestUrl,
                                onClear = onClearDebugUpdateManifestUrl,
                            )
                        }
                    }
                }
                if (openSection == null) item(key = "about") {
                    Surface(
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Settings, null, Modifier.size(20.dp), tint = OrqenEmerald)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Orqen", fontWeight = FontWeight.SemiBold)
                                Text(stringResource(R.string.settings_app_desc), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(BuildConfig.VERSION_NAME, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_POLICY_URL)),
                                    )
                                }
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Default.PrivacyTip,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_privacy), fontWeight = FontWeight.Medium)
                            Text(
                                stringResource(R.string.settings_privacy_desc),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = stringResource(R.string.settings_privacy),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }

    if (state.cloudBuildConnectDialogVisible) {
        CloudBuildConnectDialog(
            onConnect = onConnectGitHubForBuild,
            onDismiss = onDismissCloudBuildConnectDialog,
        )
    }
    if (showCloudLogs) {
        state.cloudBuild?.let { record ->
            CloudBuildLogDialog(record = record, onDismiss = { showCloudLogs = false })
        }
    }
}


private fun LazyListScope.settingsHeading(open: SettingsSection?, @StringRes label: Int) {
    if (open == null) item(key = "heading_$label") {
        Text(
            stringResource(label),
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 16.dp, bottom = 4.dp)
                .semantics { heading() },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun LazyListScope.sectionItem(
    open: SettingsSection?,
    target: SettingsSection,
    content: @Composable () -> Unit,
) {
    if (open == null || open == target) {
        item(key = target.name) { content() }
    }
}

@Composable
private fun SettingsExplanation(title: String, paragraphs: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        paragraphs.forEach { paragraph ->
            Text(
                paragraph,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProviderOverviewCard(state: AppUiState) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SmartToy, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_provider_active), fontWeight = FontWeight.SemiBold)
                    Text(
                        if (state.agentKind == AgentKind.ANTIGRAVITY) {
                            "${state.agentKind.localizedTitle()} · ${state.antigravityModel}"
                        } else {
                            "${state.provider.kind.localizedTitle()} · ${state.provider.model}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (state.agentKind != AgentKind.ANTIGRAVITY) Row(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.settings_provider_key), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    state.activeApiKeyName ?: stringResource(R.string.settings_provider_none),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun DeveloperDiagnosticsContent(
    state: AppUiState,
    onRefresh: () -> Unit,
    onStopInactiveProcesses: () -> Unit,
    onClearRuntimeCache: () -> Unit,
) {
    val diagnostics = state.diagnostics
    val busy = state.isRunning || state.projectTerminalRunning || state.androidBuildRunning
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onRefresh, enabled = !diagnostics.loading) {
            if (diagnostics.loading) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.Refresh, null, Modifier.size(17.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.diagnostics_refresh))
        }
    }
    DiagnosticsCard(stringResource(R.string.diagnostics_memory)) {
        RuntimeInfoRow(stringResource(R.string.diagnostics_app_memory), formatDiagnosticBytes(diagnostics.appPssBytes))
        RuntimeInfoRow(
            stringResource(R.string.diagnostics_java_heap),
            "${formatDiagnosticBytes(diagnostics.javaHeapBytes)} / ${formatDiagnosticBytes(diagnostics.javaHeapMaxBytes)}",
        )
    }
    DiagnosticsCard(stringResource(R.string.diagnostics_processes)) {
        Text(
            if (diagnostics.activeProcesses.isEmpty()) stringResource(R.string.diagnostics_no_processes)
            else diagnostics.activeProcesses.joinToString(" · "),
            fontSize = 13.sp,
            color = if (diagnostics.activeProcesses.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onStopInactiveProcesses, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.diagnostics_stop_inactive))
        }
    }
    DiagnosticsCard(stringResource(R.string.diagnostics_buffers)) {
        RuntimeInfoRow(stringResource(R.string.diagnostics_messages), diagnostics.messageCount.toString())
        RuntimeInfoRow(stringResource(R.string.diagnostics_live_activity), diagnostics.liveActivityCount.toString())
        RuntimeInfoRow(stringResource(R.string.diagnostics_terminal_buffer), formatDiagnosticBytes(diagnostics.terminalBufferBytes))
        RuntimeInfoRow(stringResource(R.string.diagnostics_build_log), formatDiagnosticBytes(diagnostics.buildLogBytes))
        RuntimeInfoRow(stringResource(R.string.diagnostics_logcat_lines), diagnostics.logcatLines.toString())
        RuntimeInfoRow(stringResource(R.string.diagnostics_file_entries), diagnostics.fileEntries.toString())
    }
    DiagnosticsCard(stringResource(R.string.diagnostics_runtime_cache)) {
        RuntimeInfoRow(stringResource(R.string.diagnostics_cached_output), formatDiagnosticBytes(diagnostics.runtimeCacheBytes))
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onClearRuntimeCache,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.DeleteSweep, null, Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
            Text(stringResource(R.string.diagnostics_clear_cache))
        }
        if (busy) {
            Text(
                stringResource(R.string.diagnostics_cache_disabled),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    DiagnosticsCard(stringResource(R.string.diagnostics_recent_exit)) {
        Text(
            diagnostics.recentExit ?: stringResource(R.string.diagnostics_no_recent_exit),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // Runtime Diagnostics lives here so a stuck run can be diagnosed from the same screen:
    // measured stage timings, prompt size, MCP cost, first-response latency and a real
    // "Test runtime" prompt that only passes when a response actually came back.
    RuntimeDiagnosticsSection(state)
}

@Composable
private fun DiagnosticsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

private fun formatDiagnosticBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024L -> "%.1f KB".format(bytes / 1_024.0)
    else -> "$bytes B"
}

@Composable
private fun SettingsDestination(
    title: String,
    subtitle: String,
    icon: ImageVector,
    showContent: Boolean,
    onClick: () -> Unit,
    showDot: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (showContent) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    } else {
        SettingsListLink(title, subtitle, icon, onClick, showDot)
    }
}

@Composable
private fun SettingsListLink(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    showDot: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).background(
                MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp),
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                if (showDot) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.size(7.dp).background(MaterialTheme.colorScheme.error, CircleShape))
                }
            }
            Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AntigravityConnectionSettings(
    state: AppUiState,
    code: String,
    onCode: (String) -> Unit,
    onStartLogin: () -> Unit,
    onSubmitCode: () -> Unit,
    onLogout: () -> Unit,
    onRefreshModels: () -> Unit,
    onSetModel: (String) -> Unit,
    onSetEffort: (String) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val auth = state.antigravityAuth
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.st_official_antigravity_cli), fontWeight = FontWeight.SemiBold)
            Text(
                auth.message ?: if (auth.status == AntigravityAuthStatus.SIGNED_IN) {
                    auth.accountEmail?.let { stringResource(R.string.st_connected_as, it) } ?: stringResource(R.string.st_google_account_connected)
                } else stringResource(R.string.st_sign_in_google_flow),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when (auth.status) {
                AntigravityAuthStatus.SIGNED_IN -> OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.st_log_out_antigravity))
                }
                AntigravityAuthStatus.STARTING, AntigravityAuthStatus.COMPLETING -> {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                AntigravityAuthStatus.AWAITING_CODE -> {
                    auth.authorizationUrl?.let { url ->
                        AntigravityOpenBrowserButton(url)
                        OutlinedButton(
                            onClick = { clipboard.setText(AnnotatedString(url)) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(stringResource(R.string.st_copy_google_signin_url)) }
                    }
                    OutlinedTextField(
                        value = code,
                        onValueChange = onCode,
                        label = { Text(stringResource(R.string.st_one_time_auth_code)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(onClick = onSubmitCode, enabled = code.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.st_complete_signin))
                    }
                }
                AntigravityAuthStatus.SIGNED_OUT, AntigravityAuthStatus.ERROR -> Button(
                    onClick = onStartLogin,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(when {
                            auth.canRecheck -> R.string.agy_recheck_signin
                            auth.status == AntigravityAuthStatus.ERROR -> R.string.st_reconnect_google
                            else -> R.string.agent_google_signin
                        })) }
            }
        }
    }

    if (auth.status == AntigravityAuthStatus.SIGNED_IN) {
        state.antigravityModelsError?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Text(stringResource(R.string.st_model), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = state.antigravityModel,
            onValueChange = onSetModel,
            label = { Text(stringResource(R.string.st_antigravity_model_id)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = onRefreshModels,
            enabled = !state.antigravityModelsLoading,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (state.antigravityModelsLoading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text(stringResource(R.string.provider_refresh_models))
        }
        state.antigravityModels.forEach { model ->
            Row(
                Modifier.fillMaxWidth().clickable { onSetModel(model) }.padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(model, Modifier.weight(1f), fontSize = 12.sp)
                SelectionDot(state.antigravityModel == model)
            }
        }
        Text(stringResource(R.string.st_reasoning_effort), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("low", "medium", "high").forEach { effort ->
                OutlinedButton(onClick = { onSetEffort(effort) }, modifier = Modifier.weight(1f)) {
                    Text(
                        when (effort) {
                            "low" -> stringResource(R.string.st_effort_low)
                            "medium" -> stringResource(R.string.st_effort_medium)
                            "high" -> stringResource(R.string.st_effort_high)
                            else -> effort
                        },
                    )
                }
            }
        }
    }

    Surface(color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f), shape = RoundedCornerShape(12.dp)) {
        Text(
            stringResource(R.string.st_antigravity_approval_warning),
            Modifier.fillMaxWidth().padding(12.dp),
            color = MaterialTheme.colorScheme.onErrorContainer,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun ConnectionSettings(
    state: AppUiState,
    selectedKind: ProviderKind,
    baseUrl: String,
    model: String,
    dshApi: String,
    apiKey: String,
    models: List<DiscoveredModel>,
    isDiscovering: Boolean,
    isValidating: Boolean,
    status: String?,
    statusOk: Boolean,
    savedKeys: List<ApiKeyInfo>,
    newKeyName: String,
    newApiKey: String,
    newKeyVisible: Boolean,
    onPing: () -> Unit,
    onProvider: (ProviderKind) -> Unit,
    onBaseUrl: (String) -> Unit,
    onModel: (String) -> Unit,
    onDshApi: (String) -> Unit,
    onNewKeyName: (String) -> Unit,
    onNewApiKey: (String) -> Unit,
    onToggleNewKey: () -> Unit,
    onAddKey: () -> Unit,
    onActivateKey: (String) -> Unit,
    onRemoveKey: (String) -> Unit,
    onModels: () -> Unit,
    onValidate: () -> Unit,
) {
    val visibleKinds = remember(state.agentKind) { providersForAgent(state.agentKind) }
    var providerExpanded by rememberSaveable { mutableStateOf(false) }
    var addKeyExpanded by rememberSaveable(savedKeys.isEmpty()) { mutableStateOf(savedKeys.isEmpty()) }
    Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(
                when (state.apiPingStatus) {
                    ApiPingStatus.OK -> Color(0xFF58C9A3)
                    ApiPingStatus.FAILED -> MaterialTheme.colorScheme.error
                    ApiPingStatus.PINGING -> OrqenEmerald
                    ApiPingStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
                }, CircleShape,
            ))
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.provider_active_connection), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(state.provider.model.ifBlank { stringResource(R.string.st_not_configured) }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                state.activeApiKeyName?.let { name ->
                    Text(stringResource(R.string.st_key_label, name), fontSize = 11.sp, color = OrqenEmerald, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                state.apiPingMessage?.let {
                    Text(it, fontSize = 11.sp, color = if (state.apiPingStatus == ApiPingStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            OutlinedButton(onClick = onPing, enabled = state.apiPingStatus != ApiPingStatus.PINGING, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                Text(if (state.apiPingStatus == ApiPingStatus.PINGING) stringResource(R.string.provider_testing) else stringResource(R.string.action_test))
            }
        }
    }

    Text(stringResource(R.string.provider_label), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Surface(
        modifier = Modifier.fillMaxWidth().clickable { providerExpanded = !providerExpanded },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, if (providerExpanded) OrqenEmerald else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(selectedKind.localizedTitle(), fontWeight = FontWeight.SemiBold)
                Text(selectedKind.localizedSubtitle(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Icon(if (providerExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, stringResource(R.string.st_choose_provider))
        }
    }
    AnimatedVisibility(providerExpanded) {
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)) {
            Column {
                visibleKinds.forEachIndexed { index, kind ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        onProvider(kind)
                        providerExpanded = false
                    }.padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(kind.localizedTitle(), fontWeight = FontWeight.Medium)
                        Text(kind.localizedSubtitle(), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    SelectionDot(selectedKind == kind)
                }
                if (index != visibleKinds.lastIndex) HorizontalDivider(Modifier.padding(start = 13.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            }
            }
        }
    }

    if (selectedKind.fixedBaseUrl) {
        Text(
            selectedKind.defaultBaseUrl,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    } else {
        OutlinedTextField(baseUrl, onBaseUrl, label = { Text(stringResource(R.string.provider_base_url)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
    if (state.agentKind == AgentKind.DEEPSEEK_HARNESS && selectedKind in DSH_PROTOCOL_PROVIDERS) {
        Text(stringResource(R.string.provider_gateway_protocol), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)) {
            Column {
                listOf("anthropic-messages", "openai-completions", "openai-responses").forEach { option ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onDshApi(option) }.padding(horizontal = 13.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(option, Modifier.weight(1f), fontSize = 13.sp)
                        SelectionDot(dshApi == option)
                    }
                }
            }
        }
    }
    Text(stringResource(R.string.st_model), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(model, onModel, label = { Text(stringResource(R.string.provider_model_id)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
    OutlinedButton(onClick = onModels, enabled = baseUrl.isNotBlank() && apiKey.isNotBlank() && !isDiscovering, modifier = Modifier.fillMaxWidth().height(50.dp)) {
        if (isDiscovering) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        else Icon(if (models.isEmpty()) Icons.Default.Search else Icons.Default.KeyboardArrowDown, null, Modifier.size(18.dp))
        Spacer(Modifier.width(7.dp))
        Text(if (models.isEmpty()) stringResource(R.string.provider_find_models) else stringResource(R.string.provider_available_models_count, models.size))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.provider_api_keys), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.st_saved_keys_failover, savedKeys.size), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedButton(onClick = { addKeyExpanded = !addKeyExpanded }) {
            Text(if (addKeyExpanded) stringResource(R.string.action_cancel) else stringResource(R.string.provider_add_key))
        }
    }
    if (savedKeys.isNotEmpty()) {
        Text(stringResource(R.string.st_saved_api_keys), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)) {
            Column {
                savedKeys.forEachIndexed { index, key ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onActivateKey(key.id) }.padding(start = 13.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(key.name, fontWeight = FontWeight.Medium)
                            Text(
                                if (key.isActive) stringResource(R.string.st_active_now_switch) else stringResource(R.string.st_tap_to_make_active),
                                fontSize = 11.sp,
                                color = if (key.isActive) OrqenEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        SelectionDot(key.isActive)
                        IconButton(onClick = { onRemoveKey(key.id) }) {
                            Icon(Icons.Default.DeleteSweep, stringResource(R.string.st_remove_named, key.name), Modifier.size(18.dp))
                        }
                    }
                    if (index != savedKeys.lastIndex) HorizontalDivider(Modifier.padding(start = 13.dp))
                }
            }
        }
    }
    AnimatedVisibility(addKeyExpanded) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                newKeyName,
                onNewKeyName,
                label = { Text(stringResource(R.string.provider_key_name)) },
                placeholder = { Text(stringResource(R.string.st_key_name_placeholder)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                newApiKey,
                onNewApiKey,
                label = { Text(stringResource(R.string.provider_api_key)) },
                singleLine = true,
                visualTransformation = if (newKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = onToggleNewKey) {
                        Icon(if (newKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility, stringResource(R.string.st_show_hide_new_key))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    onAddKey()
                    addKeyExpanded = false
                },
                enabled = newKeyName.isNotBlank() && newApiKey.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Text(stringResource(R.string.st_save_api_key))
            }
        }
    }
    if (status != null) {
        Text(status, fontSize = 12.sp, color = if (statusOk) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
    }
    Button(
        onClick = onValidate,
        enabled = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank() && !isDiscovering && !isValidating,
        modifier = Modifier.fillMaxWidth().height(52.dp),
    ) {
        if (isValidating) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(if (isValidating) stringResource(R.string.st_checking_connection_plain) else stringResource(R.string.st_test_connection_and_save))
    }
}

@Composable
private fun AiReplyLanguageRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 14.sp,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SelectionDot(selected)
    }
}

@Composable
private fun LanguagePaneSelector(aiSelected: Boolean, onSelect: (Boolean) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            LanguagePaneTab(
                title = stringResource(R.string.settings_language_tab_app),
                selected = !aiSelected,
                onClick = { onSelect(false) },
                modifier = Modifier.weight(1f),
            )
            LanguagePaneTab(
                title = stringResource(R.string.settings_language_tab_ai),
                selected = aiSelected,
                onClick = { onSelect(true) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LanguagePaneTab(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, OrqenEmerald.copy(alpha = 0.55f)) else null,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) OrqenEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SelectionDot(selected: Boolean) {
    Box(
        Modifier.size(20.dp).border(if (selected) 2.dp else 1.dp, if (selected) OrqenEmerald else MaterialTheme.colorScheme.outline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(9.dp).background(OrqenEmerald, CircleShape))
    }
}

private fun levelLabel(level: com.orqen.harness.intelligence.OutputLevel): Int = when (level) {
    com.orqen.harness.intelligence.OutputLevel.COMPACT -> R.string.intelligence_compact
    com.orqen.harness.intelligence.OutputLevel.BALANCED -> R.string.intelligence_balanced
    com.orqen.harness.intelligence.OutputLevel.FULL -> R.string.intelligence_full
}

@Composable
private fun ModernThemeChoice(title: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) OrqenEmerald.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) OrqenEmerald else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(vertical = 13.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, title, Modifier.size(20.dp), tint = if (selected) OrqenEmerald else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(5.dp))
            Text(title, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}

@Composable
private fun RuntimeInfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        Text(value, fontWeight = FontWeight.Medium, fontSize = 13.sp)
    }
}

@Composable
private fun DebugUpdateChannelSection(
    initialUrl: String,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
) {
    var url by rememberSaveable(initialUrl) { mutableStateOf(initialUrl) }
    val isOverridden = initialUrl.isNotBlank()
    Column {
        Text(
            stringResource(R.string.st_update_channel_help),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text(stringResource(R.string.st_manifest_url)) },
            placeholder = { Text("https://your-tunnel.example/orqen-update.json") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { onSave(url) },
                enabled = url.startsWith("https://"),
                modifier = Modifier.weight(1f),
            ) {
                Text(if (isOverridden) stringResource(R.string.st_replace) else stringResource(R.string.st_use_and_check))
            }
            OutlinedButton(
                onClick = onClear,
                enabled = isOverridden,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.st_reset))
            }
        }
        if (isOverridden) {
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.st_current_url, initialUrl),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
