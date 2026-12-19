package com.orqen.harness.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.voice.CallWakePhrases
import com.orqen.harness.voice.CallContinuityOptions
import com.orqen.harness.voice.standbyCallAddress

@Composable
internal fun CallWakePhraseSettings() {
    val context = LocalContext.current
    val wakeLabel = stringResource(R.string.call_extended_wake_title)
    val contextLabel = stringResource(R.string.call_prior_context_title)
    var extendedWake by remember(context) { mutableStateOf(CallContinuityOptions.extendedWake(context)) }
    var priorContext by remember(context) { mutableStateOf(CallContinuityOptions.priorContext(context)) }
    var phrases by remember(context) { mutableStateOf(CallWakePhrases.custom(context)) }
    var input by rememberSaveable { mutableStateOf("") }
    var issue by remember { mutableStateOf<Int?>(null) }
    fun save(next: List<String>): Boolean {
        val saved = CallWakePhrases.save(context, next)
        if (saved) phrases = CallWakePhrases.custom(context)
        return saved
    }
    fun add() {
        val candidate = CallWakePhrases.clean(input)
        issue = when {
            candidate == null -> R.string.call_wake_invalid
            phrases.size >= CallWakePhrases.MAX_CUSTOM -> R.string.call_wake_limit
            standbyCallAddress(candidate) != null ||
                phrases.any { CallWakePhrases.key(it) == CallWakePhrases.key(candidate) } -> R.string.call_wake_duplicate
            !save(phrases + candidate) -> R.string.call_wake_save_failed
            else -> { input = ""; null }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.call_wake_settings_help), style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.call_extended_wake_title))
                Text(stringResource(R.string.call_extended_wake_desc), style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = extendedWake, onCheckedChange = {
                CallContinuityOptions.saveExtendedWake(context, it); extendedWake = it
            }, modifier = Modifier.semantics { contentDescription = wakeLabel })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.call_prior_context_title))
                Text(stringResource(R.string.call_prior_context_desc), style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = priorContext, onCheckedChange = {
                CallContinuityOptions.savePriorContext(context, it); priorContext = it
            }, modifier = Modifier.semantics { contentDescription = contextLabel })
        }
        HorizontalDivider()
        Text(stringResource(R.string.call_wake_default_label), style = MaterialTheme.typography.titleSmall)
        Text(CallWakePhrases.defaultsThai.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
        Text(CallWakePhrases.defaultsEnglish.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
        HorizontalDivider()
        Text(stringResource(R.string.call_wake_custom_label, phrases.size, CallWakePhrases.MAX_CUSTOM),
            style = MaterialTheme.typography.titleSmall)
        phrases.forEach { phrase ->
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(phrase, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    issue = if (save(phrases - phrase)) null else R.string.call_wake_save_failed
                }) {
                    Icon(Icons.Default.Close, stringResource(R.string.call_wake_remove, phrase))
                }
            }
        }
        OutlinedTextField(
            value = input, onValueChange = { input = it.take(CallWakePhrases.MAX_LENGTH); issue = null },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.call_wake_input)) },
            isError = issue != null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (input.isNotBlank()) add() }),
        )
        issue?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        Button(onClick = ::add, enabled = input.isNotBlank() && phrases.size < CallWakePhrases.MAX_CUSTOM) {
            Text(stringResource(R.string.call_wake_add))
        }
    }
}
