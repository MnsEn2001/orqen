package com.orqen.harness.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orqen.harness.R

@Composable
internal fun GitCommitMessageDialog(
    requestKey: String,
    projectName: String,
    description: String,
    detail: String? = null,
    onDismiss: () -> Unit,
    onCommitAndPush: (String) -> Unit,
) {
    var automatic by rememberSaveable(requestKey) { mutableStateOf(true) }
    var draft by rememberSaveable(requestKey) { mutableStateOf("") }
    val name = gitCommitProjectLabel(projectName)
    val suggestion = if (name.isEmpty()) stringResource(R.string.git_default_commit_message)
        else stringResource(R.string.git_auto_project_commit_message, name)
    val message = resolveGitCommitMessage(automatic, suggestion, draft)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.git_commit_push_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(description)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall)
                Column(Modifier.selectableGroup()) {
                    CommitMessageOption(automatic, stringResource(R.string.git_commit_automatic)) { automatic = true }
                    CommitMessageOption(!automatic, stringResource(R.string.git_commit_manual)) { automatic = false }
                }
                if (automatic) {
                    Text(stringResource(R.string.git_commit_message_preview), style = MaterialTheme.typography.labelMedium)
                    Text(suggestion)
                } else {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= MAX_COMMIT_MESSAGE_LENGTH && '\u0000' !in it) draft = it },
                        label = { Text(stringResource(R.string.git_commit_message)) },
                        supportingText = { Text("${draft.length}/$MAX_COMMIT_MESSAGE_LENGTH") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = message != null, onClick = { message?.let(onCommitAndPush) }) {
                Text(stringResource(R.string.git_commit_push_action))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun CommitMessageOption(selected: Boolean, label: String, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label)
    }
}
