package com.orqen.harness.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.runtime.PermissionMode

internal data class ComposerPermissionSettings(
    val mode: PermissionMode,
    val onSave: (PermissionMode) -> Unit,
)

@Composable
internal fun ComposerPermissionsButton(
    settings: ComposerPermissionSettings,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val (background, foreground) = when (settings.mode) {
        PermissionMode.CONFIRM_ALL -> colors.surfaceVariant to colors.onSurfaceVariant
        PermissionMode.CONFIRM_RISKY -> colors.tertiaryContainer to colors.onTertiaryContainer
        PermissionMode.FULL_AUTO -> colors.primaryContainer to colors.onPrimaryContainer
        PermissionMode.FULL_ACCESS -> colors.errorContainer to colors.onErrorContainer
    }
    val label = stringResource(R.string.project_permissions_current_mode, stringResource(settings.mode.label()))
    val tagged = modifier.testTag("project-permissions")
    if (compact) {
        Box(tagged) {
            CompactComposerIcon(Icons.Default.Security, label, background, foreground, onClick = { open = true })
        }
    } else {
        IconButton(onClick = { open = true }, modifier = tagged) {
            Icon(Icons.Default.Security, contentDescription = label, tint = colors.onSurfaceVariant)
        }
    }
    if (!open) return
    var mode by remember(settings.mode) { mutableStateOf(settings.mode) }
    var unlockUnavailable by remember { mutableStateOf(false) }
    var pendingMaximum by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val unlock = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val choice = pendingMaximum
        pendingMaximum = false
        if (choice && result.resultCode == Activity.RESULT_OK && open) {
            settings.onSave(PermissionMode.FULL_ACCESS)
            open = false
        }
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.project_permissions_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.project_permissions_current_scope))
                if (unlockUnavailable) Text(stringResource(R.string.project_permissions_secure_device),
                    color = MaterialTheme.colorScheme.error)
                Column(Modifier.selectableGroup()) {
                    for (option in PermissionMode.entries) {
                        Row(
                            Modifier.fillMaxWidth().selectable(mode == option, role = Role.RadioButton, onClick = {
                                mode = option
                            }).padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = mode == option, onClick = null)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(stringResource(option.label()), style = MaterialTheme.typography.titleSmall)
                                Text(stringResource(option.description()), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !pendingMaximum, onClick = {
                if (mode == PermissionMode.FULL_ACCESS) {
                    val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                    @Suppress("DEPRECATION")
                    val intent = if (keyguard?.isDeviceSecure == true) keyguard.createConfirmDeviceCredentialIntent(
                        context.getString(R.string.project_permissions_max), context.getString(R.string.project_permissions_approve_max)
                    ) else null
                    if (intent == null) unlockUnavailable = true
                    else {
                        pendingMaximum = true
                        runCatching { unlock.launch(intent) }.onFailure {
                            pendingMaximum = false
                            unlockUnavailable = true
                        }
                    }
                } else {
                    settings.onSave(mode)
                    open = false
                }
            }) { Text(stringResource(R.string.project_permissions_save)) }
        },
        dismissButton = {
            TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

private fun PermissionMode.label(): Int = when (this) {
    PermissionMode.CONFIRM_ALL -> R.string.project_permissions_all
    PermissionMode.CONFIRM_RISKY -> R.string.project_permissions_review
    PermissionMode.FULL_AUTO -> R.string.project_permissions_auto
    PermissionMode.FULL_ACCESS -> R.string.project_permissions_max
}

private fun PermissionMode.description(): Int = when (this) {
    PermissionMode.CONFIRM_ALL -> R.string.project_permissions_all_desc
    PermissionMode.CONFIRM_RISKY -> R.string.project_permissions_review_desc
    PermissionMode.FULL_AUTO -> R.string.project_permissions_auto_desc
    PermissionMode.FULL_ACCESS -> R.string.project_permissions_max_desc
}
