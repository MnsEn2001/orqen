package com.orqen.harness.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.cloud.ProjectDeletionAccess
import com.orqen.harness.cloud.ProjectDeletionPolicy
import com.orqen.harness.model.Project
import kotlinx.coroutines.CancellationException

@Composable
internal fun ProjectDeleteDialog(
    project: Project,
    onFindRepository: suspend (String) -> String?,
    onAuthorizeRepositoryDeletion: () -> Unit,
    onCheckRepositoryDeletion: suspend (String, String) -> ProjectDeletionAccess,
    githubAuthStatus: GitHubAuthStatus,
    githubLogin: String?,
    githubUserCode: String?,
    onGenerateNewGitHubCode: () -> Unit,
    onDelete: (String, String, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var enteredName by remember(project.id, project.name) { mutableStateOf("") }
    var keyword by remember(project.id) { mutableStateOf("") }
    var repository by remember(project.id) { mutableStateOf<String?>(null) }
    var loadingRepository by remember(project.id) { mutableStateOf(true) }
    var removeGithub by remember(project.id) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val authorizing = githubAuthStatus == GitHubAuthStatus.STARTING || githubAuthStatus == GitHubAuthStatus.AWAITING_USER
    var requestedAuthorization by remember(project.id) { mutableStateOf(false) }
    var checkVersion by remember(project.id) { mutableStateOf(0) }
    // Key the visible state by auth/account/checkbox so old results cannot briefly enable deletion.
    val access = remember(project.id, repository, removeGithub, githubAuthStatus, githubLogin, checkVersion) {
        mutableStateOf(ProjectDeletionAccess.CHECKING)
    }
    LaunchedEffect(access) {
        val target = repository
        if (removeGithub && target != null && !authorizing) {
            access.value = if (githubAuthStatus == GitHubAuthStatus.CONNECTED) {
                onCheckRepositoryDeletion(project.id, target)
            } else ProjectDeletionAccess.NEEDS_SCOPE
        }
    }
    LaunchedEffect(project.id) {
        repository = try {
            onFindRepository(project.id)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            null
        }
        loadingRepository = false
    }
    val valid = ProjectDeletionPolicy.confirms(project.name, enteredName, keyword) &&
        (!removeGithub || access.value == ProjectDeletionAccess.READY)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ws_delete_project_title)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.ws_delete_project_desc))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(project.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { clipboard.setText(AnnotatedString(project.name)) }) {
                        Text(stringResource(R.string.ws_delete_copy_name))
                    }
                }
                OutlinedTextField(
                    enteredName, { enteredName = it },
                    label = { Text(stringResource(R.string.ws_delete_enter_project_name)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                CompositionLocalProvider(LocalClipboardManager provides NoDeleteKeywordClipboard) {
                    OutlinedTextField(
                        keyword, { if (ProjectDeletionPolicy.acceptKeywordEdit(keyword, it)) keyword = it },
                        label = { Text(stringResource(R.string.ws_delete_enter_keyword)) },
                        supportingText = { Text(stringResource(R.string.ws_delete_type_only)) },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Password,
                        ),
                        singleLine = true,
                    )
                }
                val linked = repository
                when {
                    loadingRepository -> Text(
                        stringResource(R.string.ws_delete_repo_checking),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    linked == null -> Text(
                        stringResource(R.string.ws_delete_repo_no_verified_link),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = removeGithub, onCheckedChange = { removeGithub = it })
                            Text(stringResource(R.string.ws_delete_repo_checkbox, linked))
                        }
                        if (removeGithub) {
                            Text(
                                stringResource(R.string.ws_delete_repo_permanent),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            val statusText = when (access.value) {
                                ProjectDeletionAccess.CHECKING -> R.string.ws_delete_repo_access_checking
                                ProjectDeletionAccess.NEEDS_SCOPE -> R.string.ws_delete_repo_needs_scope
                                ProjectDeletionAccess.NO_ADMIN -> R.string.ws_delete_repo_no_admin
                                ProjectDeletionAccess.LINK_CHANGED -> R.string.ws_delete_repo_link_changed
                                ProjectDeletionAccess.UNVERIFIED -> R.string.ws_delete_repo_access_unverified
                                ProjectDeletionAccess.READY -> R.string.ws_delete_repo_access_ready
                            }
                            Text(
                                if (authorizing && requestedAuthorization) {
                                    stringResource(if (githubUserCode == null) R.string.vm_github_preparing_signin else R.string.vm_github_enter_code)
                                } else stringResource(statusText),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (authorizing && requestedAuthorization && githubUserCode != null) {
                                TextButton(onClick = {
                                    clipboard.setText(AnnotatedString(githubUserCode))
                                    uriHandler.openUri("https://github.com/login/device")
                                }) { Text(stringResource(R.string.ws_delete_repo_open_github, githubUserCode)) }
                                TextButton(onClick = onGenerateNewGitHubCode) {
                                    Text(stringResource(R.string.ws_github_new_code))
                                }
                            } else if (!authorizing) {
                                if (access.value == ProjectDeletionAccess.NEEDS_SCOPE ||
                                    access.value == ProjectDeletionAccess.UNVERIFIED
                                ) {
                                    TextButton(onClick = {
                                        requestedAuthorization = true
                                        onAuthorizeRepositoryDeletion()
                                    }) { Text(stringResource(R.string.ws_delete_repo_authorize)) }
                                }
                                if (access.value == ProjectDeletionAccess.UNVERIFIED ||
                                    access.value == ProjectDeletionAccess.NO_ADMIN
                                ) {
                                    TextButton(onClick = { checkVersion++ }) {
                                        Text(stringResource(R.string.ws_delete_repo_check_again))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onDelete(enteredName, keyword, repository.takeIf { removeGithub }) },
                enabled = valid,
            ) {
                Text(stringResource(R.string.action_delete), color = if (valid) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = .38f))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

// Scoped to the destructive keyword only. The project name and GitHub code still use
// the real clipboard. The edit guard also rejects whole-word insertion via an IME.
private object NoDeleteKeywordClipboard : ClipboardManager {
    override fun getText(): AnnotatedString? = null
    override fun setText(annotatedString: AnnotatedString) = Unit
}
