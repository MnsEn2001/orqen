package com.orqen.harness.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.orqen.harness.R
import com.orqen.harness.cloud.CloudStepLogArchive
import com.orqen.harness.cloud.CloudStepLogTarget
import com.orqen.harness.cloud.GitHubApiException
import com.orqen.harness.cloud.StepLogSizeLimit
import com.orqen.harness.cloud.StepLogUnavailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CloudStepLogDialog(
    target: CloudStepLogTarget,
    onLoad: suspend (CloudStepLogTarget) -> String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember(target) { mutableStateOf<String?>(null) }
    var failure by remember(target) { mutableStateOf<Int?>(null) }
    var feedback by remember(target) { mutableStateOf<Int?>(null) }
    var refresh by remember(target) { mutableIntStateOf(0) }
    val load by rememberUpdatedState(onLoad)

    LaunchedEffect(target, refresh) {
        text = null
        failure = null
        feedback = null
        try {
            text = load(target)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            failure = when (error) {
                is StepLogSizeLimit -> R.string.cloud_step_log_too_large
                is StepLogUnavailable -> R.string.cloud_step_log_not_ready
                is GitHubApiException -> when {
                    error.unauthorized || error.forbidden && !error.rateLimited -> R.string.cloud_timeline_permission
                    error.rateLimited -> R.string.cloud_timeline_rate_limited
                    error.notFound || error.statusCode == 410 -> R.string.cloud_step_log_not_ready
                    else -> R.string.cloud_step_log_error
                }
                else -> R.string.cloud_step_log_error
            }
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val value = text
        if (uri != null && value != null) scope.launch {
            val success = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(value) }
                }.isSuccess
            }
            feedback = if (success) R.string.cloud_step_log_saved else R.string.cloud_step_log_save_error
        }
    }
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(horizontal = 12.dp).fillMaxWidth().fillMaxHeight(0.90f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_cancel))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(target.stepName, style = MaterialTheme.typography.titleMedium)
                        Text(target.jobName, style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
                val value = text
                if (value != null) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (value.length <= CloudStepLogArchive.MAX_CLIPBOARD_CHARS) {
                            Button(onClick = {
                                val result = runCatching {
                                    val clipboard = requireNotNull(context.getSystemService(ClipboardManager::class.java))
                                    val clip = ClipData.newPlainText(target.stepName, value)
                                    clip.description.extras = PersistableBundle().apply {
                                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                                    }
                                    clipboard.setPrimaryClip(clip)
                                }
                                feedback = if (result.isSuccess) R.string.cloud_step_log_copied else R.string.cloud_step_log_clipboard_error
                            }) { Text(stringResource(R.string.cloud_step_log_copy)) }
                        }
                        OutlinedButton(onClick = { save.launch("actions-${target.run.runId}-step-${target.stepNumber}.txt") }) {
                            Text(stringResource(R.string.cloud_step_log_save))
                        }
                    }
                    val help = feedback ?: R.string.cloud_step_log_clipboard_limit.takeIf {
                        value.length > CloudStepLogArchive.MAX_CLIPBOARD_CHARS
                    }
                    help?.let { Text(stringResource(it), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall) }
                    val lines = remember(value) { value.lineSequence().flatMap { it.chunked(3_000).ifEmpty { listOf("") }.asSequence() }.toList() }
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp)) {
                        items(lines) { line ->
                            Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else if (failure != null) {
                    Text(stringResource(requireNotNull(failure)), Modifier.padding(16.dp))
                    TextButton(onClick = { refresh++ }, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(stringResource(R.string.refresh))
                    }
                } else {
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.cloud_step_log_loading))
                    }
                }
            }
        }
    }
}
