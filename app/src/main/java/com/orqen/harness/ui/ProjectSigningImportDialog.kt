package com.orqen.harness.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.orqen.harness.R

@Composable
fun ProjectSigningImportDialog(
    onDismiss: () -> Unit,
    onImport: (Uri, String, CharArray, CharArray?, String) -> Unit,
    busy: Boolean = false,
    status: String? = null,
) {
    var uri by remember { mutableStateOf<Uri?>(null) }
    var alias by remember { mutableStateOf("") }
    var storePassword by remember { mutableStateOf("") }
    var keyPassword by remember { mutableStateOf("") }
    var fingerprint by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri = it }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.signing_import_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.signing_import_help))
                TextButton(enabled = !busy, onClick = { picker.launch(arrayOf("*/*")) }) {
                    Text(stringResource(if (uri == null) R.string.signing_import_choose else R.string.signing_import_selected))
                }
                OutlinedTextField(alias, { alias = it }, label = { Text(stringResource(R.string.signing_import_alias)) },
                    enabled = !busy, singleLine = true)
                OutlinedTextField(storePassword, { storePassword = it },
                    label = { Text(stringResource(R.string.signing_import_store_password)) },
                    enabled = !busy, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(keyPassword, { keyPassword = it },
                    label = { Text(stringResource(R.string.signing_import_key_password)) },
                    enabled = !busy, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(fingerprint, { fingerprint = it }, label = { Text(stringResource(R.string.signing_import_sha)) },
                    enabled = !busy, singleLine = true)
                status?.let { Text(it) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && uri != null && alias.isNotBlank() && fingerprint.isNotBlank(), onClick = {
                val selected = uri ?: return@TextButton
                val store = storePassword.toCharArray()
                val key = keyPassword.takeIf(String::isNotEmpty)?.toCharArray()
                storePassword = ""
                keyPassword = ""
                onImport(selected, alias.trim(), store, key, fingerprint)
            }) { Text(stringResource(R.string.signing_import_save)) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
