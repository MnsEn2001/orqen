package com.orqen.harness.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import android.content.Context
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orqen.harness.R
import com.orqen.harness.cloud.ApkIconAppearance
import com.orqen.harness.cloud.ApkIconColor
import com.orqen.harness.cloud.ApkIconMotion
import com.orqen.harness.cloud.ApkIdentity
import com.orqen.harness.cloud.CloudRunTimeline
import com.orqen.harness.cloud.CloudRunTimelineTarget
import com.orqen.harness.cloud.CloudStepLogTarget
import com.orqen.harness.cloud.CloudBuildRecord
import com.orqen.harness.cloud.CloudBuildStatus
import com.orqen.harness.cloud.LocalBuildPhase
import com.orqen.harness.cloud.GitHubWorkflowAccess
import com.orqen.harness.cloud.ProjectRepository
import com.orqen.harness.cloud.TaskLifecycle
import com.orqen.harness.cloud.TaskLifecycleSignals
import com.orqen.harness.cloud.TaskLifecycleSnapshot
import com.orqen.harness.cloud.TaskLifecycleState
import com.orqen.harness.cloud.TopBarApkPopupContent
import com.orqen.harness.cloud.isWorkflowPermissionBlocked
import com.orqen.harness.cloud.BuildLogParser
import com.orqen.harness.cloud.SigningFailureDiagnosis
import com.orqen.harness.cloud.UnrecoverableBuildReason
import com.orqen.harness.cloud.apkIdentityMatches
import com.orqen.harness.cloud.resolveTopBarApkPopupContent
import com.orqen.harness.runtime.AndroidAppInstaller
import com.orqen.harness.runtime.AndroidBuildPhase
import com.orqen.harness.runtime.AndroidBuildStage
import com.orqen.harness.ui.theme.OrqenEmerald
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun cloudStatusLabel(status: CloudBuildStatus): Int = when (status) {
    CloudBuildStatus.IDLE -> R.string.cloud_status_idle
    CloudBuildStatus.PREPARING_REPOSITORY -> R.string.cloud_status_preparing_repository
    CloudBuildStatus.PUSHING_CHANGES -> R.string.cloud_status_pushing_changes
    CloudBuildStatus.WAITING_FOR_ACTIONS -> R.string.cloud_status_waiting_for_actions
    CloudBuildStatus.BUILDING_APK -> R.string.cloud_status_building_apk
    CloudBuildStatus.RUNNING_TESTS -> R.string.cloud_status_running_tests
    CloudBuildStatus.DOWNLOADING_APK -> R.string.cloud_status_downloading_apk
    CloudBuildStatus.SUCCEEDED -> R.string.cloud_status_succeeded
    CloudBuildStatus.FAILED -> R.string.cloud_status_failed
    CloudBuildStatus.ANALYZING_ERROR -> R.string.cloud_status_analyzing_error
    CloudBuildStatus.AI_FIXING -> R.string.cloud_status_ai_fixing
    CloudBuildStatus.BLOCKED -> R.string.cloud_status_blocked
}

/**
 * Status line for the popup header, derived from the central lifecycle so the header never says
 * "idle" while the agent is writing code or the summary is still being produced.
 */
private fun lifecycleStatusLabelRes(state: TaskLifecycleState, cloudStatus: CloudBuildStatus): Int = when (state) {
    TaskLifecycleState.THINKING -> R.string.cloud_lifecycle_thinking
    TaskLifecycleState.CODING -> R.string.cloud_lifecycle_coding
    TaskLifecycleState.SUMMARIZING -> R.string.cloud_lifecycle_summarizing
    TaskLifecycleState.IDLE -> R.string.cloud_status_idle
    TaskLifecycleState.COMPLETED -> R.string.cloud_status_succeeded
    else -> cloudStatusLabel(cloudStatus)
}

/**
 * Status text in the language picked in the app. The record carries a stable key
 * and its arguments, so a build that finished in one language is re-rendered
 * correctly when the user switches language (or after a restart).
 */
@Composable
private fun cloudRecordMessage(record: CloudBuildRecord): String? {
    if (record.isWorkflowPermissionBlocked) return stringResource(R.string.cloud_workflow_permission)
    if (record.status == CloudBuildStatus.BLOCKED || record.status == CloudBuildStatus.FAILED) {
        val diagnosis = BuildLogParser.signingFailureDiagnosis(record.logTail)
            ?: BuildLogParser.signingFailureDiagnosis(record.lastError.orEmpty())
            ?: BuildLogParser.signingFailureDiagnosis(record.message.orEmpty())
            ?: SigningFailureDiagnosis.UNKNOWN.takeIf {
                record.blockedReason == UnrecoverableBuildReason.SIGNING_IDENTITY
            }
        if (diagnosis != null) return stringResource(when (diagnosis) {
            SigningFailureDiagnosis.IDENTITY_VARIABLES -> R.string.cloud_signing_identity_variables
            SigningFailureDiagnosis.KEY_SECRETS -> R.string.cloud_signing_key_secrets
            SigningFailureDiagnosis.KEY_FORMAT_OR_CREDENTIALS -> R.string.cloud_signing_bad_key
            SigningFailureDiagnosis.CERTIFICATE_MISMATCH -> R.string.cloud_signing_certificate_mismatch
            SigningFailureDiagnosis.PACKAGE_MISMATCH -> R.string.cloud_signing_package_mismatch
            SigningFailureDiagnosis.VERSION_CODE -> R.string.cloud_signing_version_code
            SigningFailureDiagnosis.UNKNOWN -> R.string.cloud_unrecoverable_signing_identity
        })
        return record.lastError?.takeIf(String::isNotBlank) ?: record.message
    }
    val key = record.messageKey ?: return record.message
    return stringResource(key.stringRes, *record.messageArgs.toTypedArray())
}

@Composable
private fun CloudStatusDot(status: CloudBuildStatus) {
    val color = when (status) {
        CloudBuildStatus.SUCCEEDED -> OrqenEmerald
        CloudBuildStatus.FAILED, CloudBuildStatus.BLOCKED -> MaterialTheme.colorScheme.error
        CloudBuildStatus.ANALYZING_ERROR, CloudBuildStatus.AI_FIXING -> MaterialTheme.colorScheme.tertiary
        CloudBuildStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }
    Box(Modifier.size(9.dp).background(color, CircleShape))
}

@Composable
private fun CloudSectionCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

/**
 * Content of the Settings → GitHub Actions Build Only section:
 * account connection, the global build-only toggle, and usage instructions.
 * Per-project builds are triggered automatically by the AI inside each project.
 */
@Composable
private fun OrqenGitHubProfile() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Image(painterResource(R.drawable.orqen_github_profile), contentDescription = null, modifier = Modifier.size(32.dp))
        Text(stringResource(R.string.project_github_orqen_profile), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun GitHubAccountPicker(
    state: AppUiState,
    onAdd: () -> Unit,
    onSwitch: (String) -> Unit,
    iconOnly: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    val available = state.githubAccounts.filterNot {
        state.githubAuthStatus == GitHubAuthStatus.CONNECTED && it.equals(state.githubLogin, ignoreCase = true)
    }
    Box {
        if (iconOnly) {
            val active = state.githubLogin?.takeIf { state.githubAuthStatus == GitHubAuthStatus.CONNECTED }
            IconButton(onClick = { expanded = true }) {
                Icon(
                    painterResource(R.drawable.ic_github_mark),
                    active?.let { stringResource(R.string.projects_account_switch_current, it) }
                        ?: stringResource(R.string.github_manage_accounts),
                    modifier = Modifier.size(22.dp),
                )
            }
        } else {
            OutlinedButton(onClick = { expanded = true }) {
                Text(stringResource(R.string.github_manage_accounts))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) { OrqenGitHubProfile() }
            HorizontalDivider()
            state.githubLogin?.takeIf { state.githubAuthStatus == GitHubAuthStatus.CONNECTED }?.let { login ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(stringResource(R.string.github_account_current, login)) },
                    onClick = {}, enabled = false,
                )
            }
            available.forEach { login ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("@$login") },
                    onClick = { expanded = false; onSwitch(login) },
                )
            }
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(stringResource(R.string.github_add_account)) },
                onClick = { expanded = false; onAdd() },
            )
        }
    }
}

@Composable
fun GitHubBuildSettingsSection(
    state: AppUiState,
    onSetBuildOnly: (Boolean) -> Unit,
    onConnectGitHub: () -> Unit,
    onDisconnectGitHub: () -> Unit,
    onAddGitHubAccount: () -> Unit = {},
    onSwitchGitHubAccount: (String) -> Unit = {},
    onRefreshRepository: () -> Unit = {},
    onManageProjectRepository: (String) -> Unit = {},
    onStartBuild: () -> Unit = {},
    onCancelBuild: () -> Unit = {},
    onOpenRun: (String) -> Unit = {},
    onInstallApk: () -> Unit = {},
    onDownloadApk: () -> Unit = {},
    onOpenLogs: () -> Unit = {},
    onPushRepository: () -> Unit = {},
    onOpenRepository: () -> Unit = {},
) {
    val connected = !state.githubLogin.isNullOrBlank() && state.githubAuthStatus == GitHubAuthStatus.CONNECTED
    val changing = state.githubAuthStatus in setOf(GitHubAuthStatus.STARTING, GitHubAuthStatus.AWAITING_USER)

    CloudSectionCard {
        OrqenGitHubProfile()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Cloud, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (connected) stringResource(R.string.settings_github_connected_as, state.githubLogin.orEmpty())
                    else stringResource(R.string.settings_category_github),
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(when {
                        !connected -> R.string.settings_github_one_connection
                        state.githubWorkflowAccess == GitHubWorkflowAccess.GRANTED -> R.string.settings_github_workflows_granted
                        state.githubWorkflowAccess == GitHubWorkflowAccess.MISSING -> R.string.settings_github_workflows_missing
                        else -> R.string.settings_github_workflows_unknown
                    }),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (changing || state.githubAuthStatus == GitHubAuthStatus.ERROR) {
            state.githubMessage?.let { Text(it, fontSize = 11.sp) }
        }
        if (state.githubAuthStatus == GitHubAuthStatus.AWAITING_USER && !state.githubUserCode.isNullOrBlank()) {
            Text(state.githubUserCode, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
        }
        if (!changing && (!connected || state.githubWorkflowAccess != GitHubWorkflowAccess.GRANTED)) {
            Button(onClick = onConnectGitHub) {
                Text(stringResource(if (connected) R.string.settings_github_authorize_once else R.string.cloud_connect_github))
            }
        }
        if (!changing) {
            GitHubAccountPicker(state, onAddGitHubAccount, onSwitchGitHubAccount)
        }
        if (connected) {
            OutlinedButton(onClick = onDisconnectGitHub) {
                Text(stringResource(R.string.cloud_disconnect_github), fontSize = 11.sp)
            }
        }
    }

    ProjectRepositorySettingsPicker(state, onManageProjectRepository)

    // 2. Global Toggle: Build with GitHub Actions Only
    CloudSectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Build, null, Modifier.size(20.dp), tint = OrqenEmerald)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.cloud_build_only_title), fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.cloud_build_only_desc),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = state.githubActionsBuildOnly,
                onCheckedChange = onSetBuildOnly,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.cloud_build_method), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(
                if (state.githubActionsBuildOnly) stringResource(R.string.cloud_build_method_actions)
                else stringResource(R.string.cloud_build_method_local),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (state.githubActionsBuildOnly) OrqenEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // 3. Description & How-to Guide
    CloudSectionCard {
        Text(
            stringResource(R.string.cloud_guide_title),
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            stringResource(R.string.cloud_guide_step_1),
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.cloud_guide_step_2),
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.cloud_guide_step_3),
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.cloud_guide_step_4),
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The repository picker works separately from the global APK build switch. */
@Composable
private fun ProjectRepositorySettingsPicker(state: AppUiState, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    CloudSectionCard {
        Text(stringResource(R.string.project_repo_settings_title), fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.project_repo_settings_body),
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { expanded = true },
                enabled = state.projects.isNotEmpty() && !state.cloudRepositoryActionRunning) {
                Text(stringResource(R.string.project_repo_settings_choose))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false },
                modifier = Modifier.heightIn(max = 360.dp)) {
                state.projects.sortedByDescending { it.updatedAtMillis }.forEach { project ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = {
                            Column {
                                Text(project.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                state.projectGitHubAccounts[project.id]?.let { login ->
                                    Text("@$login", fontSize = 11.sp)
                                }
                            }
                        },
                        onClick = { expanded = false; onSelect(project.id) },
                    )
                }
            }
        }
    }
}

/**
 * Shows which GitHub repository the open project is linked to.
 *
 * The link is read from the project's own Git remote, so it is shown even when
 * Orqen did not create the repository. Pushing is only offered once the signed-in
 * account has been confirmed to have write access.
 */
@Composable
private fun CloudRepositoryCard(
    repository: ProjectRepository?,
    detected: Boolean,
    canPush: Boolean,
    checking: Boolean,
    pushRunning: Boolean,
    message: String?,
    onRefresh: () -> Unit,
    onCreate: () -> Unit,
    onPush: () -> Unit,
    onOpen: () -> Unit,
) {
    CloudSectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Storage, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.cloud_repository_title), fontWeight = FontWeight.SemiBold)
                Text(
                    repository?.let { stringResource(R.string.cloud_repository_connected, it.fullName) }
                        ?: stringResource(R.string.cloud_repository_none),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (repository != null && detected) {
                    Text(
                        stringResource(R.string.cloud_repository_linked_badge),
                        fontSize = 10.sp,
                        color = OrqenEmerald,
                    )
                }
            }
            if (checking) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                OutlinedButton(onClick = onRefresh) { Text(stringResource(R.string.cloud_refresh), fontSize = 11.sp) }
            }
        }
        if (repository != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.cloud_repository_branch), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(repository.defaultBranch, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.cloud_repository_last_commit), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(repository.lastPushedSha?.take(7) ?: "—", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPush, enabled = canPush && !pushRunning, modifier = Modifier.weight(1f)) {
                    if (pushRunning) {
                        CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(7.dp))
                    } else {
                        Icon(Icons.Default.Cloud, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(7.dp))
                    }
                    Text(stringResource(R.string.cloud_repository_push), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = onOpen) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cloud_repository_open), fontSize = 11.sp)
                }
            }
        } else if (checking) {
            Text(
                stringResource(R.string.cloud_repository_detecting),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            OutlinedButton(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.cloud_create_repository), fontSize = 12.sp)
            }
        }
        message?.takeIf(String::isNotBlank)?.let {
            Text(
                it,
                fontSize = 11.sp,
                color = if (repository != null && !canPush) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Compact live status card used in the project workspace and in settings. */
@Composable
fun CloudBuildStatusCard(
    record: CloudBuildRecord,
    onOpenRun: (String) -> Unit,
    onInstall: () -> Unit,
    onDownload: () -> Unit,
    onOpenLogs: () -> Unit,
) {
    CloudSectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CloudStatusDot(record.status)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(cloudStatusLabel(record.status)), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                cloudRecordMessage(record)?.let {
                    Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            if (record.status.isActive) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            }
        }
        if (record.status.isActive) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (record.status == CloudBuildStatus.SUCCEEDED && record.apkPath != null) {
            CloudApkSummary(record)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onInstall, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.InstallMobile, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cloud_install_apk), fontSize = 12.sp)
                }
                OutlinedButton(onClick = onDownload, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Download, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cloud_download_apk), fontSize = 12.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            record.runHtmlUrl?.takeIf { it.isNotBlank() }?.let { url ->
                TextButton(onClick = { onOpenRun(url) }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.cloud_open_run), fontSize = 11.sp)
                }
            }
            if (record.logTail.isNotBlank() || record.logFile != null) {
                TextButton(onClick = onOpenLogs) {
                    Text(stringResource(R.string.cloud_view_logs), fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun CloudApkSummary(record: CloudBuildRecord) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        record.runNumber?.let { build ->
            Text(stringResource(R.string.cloud_result_build_number, build), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        record.headSha?.let { sha ->
            Text(stringResource(R.string.cloud_result_commit, sha.take(7)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
        }
    }
    record.apkSizeBytes?.let { bytes ->
        Text(
            stringResource(R.string.cloud_result_size, formatCloudBuildBytes(bytes)),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (record.apkSha256 != null) {
        Text(stringResource(R.string.cloud_result_verified), fontSize = 11.sp, color = OrqenEmerald, fontWeight = FontWeight.Medium)
    }
}

/** The dedicated build result card posted into the project chat. */
@Composable
fun CloudBuildChatResultCard(
    record: CloudBuildRecord,
    onInstall: () -> Unit,
    onDownload: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenRun: (String) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = OrqenEmerald.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, OrqenEmerald.copy(alpha = 0.4f)),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, null, Modifier.size(20.dp), tint = OrqenEmerald)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.cloud_result_title), fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                record.runNumber?.let {
                    Text(stringResource(R.string.cloud_result_build_number, it), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                record.headSha?.let {
                    Text(stringResource(R.string.cloud_result_commit, it.take(7)), fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                record.apkSizeBytes?.let {
                    Text(stringResource(R.string.cloud_result_size, formatCloudBuildBytes(it)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val duration = record.finishedAtMillis?.let { finish ->
                    record.startedAtMillis?.let { start -> (finish - start).coerceAtLeast(0L) / 1_000L }
                }
                duration?.let {
                    Text(stringResource(R.string.cloud_result_duration, formatCloudBuildDuration(it)), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (record.apkSha256 != null) {
                Text(stringResource(R.string.cloud_result_verified), fontSize = 10.sp, color = OrqenEmerald)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onInstall, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.InstallMobile, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cloud_install_apk), fontSize = 12.sp)
                }
                OutlinedButton(onClick = onDownload, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Download, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cloud_download_apk), fontSize = 12.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenLogs) { Text(stringResource(R.string.cloud_view_logs), fontSize = 11.sp) }
                record.runHtmlUrl?.takeIf(String::isNotBlank)?.let { url ->
                    TextButton(onClick = { onOpenRun(url) }) { Text(stringResource(R.string.cloud_open_run), fontSize = 11.sp) }
                }
            }
        }
    }
}

/**
 * Shown in chat when an AI turn completed its code edits and is waiting on Cloud Build APK,
 * and the Cloud Build failed. Never claims task completion; gives failure details + Retry button.
 */
@Composable
fun CloudBuildFailedRetryCard(
    failureMessage: String,
    onRetry: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.ErrorOutline, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.cloud_build_failed_title),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 14.sp,
                )
            }
            Text(
                failureMessage,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Button(onClick = onRetry, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(11.dp)) {
                Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.cloud_start_build), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Explains why GitHub must be connected before cloud builds can be enabled. */
@Composable
fun CloudBuildConnectDialog(
    onConnect: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Image(painterResource(R.drawable.orqen_github_profile), contentDescription = null, modifier = Modifier.size(42.dp)) },
        title = { Text(stringResource(R.string.cloud_connect_dialog_title)) },
        text = { Text(stringResource(R.string.cloud_connect_dialog_body)) },
        confirmButton = {
            Button(onClick = onConnect) { Text(stringResource(R.string.cloud_connect_github)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cloud_cancel)) }
        },
    )
}

/** Choose an existing GitHub destination without uploading this project's files. */
@Composable
fun CreateCloudRepositoryDialog(
    suggestedName: String,
    projectName: String? = null,
    busy: Boolean,
    errorMessage: String?,
    githubStatus: GitHubAuthStatus,
    githubLogin: String?,
    githubMessage: String?,
    githubUserCode: String?,
    repositories: List<com.orqen.harness.network.GitHubRepository>,
    repositoriesLoading: Boolean,
    onConnect: () -> Unit,
    onRefresh: () -> Unit,
    onLink: (String) -> Unit,
    onCreate: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
) {
    var name by rememberSaveable(suggestedName) { mutableStateOf(suggestedName) }
    var existing by rememberSaveable { mutableStateOf(true) }
    var target by rememberSaveable { mutableStateOf("") }
    var private by rememberSaveable { mutableStateOf(true) }
    val signedIn = githubStatus == GitHubAuthStatus.CONNECTED && !githubLogin.isNullOrBlank()
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val rows = remember(target, repositories) {
        val query = target.trim().removePrefix("https://github.com/").removeSuffix(".git")
        repositories.filter { it.fullName.contains(query, ignoreCase = true) }.take(60)
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Image(painterResource(R.drawable.orqen_github_profile), contentDescription = null, modifier = Modifier.size(42.dp)) },
        title = { Text(projectName?.let { stringResource(R.string.project_repo_setup_title, it) }
            ?: stringResource(R.string.cloud_existing_title)) },
        text = {
            Column(
                Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VisibilityChoice(stringResource(R.string.cloud_existing_use_existing),
                        existing, !busy, { existing = true }, Modifier.weight(1f))
                    VisibilityChoice(stringResource(R.string.cloud_create_repository),
                        !existing, !busy, { existing = false }, Modifier.weight(1f))
                }
                if (!signedIn) {
                        when (githubStatus) {
                            GitHubAuthStatus.STARTING -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            GitHubAuthStatus.AWAITING_USER -> {
                                Text(stringResource(R.string.ws_github_enter_code), fontSize = 13.sp)
                                githubUserCode?.let { code ->
                                    TextButton(onClick = {
                                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(code))
                                    }) { Text(code, fontWeight = FontWeight.Bold) }
                                }
                            }
                            else -> {
                                Text(githubMessage ?: stringResource(R.string.cloud_existing_need_login), fontSize = 12.sp)
                                OutlinedButton(onClick = onConnect, enabled = !busy) {
                                    Text(stringResource(R.string.ws_github_signin))
                                }
                            }
                        }
                }
                if (existing) {
                    Text(stringResource(R.string.cloud_existing_body), fontSize = 13.sp)
                    if (signedIn) {
                        OutlinedTextField(target, { target = it }, modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.cloud_existing_field)) },
                            singleLine = true, enabled = !busy)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.projects_github_account, githubLogin.orEmpty()),
                                Modifier.weight(1f), fontSize = 12.sp)
                            IconButton(onClick = onRefresh, enabled = !busy && !repositoriesLoading) {
                                if (repositoriesLoading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                else Icon(Icons.Default.Refresh, stringResource(R.string.cloud_refresh))
                            }
                        }
                        if (rows.isNotEmpty()) {
                            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 145.dp)) {
                                items(rows.size) { index ->
                                    val repo = rows[index]
                                    TextButton(onClick = { target = repo.fullName }, enabled = !busy,
                                        modifier = Modifier.fillMaxWidth()) {
                                        Text(repo.fullName, maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(stringResource(if (projectName == null) R.string.cloud_repository_create_body
                        else R.string.project_repo_setup_create_body), fontSize = 13.sp)
                    if (signedIn) Text(stringResource(R.string.projects_github_account, githubLogin.orEmpty()), fontSize = 12.sp)
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.cloud_repository_name)) },
                        singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.cloud_repository_visibility), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VisibilityChoice(stringResource(R.string.cloud_repository_private), private, !busy,
                            { private = true }, Modifier.weight(1f))
                        VisibilityChoice(stringResource(R.string.cloud_repository_public), !private, !busy,
                            { private = false }, Modifier.weight(1f))
                    }
                    Text(stringResource(R.string.cloud_repository_default_branch), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (onOpenSettings != null) TextButton(onClick = onOpenSettings, enabled = !busy) {
                    Text(stringResource(R.string.project_repo_setup_open_settings))
                }
                errorMessage?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            if (existing) Button(onClick = { onLink(target) }, enabled = signedIn && !busy &&
                com.orqen.harness.cloud.ExistingGitHubRepositoryTarget.parse(target) != null) {
                Text(stringResource(R.string.cloud_existing_confirm))
            } else Button(onClick = { onCreate(name, private) }, enabled = signedIn && !busy && name.isNotBlank()) {
                Text(stringResource(R.string.cloud_create_repository))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) {
            Text(stringResource(if (projectName == null) R.string.cloud_cancel else R.string.project_repo_setup_later))
        } },
    )
}

@Composable
private fun VisibilityChoice(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) OrqenEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) OrqenEmerald else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            label,
            Modifier.padding(vertical = 10.dp),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** Full build log dialog opened from the workspace and the chat card. */
@Composable
fun CloudBuildLogDialog(
    record: CloudBuildRecord,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cloud_build_logs_title)) },
        text = {
            Column(Modifier.height(320.dp)) {
                Text(
                    record.logTail.ifBlank { record.message.orEmpty() },
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cloud_close)) }
        },
    )
}

/** Compact build-method indicator for the project workspace header. */
@Composable
fun CloudBuildMethodBadge(state: AppUiState) {
    val active = state.cloudBuildRunning || state.cloudBuild?.status?.isActive == true
    val repositoryName = state.cloudRepository?.fullName?.takeIf { state.githubActionsBuildOnly }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (state.githubActionsBuildOnly) Icons.Default.Cloud else Icons.Default.Build,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = if (state.githubActionsBuildOnly) OrqenEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = listOfNotNull(
                repositoryName,
                if (state.githubActionsBuildOnly) {
                    if (active) stringResource(R.string.cloud_status_building_apk) else stringResource(R.string.cloud_build_method_actions)
                } else {
                    stringResource(R.string.cloud_build_method_local)
                },
            ).joinToString(" · "),
            fontSize = 10.sp,
            color = if (state.githubActionsBuildOnly) OrqenEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatCloudBuildBytes(bytes: Long): String = when {
    bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024L -> "%.1f KB".format(bytes / 1_024.0)
    else -> "$bytes B"
}

private fun formatCloudBuildDuration(seconds: Long): String = when {
    seconds >= 3_600L -> "%dh %dm".format(seconds / 3_600L, (seconds % 3_600L) / 60L)
    seconds >= 60L -> "%dm %ds".format(seconds / 60L, seconds % 60L)
    else -> "${seconds}s"
}

/** Install sync status comparing the APK built in Orqen against what is installed on the device. */
enum class ApkInstallSyncStatus {
    INSTALLED_NOT_VISIBLE,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    SAME_VERSION_DIFFERENT_APK,
    SIGNING_CONFLICT,
    VERSION_DOWNGRADE,
    UNKNOWN,
}

data class ApkVersionSnapshot(
    val packageName: String? = null,
    val builtVersionName: String? = null,
    val builtVersionCode: Long? = null,
    val builtRunNumber: Int? = null,
    val builtCommitSha: String? = null,
    val builtAtMillis: Long? = null,
    val installedOnDevice: Boolean = false,
    val installedVersionName: String? = null,
    val installedVersionCode: Long? = null,
    val installedAtMillis: Long? = null,
    val exactFingerprintMatch: Boolean = false,
    val syncStatus: ApkInstallSyncStatus = ApkInstallSyncStatus.UNKNOWN,
    /** Identity of the APK Orqen built, from the artifact itself. */
    val builtIdentity: ApkIdentity? = null,
    /** Identity of the copy installed on this device. */
    val installedIdentity: ApkIdentity? = null,
    /**
     * True only when package name, version code, version name, signing certificate AND APK
     * fingerprint agree. Timestamps are never used to decide this.
     */
    val identityMatchesInstalled: Boolean = false,
) {
    /** True when the device already runs exactly the APK this record produced. */
    val upToDate: Boolean get() = installedOnDevice && identityMatchesInstalled
}

/**
 * Pure, unit-testable comparison between the latest built APK and the version
 * currently installed on this Android device.
 */
internal fun resolveApkInstallSyncStatus(
    builtApkExists: Boolean,
    installedOnDevice: Boolean,
    exactFingerprintMatch: Boolean,
    builtVersionCode: Long?,
    installedVersionCode: Long?,
    builtSigners: Set<String>,
    installedSigners: Set<String>,
    builtSignerHistory: Set<String> = emptySet(),
): ApkInstallSyncStatus {
    if (!builtApkExists) return ApkInstallSyncStatus.UNKNOWN
    // Android can hide an installed package from this app. Null is not proof it's absent.
    if (!installedOnDevice) return ApkInstallSyncStatus.INSTALLED_NOT_VISIBLE
    if (builtSigners.isNotEmpty() && installedSigners.isNotEmpty() && builtSigners != installedSigners) {
        // A v3 key rotation can legitimately update an older signer. Only Android can decide
        // the lineage capability, so don't present a possible rotation as a verified conflict.
        if (builtSigners.size != 1 || installedSigners.size != 1 ||
            installedSigners.single() !in builtSignerHistory
        ) return ApkInstallSyncStatus.SIGNING_CONFLICT
        return ApkInstallSyncStatus.UNKNOWN
    }
    if (exactFingerprintMatch) return ApkInstallSyncStatus.UP_TO_DATE
    if (builtVersionCode == null || installedVersionCode == null) return ApkInstallSyncStatus.UNKNOWN
    if (builtVersionCode < installedVersionCode) return ApkInstallSyncStatus.VERSION_DOWNGRADE
    if (builtSigners.isEmpty() || installedSigners.isEmpty()) return ApkInstallSyncStatus.UNKNOWN
    return if (builtVersionCode > installedVersionCode) ApkInstallSyncStatus.UPDATE_AVAILABLE
    else ApkInstallSyncStatus.SAME_VERSION_DIFFERENT_APK
}

private fun signatureHashes(
    info: android.content.pm.PackageInfo?,
    includeHistory: Boolean = false,
): Set<String> = runCatching {
    val signers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info?.signingInfo?.let { signing ->
            if (includeHistory && !signing.hasMultipleSigners()) signing.signingCertificateHistory
            else signing.apkContentsSigners
        }
    } else {
        @Suppress("DEPRECATION")
        info?.signatures
    }
    signers.orEmpty().mapNotNull { sha256OfBytes(it.toByteArray()) }.toSet()
}.getOrDefault(emptySet())

private fun inspectApkVersionSnapshot(context: Context, record: CloudBuildRecord?): ApkVersionSnapshot? {
    val apkPath = record?.apkPath?.takeIf { it.isNotBlank() } ?: return null
    val apkFile = File(apkPath).takeIf { it.isFile && it.length() > 0L } ?: return null
    return runCatching {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val archiveFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
        else android.content.pm.PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(apkFile.absolutePath, archiveFlags)
        val packageName = archive?.packageName ?: AndroidAppInstaller.packageName(context, apkFile)
        val builtVersionName = archive?.versionName
        val builtVersionCode = archive?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode else @Suppress("DEPRECATION") it.versionCode.toLong()
        }
        val builtAtMillis = record.finishedAtMillis ?: apkFile.lastModified().takeIf { it > 0L }

        val installedPkg = packageName?.let { pkg ->
            runCatching { pm.getPackageInfo(pkg, archiveFlags) }.getOrNull()
        }
        val installedOnDevice = installedPkg != null
        val installedVersionName = installedPkg?.versionName
        val installedVersionCode = installedPkg?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.longVersionCode else @Suppress("DEPRECATION") it.versionCode.toLong()
        }
        val installedAtMillis = installedPkg?.lastUpdateTime?.takeIf { it > 0L }
        val builtSigners = signatureHashes(archive)
        val installedSigners = signatureHashes(installedPkg)

        // Identity of what Orqen built ...
        val fingerprint = sha256OfFile(apkFile)
        if (archive == null || builtSigners.isEmpty() || fingerprint == null ||
            record.apkSha256?.let { !it.equals(fingerprint, ignoreCase = true) } == true) return null
        val builtIdentity = ApkIdentity(
            packageName = packageName,
            versionCode = builtVersionCode,
            versionName = builtVersionName,
            certificateSha256 = builtSigners.sorted().joinToString(","),
            fingerprintSha256 = fingerprint,
        )
        // ... against the identity of what is actually installed on the device.
        val installedIdentity = installedPkg?.let { info ->
            val source = info.applicationInfo?.sourceDir?.takeIf(String::isNotBlank)?.let(::File)
            ApkIdentity(
                packageName = info.packageName,
                versionCode = installedVersionCode,
                versionName = installedVersionName,
                certificateSha256 = installedSigners.sorted().joinToString(",").ifEmpty { null },
                fingerprintSha256 = sha256OfFile(source),
            )
        }
        val identityMatches = installedOnDevice && apkIdentityMatches(installedIdentity, builtIdentity)

        val syncStatus = resolveApkInstallSyncStatus(
            builtApkExists = archive != null,
            installedOnDevice = installedOnDevice,
            exactFingerprintMatch = identityMatches,
            builtVersionCode = builtVersionCode,
            installedVersionCode = installedVersionCode,
            builtSigners = builtSigners,
            installedSigners = installedSigners,
            builtSignerHistory = signatureHashes(archive, includeHistory = true),
        )
        ApkVersionSnapshot(
            packageName = packageName,
            builtVersionName = builtVersionName,
            builtVersionCode = builtVersionCode,
            builtRunNumber = record.runNumber,
            builtCommitSha = record.headSha?.take(7)?.takeIf { it.isNotBlank() },
            builtAtMillis = builtAtMillis,
            installedOnDevice = installedOnDevice,
            installedVersionName = installedVersionName,
            installedVersionCode = installedVersionCode,
            installedAtMillis = installedAtMillis,
            exactFingerprintMatch = identityMatches,
            syncStatus = syncStatus,
            builtIdentity = builtIdentity,
            installedIdentity = installedIdentity,
            identityMatchesInstalled = identityMatches,
        )
    }.getOrNull()
}

private fun formatShortTime(millis: Long?): String? {
    if (millis == null || millis <= 0L) return null
    return runCatching {
        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(millis))
    }.getOrNull()
}

/**
 * Formats an APK/app version into a clean numeric-only string (e.g. "1.0.48")
 * with no English letters or prefixes like "v", "+ci", or "code".
 */
fun formatNumericVersionLabel(versionName: String?, versionCode: Long?): String {
    val raw = versionName?.trim().orEmpty()
    if (raw.isNotEmpty()) {
        // Convert legacy "1.0.0+ci47" -> "1.0.47" and strip any non-numeric letters cleanly.
        val legacyCiMatch = Regex("""^(\d+\.\d+)(?:\.\d+)?\+ci(\d+)$""", RegexOption.IGNORE_CASE).matchEntire(raw)
        if (legacyCiMatch != null) {
            return "${legacyCiMatch.groupValues[1]}.${legacyCiMatch.groupValues[2]}"
        }
        val numericOnly = raw
            .replace(Regex("""^[vV]+"""), "")
            .replace(Regex("""[^0-9.]"""), "")
            .trim('.')
        if (numericOnly.isNotEmpty()) return numericOnly
    }
    return versionCode?.toString() ?: "—"
}

internal val OrqenBuildOrange = Color(0xFFF97316)
internal val OrqenBuildRed = Color(0xFFEF4444)

/** Maps the device build phase onto the Android-free lifecycle mirror. */
private fun AndroidBuildPhase.toLifecyclePhase(): LocalBuildPhase = when (this) {
    AndroidBuildPhase.IDLE -> LocalBuildPhase.IDLE
    AndroidBuildPhase.PREPARING -> LocalBuildPhase.PREPARING
    AndroidBuildPhase.BUILDING -> LocalBuildPhase.BUILDING
    AndroidBuildPhase.CANCELLING -> LocalBuildPhase.CANCELLING
    AndroidBuildPhase.SUCCEEDED -> LocalBuildPhase.SUCCEEDED
    AndroidBuildPhase.FAILED -> LocalBuildPhase.FAILED
    AndroidBuildPhase.CANCELLED -> LocalBuildPhase.CANCELLED
}

/**
 * Reduces the whole [AppUiState] into the central [TaskLifecycleSnapshot].
 *
 * This is the ONLY place the Top App Bar icon, the popup header and the chat cards should ask
 * "what is happening": it funnels the agent state, the held summary and the cloud/local build
 * state through [TaskLifecycle], so a turn whose build is still running can never be rendered
 * as a finished task.
 */
fun resolveTopBarTaskLifecycle(
    state: AppUiState,
    record: CloudBuildRecord?,
    installedMatchesLatest: Boolean? = null,
    nowMillis: Long = System.currentTimeMillis(),
): TaskLifecycleSnapshot {
    val projectId = state.activeProject?.id
    val pending = state.pendingCloudCompletion?.takeIf { it.projectId == projectId }
    val scoped = record?.takeIf { it.projectId == projectId }
    val status = when {
        scoped == null -> CloudBuildStatus.IDLE
        scoped.status.isActive && !apkCloudProgressConfirmed(
            managed = state.cloudBuildRunning && state.cloudBuild?.projectId == projectId &&
                state.cloudBuild == scoped && !scoped.filesPushObserved && scoped.lastPollAtMillis == 0L,
            lastObserved = scoped.lastSuccessfulSyncAtMillis.takeIf { it > 0 } ?: scoped.updatedAtMillis,
            now = nowMillis,
            observationFailed = scoped.syncIsStale,
        ) -> CloudBuildStatus.IDLE
        else -> scoped.status
    }
    val apkVerified = scoped?.status == CloudBuildStatus.SUCCEEDED &&
        scoped.apkPath?.let { File(it).isFile && File(it).length() > 0L } == true
    val localPhase = if (scoped != null) LocalBuildPhase.IDLE
        else normalizeLocalApkPhase(state.androidBuildPhase.toLifecyclePhase(), state.androidBuildRunning)
            .let { phase -> if (state.isRunning && phase in finishedLocalPhases) LocalBuildPhase.IDLE else phase }
    val localFailed = localPhase == LocalBuildPhase.FAILED || localPhase == LocalBuildPhase.CANCELLED
    val tracked = state.cloudBuildRunning && status.isActive || scoped?.filesPushObserved == true && status.isActive ||
        scoped?.lastSuccessfulSyncAtMillis?.let { it > 0 && status.isActive } == true
    if (installedMatchesLatest == true && !status.isActive && !state.androidBuildRunning &&
        !state.cloudPushRunning && !state.isRunning) {
        return TaskLifecycleSnapshot(TaskLifecycleState.COMPLETED, "verified-installed-apk")
    }
    val signals = TaskLifecycleSignals(
        agentRunning = state.isRunning,
        agentThinking = state.liveThinking,
        // Thinking events appear in liveProcess, too, and shouldn't paint the icon as coding.
        agentWroteCode = state.isRunning && !state.liveThinking,
        pushing = status == CloudBuildStatus.PUSHING_CHANGES || status == CloudBuildStatus.PREPARING_REPOSITORY ||
            state.cloudPushRunning,
        cloudBuildRunning = tracked,
        cloudStatus = status,
        localBuildPhase = localPhase,
        apkDownloadInProgress = status == CloudBuildStatus.DOWNLOADING_APK,
        apkDownloaded = apkVerified,
        apkVerified = apkVerified,
        pendingSummary = pending != null && !pending.published && (tracked || state.isRunning || state.androidBuildRunning),
        // No pending record alone also describes a new project with no work or APK.
        summaryPersisted = pending == null && (apkVerified || localPhase == LocalBuildPhase.SUCCEEDED ||
            state.taskFinishedAtMillis != null && status == CloudBuildStatus.IDLE && localPhase == LocalBuildPhase.IDLE),
        unrecoverable = localFailed || status == CloudBuildStatus.FAILED || status == CloudBuildStatus.BLOCKED,
    )
    return TaskLifecycle.resolve(signals)
}

private val finishedLocalPhases = setOf(LocalBuildPhase.SUCCEEDED, LocalBuildPhase.FAILED, LocalBuildPhase.CANCELLED)

/** SHA-256 of a file, lower-case hex, or null when it cannot be read. */
internal fun sha256OfFile(file: File?): String? {
    if (file == null || !file.isFile) return null
    return runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }.getOrNull()
}

/** SHA-256 of the signing certificate bytes, lower-case hex. */
internal fun sha256OfBytes(bytes: ByteArray?): String? {
    if (bytes == null || bytes.isEmpty()) return null
    return runCatching {
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }.getOrNull()
}

/** Three small staggered bounces; the Android glyph itself does not move. */
@Composable
private fun ThinkingDots(color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "apk_thinking_dots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "apk_thinking_dots_phase",
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { index ->
            val t = ((phase - index + 3f) % 3f).coerceIn(0f, 1f)
            val bounce = 4f * t * (1f - t)
            Box(
                modifier = Modifier
                    .size(2.5.dp)
                    .graphicsLayer { translationY = -(2.5.dp.toPx()) * bounce }
                    .background(color.copy(alpha = 0.55f + bounce * 0.45f), CircleShape),
            )
        }
    }
}

/** The concurrent view can observe the exact project's cloud record without owning its native build lane. */
@Composable
internal fun ConcurrentApkToolIcon(state: AppUiState, projectId: String, game: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val record = state.allCloudBuilds.firstOrNull { it.projectId == projectId }
    val epoch = remember(projectId) { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { epoch.value++ }
    val inspection by key(projectId, record?.apkPath, record?.updatedAtMillis, epoch.value) {
        produceState<ApkVersionSnapshot?>(initialValue = null) {
            if (record?.status == CloudBuildStatus.SUCCEEDED && !record.apkPath.isNullOrBlank()) {
                value = withContext(Dispatchers.IO) { inspectApkVersionSnapshot(context, record) }
            }
        }
    }
    val clock by produceState(System.currentTimeMillis(), record?.status?.isActive) {
        value = System.currentTimeMillis()
        if (record?.status?.isActive == true) while (true) {
            kotlinx.coroutines.delay(15_000L)
            value = System.currentTimeMillis()
        }
    }
    val active = record?.status?.isActive == true && apkCloudProgressConfirmed(
        managed = false, lastObserved = record.lastSuccessfulSyncAtMillis.takeIf { it > 0 } ?: record.updatedAtMillis,
        now = maxOf(clock, System.currentTimeMillis()), observationFailed = record.syncIsStale,
    )
    val (status, label) = when {
        inspection?.identityMatchesInstalled == true -> WorkspaceToolStatus.READY to R.string.cloud_apk_latest_version_in_use
        inspection?.builtIdentity?.isUsable == true -> WorkspaceToolStatus.READY to R.string.project_status_apk_available
        active && record != null -> WorkspaceToolStatus.WORKING to cloudStatusLabel(record.status)
        record?.status?.isActive == true -> WorkspaceToolStatus.IDLE to R.string.project_status_build_unknown
        record?.status == CloudBuildStatus.FAILED || record?.status == CloudBuildStatus.BLOCKED ->
            WorkspaceToolStatus.FAILED to cloudStatusLabel(requireNotNull(record).status)
        else -> WorkspaceToolStatus.IDLE to R.string.cloud_build_manager_title
    }
    WorkspaceToolIcon(if (game) Icons.Default.SportsEsports else Icons.Default.Android, label, status, onClick)
}

/** Android's badge reports the build outcome, never a transient package inspection result. */
@Composable
internal fun AndroidBuildStatusIcon(state: AppUiState, projectId: String, onClick: () -> Unit) {
    val ownProject = state.activeProject?.id == projectId
    val record = latestAndroidBuildRecord(projectId, state.cloudBuild, state.allCloudBuilds)
    val localStatus = if (!ownProject) CloudBuildStatus.IDLE else when (
        normalizeLocalApkPhase(state.androidBuildPhase.toLifecyclePhase(), state.androidBuildRunning)
    ) {
        LocalBuildPhase.IDLE -> CloudBuildStatus.IDLE
        LocalBuildPhase.PREPARING -> CloudBuildStatus.PREPARING_REPOSITORY
        LocalBuildPhase.BUILDING, LocalBuildPhase.CANCELLING -> CloudBuildStatus.BUILDING_APK
        LocalBuildPhase.SUCCEEDED -> if (state.androidBuildApkPath.isNullOrBlank()) CloudBuildStatus.IDLE else CloudBuildStatus.SUCCEEDED
        LocalBuildPhase.FAILED, LocalBuildPhase.CANCELLED -> CloudBuildStatus.FAILED
    }
    val cloudSelected = preferAndroidCloudBuild(record, ownProject && state.githubActionsBuildOnly,
        localStatus, if (ownProject) state.androidBuildStartedAtMillis else null)
    val outcome = if (cloudSelected) record?.status ?: CloudBuildStatus.IDLE else localStatus
    val cloudChannel = record.takeIf { cloudSelected }
    val clock by produceState(System.currentTimeMillis(), projectId, cloudChannel?.status?.isActive) {
        value = System.currentTimeMillis()
        if (cloudChannel?.status?.isActive == true) while (true) {
            kotlinx.coroutines.delay(15_000L)
            value = System.currentTimeMillis()
        }
    }
    val stale = cloudChannel?.status?.isActive == true && !apkCloudProgressConfirmed(
        managed = ownProject && state.cloudBuildRunning && state.cloudBuild?.projectId == projectId,
        lastObserved = cloudChannel.lastSuccessfulSyncAtMillis.takeIf { it > 0 } ?: cloudChannel.updatedAtMillis,
        now = maxOf(clock, System.currentTimeMillis()), observationFailed = cloudChannel.syncIsStale,
    )
    val status = when {
        stale -> WorkspaceToolStatus.IDLE
        outcome.isActive -> WorkspaceToolStatus.WORKING
        outcome == CloudBuildStatus.SUCCEEDED -> WorkspaceToolStatus.READY
        outcome == CloudBuildStatus.FAILED || outcome == CloudBuildStatus.BLOCKED -> WorkspaceToolStatus.FAILED
        else -> WorkspaceToolStatus.IDLE
    }
    val label = if (stale) R.string.project_status_build_unknown
        else if (outcome == CloudBuildStatus.IDLE) R.string.cloud_build_manager_title
        else if (!cloudSelected && outcome == CloudBuildStatus.PREPARING_REPOSITORY) R.string.an_preparing_build
        else cloudStatusLabel(outcome)
    WorkspaceToolIcon(Icons.Default.Android, label, status, onClick)
}

/** Permanent Android APK Build Manager. GitHub run details are separate from agent activity. */
@Composable
fun TopBarApkBuildManager(
    state: AppUiState,
    gameIcon: Boolean = false,
    fullPage: Boolean = false,
    onBuildNow: (() -> Unit)? = null,
    onConfirmFirstRelease: ((String, String) -> Unit)? = null,
    onReconnectGitHub: (() -> Unit)? = null,
    onLoadRunTimeline: (suspend (CloudRunTimelineTarget) -> CloudRunTimeline)? = null,
    onLoadStepLog: (suspend (CloudStepLogTarget) -> String)? = null,
    onCancelBuild: (() -> Unit)? = null,
    onSyncLatest: () -> Unit = {},
    onInstallApkPath: (String?) -> Unit,
    onDownloadApkPath: (String?) -> Unit,
    onInstallLocalApk: (() -> Unit)? = null,
    onSaveLocalApk: (() -> Unit)? = null,
    onOpenRun: (String) -> Unit,
) {
    var expanded by remember(state.activeProject?.id) { mutableStateOf(false) }
    var showTimeline by remember(state.activeProject?.id) { mutableStateOf(false) }
    var firstReleaseTarget by remember(state.activeProject?.id) { mutableStateOf<Pair<String, String>?>(null) }
    firstReleaseTarget?.let { (id, repository) ->
        AlertDialog(
            onDismissRequest = { firstReleaseTarget = null },
            title = { Text(stringResource(R.string.cloud_first_release_action)) },
            text = { Text(stringResource(R.string.cloud_first_release_warning, repository)) },
            confirmButton = {
                TextButton(onClick = {
                    firstReleaseTarget = null
                    onConfirmFirstRelease?.invoke(id, repository)
                }) { Text(stringResource(R.string.cloud_first_release_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { firstReleaseTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
    val context = LocalContext.current

    // Scoped STRICTLY to the currently open project — never mixes builds from other projects.
    val activeProjectId = state.activeProject?.id
    val watchedFilesPush = state.cloudBuild?.takeIf {
        it.projectId == activeProjectId && it.filesPushObserved &&
            (it.startedAtMillis ?: 0L) >= (state.androidBuildStartedAtMillis ?: 0L)
    }
    val dashboardRecord = activeProjectId?.let { latestAndroidBuildRecord(it, state.cloudBuild, state.allCloudBuilds) }
    val localPhase = normalizeLocalApkPhase(state.androidBuildPhase.toLifecyclePhase(), state.androidBuildRunning)
    val localStatusForSource = when (localPhase) {
        LocalBuildPhase.IDLE -> CloudBuildStatus.IDLE
        LocalBuildPhase.PREPARING, LocalBuildPhase.BUILDING, LocalBuildPhase.CANCELLING -> CloudBuildStatus.BUILDING_APK
        LocalBuildPhase.SUCCEEDED -> if (state.androidBuildApkPath.isNullOrBlank()) CloudBuildStatus.IDLE else CloudBuildStatus.SUCCEEDED
        LocalBuildPhase.FAILED, LocalBuildPhase.CANCELLED -> CloudBuildStatus.FAILED
    }
    val useCloudRecord = if (fullPage) preferAndroidCloudBuild(
        dashboardRecord, state.githubActionsBuildOnly, localStatusForSource, state.androidBuildStartedAtMillis,
    ) else state.githubActionsBuildOnly ||
        (state.cloudBuildRunning && state.cloudBuild?.projectId == activeProjectId) ||
        (watchedFilesPush != null && !state.androidBuildRunning)
    val record = if (!useCloudRecord && activeProjectId != null) {
        val phase = normalizeLocalApkPhase(state.androidBuildPhase.toLifecyclePhase(), state.androidBuildRunning)
        val discovered = state.androidApkInfo?.takeUnless { it.stale }?.takeIf { phase == LocalBuildPhase.IDLE }
        if ((phase == LocalBuildPhase.IDLE && discovered == null) ||
            (fullPage && phase == LocalBuildPhase.SUCCEEDED && state.androidBuildApkPath.isNullOrBlank())
        ) null else CloudBuildRecord(
            projectId = activeProjectId,
            status = when (phase) {
                LocalBuildPhase.IDLE -> CloudBuildStatus.SUCCEEDED
                LocalBuildPhase.PREPARING -> CloudBuildStatus.BUILDING_APK
                LocalBuildPhase.BUILDING, LocalBuildPhase.CANCELLING -> CloudBuildStatus.BUILDING_APK
                LocalBuildPhase.SUCCEEDED -> CloudBuildStatus.SUCCEEDED
                LocalBuildPhase.FAILED, LocalBuildPhase.CANCELLED -> CloudBuildStatus.FAILED
            },
            message = state.androidBuildMessage,
            logTail = state.androidBuildLog,
            apkPath = state.androidBuildApkPath.takeIf { phase == LocalBuildPhase.SUCCEEDED } ?: discovered?.path,
            apkSizeBytes = state.androidBuildApkSizeBytes ?: discovered?.sizeBytes,
            updatedAtMillis = state.androidBuildFinishedAtMillis ?: state.androidBuildStartedAtMillis ?: 0L,
        )
    } else if (fullPage) dashboardRecord else remember(state.cloudBuild, state.allCloudBuilds, activeProjectId) {
        if (activeProjectId == null) null
        else {
            val candidates = listOfNotNull(
                state.cloudBuild?.takeIf { it.projectId == activeProjectId },
                state.allCloudBuilds.firstOrNull { it.projectId == activeProjectId },
            )
            candidates.maxByOrNull { it.updatedAtMillis }
                ?.takeIf { it.status != CloudBuildStatus.IDLE || !it.apkPath.isNullOrBlank() || it.runId != null }
        }
    }

    val activeStatus = record?.status ?: CloudBuildStatus.IDLE
    val knownApkOnDisk = record?.status == CloudBuildStatus.SUCCEEDED &&
        !record.apkPath.isNullOrBlank() &&
        java.io.File(record.apkPath).let { it.isFile && it.length() > 0L }

    val installedRefresh = remember(activeProjectId) { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        installedRefresh.value++
    }
    // Run on IO, and invalidate after installation returns even if the APK record did not change.
    // Key by project/root and APK metadata so a late result cannot decorate another project.
    val expectedInspection = record != null && knownApkOnDisk
    // Keep the verified snapshot during refreshes for the same immutable artifact.
    // A different artifact/project starts with no installation verdict.
    val inspection by key(activeProjectId, state.activeProject?.rootPath, record?.apkPath,
        record?.apkSha256, record?.apkPath?.let { File(it).lastModified() },
        record?.apkSizeBytes, if (fullPage) null else state.androidApkInfo,
        if (fullPage) null else record?.updatedAtMillis, if (fullPage) null else installedRefresh.value, expectedInspection) {
        produceState<ApkVersionSnapshot?>(initialValue = null, installedRefresh.value) {
            if (expectedInspection) value = withContext(Dispatchers.IO) {
                inspectApkVersionSnapshot(context, record)
            } ?: ApkVersionSnapshot()
        }
    }

    val latestApkVerified = inspection?.builtIdentity?.isUsable == true
    val clock by produceState(System.currentTimeMillis(), record?.status?.isActive) {
        value = System.currentTimeMillis()
        if (record?.status?.isActive == true) while (true) {
            kotlinx.coroutines.delay(15_000L)
            value = System.currentTimeMillis()
        }
    }
    val lifecycle = resolveTopBarTaskLifecycle(state, record.takeIf { useCloudRecord },
        inspection?.identityMatchesInstalled, nowMillis = maxOf(clock, System.currentTimeMillis()))
    val appearance = ApkIconAppearance.resolve(
        if (lifecycle.state == TaskLifecycleState.COMPLETED && !latestApkVerified) TaskLifecycleState.IDLE
        else if (latestApkVerified && lifecycle.state == TaskLifecycleState.IDLE) TaskLifecycleState.COMPLETED
        else lifecycle.state,
    )
    val installing = state.androidBuildRunning &&
        state.androidBuildStage in setOf(AndroidBuildStage.INSTALLING, AndroidBuildStage.LAUNCHING)
    val popupContent = resolveTopBarApkPopupContent(
        state = lifecycle.state, hasRecord = record != null, hasApk = latestApkVerified,
        identityMatches = inspection?.identityMatchesInstalled == true,
    )
    val staleProgress = useCloudRecord && activeStatus.isActive && !lifecycle.signals.cloudStatus.isActive
    val statusLabel = when {
        fullPage && installing -> R.string.project_status_installing_apk
        fullPage && staleProgress -> R.string.project_status_build_unknown
        fullPage && activeStatus != CloudBuildStatus.IDLE -> cloudStatusLabel(activeStatus)
        fullPage && lifecycle.state in setOf(TaskLifecycleState.THINKING, TaskLifecycleState.CODING, TaskLifecycleState.SUMMARIZING) ->
            lifecycleStatusLabelRes(lifecycle.state, activeStatus)
        fullPage -> R.string.cloud_status_idle
        installing -> R.string.project_status_installing_apk
        popupContent == TopBarApkPopupContent.APK_UP_TO_DATE -> R.string.cloud_apk_latest_version_in_use
        staleProgress -> R.string.project_status_build_unknown
        expectedInspection && inspection == null && !lifecycle.state.isActive -> R.string.cloud_apk_checking_install
        popupContent == TopBarApkPopupContent.APK_AVAILABLE -> R.string.project_status_apk_available
        lifecycle.state == TaskLifecycleState.COMPLETED && !latestApkVerified -> R.string.project_status_apk_missing
        else -> lifecycleStatusLabelRes(lifecycle.state, activeStatus)
    }
    val isActive = lifecycle.state.isActive
    val apkReady = latestApkVerified && !isActive && !installing
    val isBlockedOrFailed = lifecycle.state == TaskLifecycleState.FAILED

    val projectName = state.activeProject?.name
        ?: record?.repositoryFullName?.substringAfter('/')
        ?: ""

    val displayColor = if (installing) ApkIconColor.ORANGE else appearance.color
    val iconTint = when (displayColor) {
        ApkIconColor.ORANGE -> OrqenBuildOrange
        ApkIconColor.GREEN -> OrqenEmerald
        ApkIconColor.RED -> OrqenBuildRed
        ApkIconColor.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val badgeColor = when (displayColor) {
        ApkIconColor.ORANGE -> OrqenBuildOrange
        ApkIconColor.GREEN -> OrqenEmerald
        ApkIconColor.RED -> OrqenBuildRed
        ApkIconColor.NEUTRAL -> Color.Transparent
    }

    // While the agent is thinking the popup must not open; close it if it already was.
    LaunchedEffect(appearance.popupEnabled) {
        if (!appearance.popupEnabled) expanded = false
    }

    val showWorkDots = lifecycle.signals.agentRunning && appearance.motion == ApkIconMotion.BOUNCING_DOTS

    val versionSnapshot = inspection
    val inspectingApk = expectedInspection && versionSnapshot == null
    val details: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth()
                .then(if (fullPage) Modifier else Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
                // Header
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (gameIcon) Icons.Default.SportsEsports else Icons.Default.Android,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.cloud_build_manager_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                        Text(
                            text = stringResource(statusLabel),
                            fontSize = 11.sp,
                            color = when (displayColor) {
                                ApkIconColor.ORANGE -> OrqenBuildOrange
                                ApkIconColor.GREEN -> OrqenEmerald
                                ApkIconColor.RED -> OrqenBuildRed
                                ApkIconColor.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    IconButton(onClick = { installedRefresh.value++; onSyncLatest() }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.refresh), modifier = Modifier.size(16.dp))
                    }
                    if (!fullPage) IconButton(onClick = { expanded = false }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }

                if (installing || (isActive && activeStatus.isActive && !staleProgress)) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = OrqenBuildOrange,
                        trackColor = OrqenBuildOrange.copy(alpha = 0.22f),
                    )
                }

                if (popupContent == TopBarApkPopupContent.APK_UP_TO_DATE && !installing) {
                    // The device already runs exactly the newest verified APK: every stale build
                    // detail, progress bar and install button is removed and only this remains.
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = OrqenEmerald.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, OrqenEmerald.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = OrqenEmerald,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stringResource(R.string.cloud_apk_latest_version_in_use),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OrqenEmerald,
                                )
                                versionSnapshot?.let {
                                    Text(formatNumericVersionLabel(it.installedVersionName, it.installedVersionCode),
                                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                } else if (record == null) {
                    Text(
                        text = stringResource(R.string.cloud_build_manager_empty),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    val recordActive = isActive && !staleProgress
                    val recordReady = apkReady
                    val recordBlocked = isBlockedOrFailed

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CloudStatusDot(if (staleProgress) CloudBuildStatus.IDLE else activeStatus)
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = projectName.ifBlank { record.projectId },
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )

                        }

                        val detail = if (staleProgress) null else cloudRecordMessage(record) ?: record.lastError
                        if (!detail.isNullOrBlank()) {
                            Text(
                                text = detail,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = if (recordBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        val metaParts = buildList {
                            record.runNumber?.let { add("#$it") }
                            record.headSha?.take(7)?.takeIf { it.isNotBlank() }?.let { add(it) }
                            when {
                                recordActive && record.status.isActive && record.attempt > 0 ->
                                    add(stringResource(R.string.cloud_build_retry_now, record.attempt + 1, record.retryBudget + 1))
                                (record.status == CloudBuildStatus.FAILED || record.status == CloudBuildStatus.BLOCKED) &&
                                    (record.runId != null || record.attempt > 0) ->
                                    add(stringResource(R.string.cloud_build_tried, record.attempt + 1))
                            }
                        }
                        if (metaParts.isNotEmpty()) Text(
                            text = metaParts.joinToString(" · "),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (record.isWorkflowPermissionBlocked && onReconnectGitHub != null) {
                            OutlinedButton(onClick = { expanded = false; onReconnectGitHub() }) {
                                Text(stringResource(R.string.cloud_reconnect_workflows))
                            }
                        }

                        // GitHub success is a build result, not proof of installation compatibility.
                        if (useCloudRecord && !staleProgress) {
                            Text(
                                stringResource(R.string.cloud_apk_github_result, stringResource(cloudStatusLabel(activeStatus))),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (inspectingApk) {
                            Text(stringResource(R.string.cloud_apk_checking_install), fontSize = 11.sp)
                        }
                        if (versionSnapshot != null) {
                            val (syncLabelRes, syncColor) = when (versionSnapshot.syncStatus) {
                                ApkInstallSyncStatus.UP_TO_DATE ->
                                    R.string.cloud_apk_status_up_to_date to OrqenEmerald
                                ApkInstallSyncStatus.UPDATE_AVAILABLE ->
                                    R.string.cloud_apk_status_update_available to OrqenBuildOrange
                                ApkInstallSyncStatus.INSTALLED_NOT_VISIBLE ->
                                    R.string.cloud_apk_visibility_unknown to MaterialTheme.colorScheme.secondary
                                ApkInstallSyncStatus.UNKNOWN ->
                                    R.string.cloud_apk_compat_unknown to MaterialTheme.colorScheme.onSurfaceVariant
                                ApkInstallSyncStatus.SAME_VERSION_DIFFERENT_APK ->
                                    R.string.cloud_apk_same_code to OrqenBuildOrange
                                ApkInstallSyncStatus.SIGNING_CONFLICT ->
                                    R.string.cloud_apk_signer_conflict to MaterialTheme.colorScheme.error
                                ApkInstallSyncStatus.VERSION_DOWNGRADE ->
                                    R.string.cloud_apk_version_downgrade to MaterialTheme.colorScheme.error
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = syncColor.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, syncColor.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(syncColor, CircleShape),
                                        )
                                        Text(
                                            text = stringResource(syncLabelRes),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = syncColor,
                                        )
                                    }
                                    val installedText = if (versionSnapshot.installedOnDevice) {
                                        listOfNotNull(
                                            formatNumericVersionLabel(versionSnapshot.installedVersionName, versionSnapshot.installedVersionCode),
                                            versionSnapshot.installedVersionCode?.let { stringResource(R.string.cloud_apk_actual_version_code, it) },
                                            formatShortTime(versionSnapshot.installedAtMillis),
                                        ).joinToString(" · ")
                                    } else {
                                        stringResource(R.string.cloud_apk_visibility_unknown)
                                    }
                                    val builtText = listOfNotNull(
                                        formatNumericVersionLabel(versionSnapshot.builtVersionName, versionSnapshot.builtVersionCode),
                                        versionSnapshot.builtVersionCode?.let { stringResource(R.string.cloud_apk_actual_version_code, it) },
                                        formatShortTime(versionSnapshot.builtAtMillis),
                                    ).joinToString(" · ")
                                    Text(
                                        text = "${stringResource(R.string.cloud_apk_installed_version_label)}: $installedText",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${stringResource(R.string.cloud_apk_latest_built_label)}: $builtText",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    versionSnapshot.packageName?.let { pkg ->
                                        Text(pkg, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                    val guidance = when (versionSnapshot.syncStatus) {
                                        ApkInstallSyncStatus.SIGNING_CONFLICT -> R.string.cloud_apk_signer_recovery
                                        ApkInstallSyncStatus.VERSION_DOWNGRADE -> R.string.cloud_apk_version_recovery
                                        ApkInstallSyncStatus.UNKNOWN, ApkInstallSyncStatus.INSTALLED_NOT_VISIBLE ->
                                            R.string.cloud_apk_check_conflict_manually
                                        else -> null
                                    }
                                    guidance?.let { Text(stringResource(it), fontSize = 11.sp, lineHeight = 15.sp) }
                                }
                            }
                        }

                        if (record.repairAttempts.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.cloud_build_manager_repair_history, record.repairAttempts.size),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            record.repairAttempts.takeLast(2).forEach { fix ->
                                Text(
                                    text = "#${fix.attempt}: ${fix.summary}",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        val logText = record.logTail.takeUnless {
                            record.isWorkflowPermissionBlocked || record.blockedReason == UnrecoverableBuildReason.SIGNING_IDENTITY
                        }.orEmpty()
                        if (logText.isNotBlank() && (recordActive || recordBlocked)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .heightIn(max = 120.dp)
                                        .verticalScroll(rememberScrollState())
                                        .padding(8.dp),
                                ) {
                                    Text(
                                        text = logText.takeLast(2_000),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }

                        if (recordReady) {
                            CloudApkSummary(record)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        expanded = false
                                        if (fullPage && !useCloudRecord && onInstallLocalApk != null) onInstallLocalApk()
                                        else onInstallApkPath(record.apkPath)
                                    },
                                    enabled = !inspectingApk && versionSnapshot?.syncStatus !in setOf(
                                        ApkInstallSyncStatus.SIGNING_CONFLICT, ApkInstallSyncStatus.VERSION_DOWNGRADE,
                                    ),
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                                ) {
                                    Icon(Icons.Default.InstallMobile, null, Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(stringResource(R.string.cloud_install_apk), fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        expanded = false
                                        if (fullPage && !useCloudRecord && onSaveLocalApk != null) onSaveLocalApk()
                                        else onDownloadApkPath(record.apkPath)
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                                ) {
                                    Icon(Icons.Default.Download, null, Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(stringResource(R.string.cloud_download_apk), fontSize = 11.sp)
                                }
                            }
                        }

                        if (useCloudRecord && onLoadRunTimeline != null && (record.runId != null || record.status.isActive)) {
                            OutlinedButton(onClick = { expanded = false; showTimeline = true }) {
                                Text(stringResource(R.string.cloud_timeline_details))
                            }
                        }

                        record.runHtmlUrl?.takeIf { it.isNotBlank() }?.let { url ->
                            TextButton(
                                onClick = { onOpenRun(url) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.cloud_open_run), fontSize = 11.sp)
                            }
                        }
                    }
                }

                if (useCloudRecord && !isActive && onConfirmFirstRelease != null &&
                    record?.blockedReason == com.orqen.harness.cloud.UnrecoverableBuildReason.SIGNING_IDENTITY &&
                    activeProjectId != null) {
                    record.repositoryFullName?.let { repository ->
                        OutlinedButton(onClick = { firstReleaseTarget = activeProjectId to repository; expanded = false }) {
                            Text(stringResource(R.string.cloud_first_release_action), fontSize = 11.sp)
                        }
                    }
                }
                // Bottom control row for active project (Build / Cancel).
                // Hidden when the installed APK already IS the newest build: nothing to do.
                if (!installing && (fullPage || popupContent != TopBarApkPopupContent.APK_UP_TO_DATE) &&
                    (onBuildNow != null || (isActive && onCancelBuild != null))
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isActive && onCancelBuild != null) {
                            OutlinedButton(
                                onClick = { onCancelBuild() },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(stringResource(R.string.action_cancel), fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                            }
                        } else if (!isActive && onBuildNow != null) {
                            OutlinedButton(
                                onClick = { onBuildNow() },
                                enabled = !fullPage || !(state.androidBuildRunning || state.cloudBuildRunning ||
                                    state.cloudPushRunning || state.isRunning || state.projectSigningImportBusy),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Default.Refresh, null, Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(stringResource(R.string.cloud_build_now), fontSize = 11.sp)
                            }
                        }
                    }
                }
        }
    }
    if (fullPage) {
        details()
    } else {
    Box {
        IconButton(
            enabled = appearance.clickable,
            onClick = {
                if (!appearance.popupEnabled) return@IconButton
                expanded = !expanded
                if (expanded) {
                    installedRefresh.value++
                    if (!knownApkOnDisk) onSyncLatest()
                }
            },
        ) {
            Box(
                modifier = Modifier.size(34.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (gameIcon) Icons.Default.SportsEsports else Icons.Default.Android,
                    contentDescription = stringResource(statusLabel),
                    tint = iconTint,
                    modifier = if (showWorkDots) Modifier.align(Alignment.TopCenter).padding(top = 4.dp).size(20.dp)
                    else Modifier.size(20.dp),
                )
                if (showWorkDots) {
                    ThinkingDots(
                        color = iconTint,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
                    )
                }
                if (appearance.checkBadge && !installing) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(11.dp)
                            .background(iconTint, CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(7.dp),
                        )
                    }
                } else if (!isActive && badgeColor != Color.Transparent) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(7.dp)
                            .background(badgeColor, CircleShape),
                    )
                }
            }
        }


        val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val popupContainerColor = if (isDarkTheme) Color(0xFF1F2726) else Color(0xFFFFFFFF)
        val popupBorderColor = if (isDarkTheme) Color(0xFF42524E) else Color(0xFFBDC7C1)

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(14.dp),
            containerColor = popupContainerColor,
            shadowElevation = 14.dp,
            border = BorderStroke(1.2.dp, popupBorderColor),
            modifier = Modifier.widthIn(min = 310.dp, max = 356.dp),
        ) {
            details()
        }
        }
    }
    if (showTimeline && onLoadRunTimeline != null) {
        val target = record?.takeUnless { it.messageKey == com.orqen.harness.cloud.CloudMessageKey.WAITING_FOR_FIX }?.runId?.let { id ->
            record.repositoryFullName?.takeIf { it.isNotBlank() }?.let { repository ->
                CloudRunTimelineTarget(record.projectId, repository, id, record.headSha?.takeIf(String::isNotBlank))
            }
        }
        val buildStatusText = record?.let {
            // Keep raw logs and arbitrary build output out of the one-tap clipboard export.
            stringResource(cloudStatusLabel(it.status))
        }
        CloudRunTimelineDialog(
            target, record?.status?.isActive == true, onLoadRunTimeline, onLoadStepLog,
            buildStatusText = buildStatusText,
        ) { showTimeline = false }
    }

}
