package com.orqen.harness.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.orqen.harness.R
import kotlinx.coroutines.delay

private class ChatVoiceSession {
    val gate = VoiceCaptureGate()
    var recognizer: SpeechRecognizer? = null
    var permissionTicket: Long? = null
    fun release() {
        gate.cancel()
        permissionTicket = null
        val engine = recognizer
        recognizer = null
        if (engine != null) {
            runCatching { engine.cancel() }
            runCatching { engine.destroy() }
        }
    }
}

@Composable
internal fun ChatVoiceButton(
    panelChanged: (Boolean) -> Unit,
    enabled: Boolean = true,
    hasPlayback: Boolean,
    onStopPlayback: () -> Unit,
    onReadLatest: ((String) -> Unit)?,
    onWords: (String, Boolean, String?) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val deliver by rememberUpdatedState(onWords)
    val setPanelOpen by rememberUpdatedState(panelChanged)
    val voice = remember { ChatVoiceSession() }
    var open by remember { mutableStateOf(false) }
    fun show(value: Boolean) {
        open = value
        setPanelOpen(value)
    }
    var language by rememberSaveable {
        val primary = context.resources.configuration.locales[0]
        mutableStateOf(if (primary.language == "th") "th-TH" else "en-US")
    }
    var auto by rememberSaveable { mutableStateOf(false) }
    var readReply by rememberSaveable { mutableStateOf(true) }
    var stage by remember { mutableStateOf(0) }
    var attempt by remember { mutableStateOf<Long?>(null) }
    var deviceOnly by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<Int?>(null) }
    val localAvailable = remember(context) { Build.VERSION.SDK_INT >= 31 && runCatching {
        SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    }.getOrDefault(false) }

    fun clear() {
        voice.release()
        stage = 0
        attempt = null
    }
    fun finish(ticket: Long, words: String?, errorRes: Int?) {
        if (!voice.gate.finish(ticket)) return
        clear()
        if (!open || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        if (!words.isNullOrBlank() && words.length <= 8_000 && words.trim() != "/") {
            show(false)
            deliver(words, auto, language.takeIf { readReply })
        } else error = errorRes ?: R.string.voice_no_result
    }
    fun listen(ticket: Long) {
        if (voice.gate.active != ticket || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            clear()
            return
        }
        val engine = runCatching {
            when {
                deviceOnly && Build.VERSION.SDK_INT >= 31 && localAvailable ->
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                !deviceOnly && SpeechRecognizer.isRecognitionAvailable(context) ->
                    SpeechRecognizer.createSpeechRecognizer(context)
                else -> null
            }
        }.getOrNull()
        if (engine == null) {
            finish(ticket, null, R.string.voice_unavailable)
            return
        }
        voice.recognizer = engine
        stage = 1
        val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        try {
            engine.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() { if (voice.gate.active == ticket) stage = 2 }
                override fun onError(code: Int) {
                    finish(ticket, null, when (code) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.voice_no_result
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.voice_permission
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> R.string.voice_language_unavailable
                        else -> R.string.voice_unavailable
                    })
                }
                override fun onResults(results: Bundle?) {
                    val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { it.isNotBlank() }?.trim()
                    finish(ticket, words, null)
                }
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            engine.startListening(request)
        } catch (_: RuntimeException) {
            finish(ticket, null, R.string.voice_unavailable)
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val ticket = voice.permissionTicket ?: return@rememberLauncherForActivityResult
        voice.permissionTicket = null
        if (granted) listen(ticket) else finish(ticket, null, R.string.voice_permission)
    }

    fun start(offline: Boolean) {
        if (attempt != null || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return
        error = null
        deviceOnly = offline
        val ticket = voice.gate.begin()
        attempt = ticket
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            listen(ticket)
        } else {
            voice.permissionTicket = ticket
            try {
                permission.launch(Manifest.permission.RECORD_AUDIO)
            } catch (_: RuntimeException) {
                finish(ticket, null, R.string.voice_permission)
            }
        }
    }

    DisposableEffect(lifecycle, voice) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                clear()
                show(false)
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            voice.release()
            setPanelOpen(false)
        }
    }
    LaunchedEffect(attempt, stage != 0) {
        val ticket = attempt ?: return@LaunchedEffect
        if (stage == 0) return@LaunchedEffect
        delay(45_000L)
        finish(ticket, null, R.string.voice_no_result)
    }

    CompactComposerIcon(
        icon = Icons.Default.Mic, label = stringResource(R.string.voice_open),
        background = MaterialTheme.colorScheme.secondaryContainer,
        foreground = MaterialTheme.colorScheme.onSecondaryContainer,
        enabled = enabled,
        onClick = {
            if (hasPlayback) onStopPlayback()
            show(true)
            error = null
        },
    )
    if (open) AlertDialog(
        onDismissRequest = { clear(); show(false) },
        title = { Text(stringResource(R.string.voice_open)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                if (attempt == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = language == "th-TH", onClick = { language = "th-TH" }, label = { Text("ไทย") })
                        FilterChip(selected = language != "th-TH", onClick = { language = "en-US" }, label = { Text("English") })
                    }
                    FilterChip(selected = auto, onClick = { auto = !auto },
                        label = { Text(stringResource(R.string.voice_auto_send)) })
                    Text(stringResource(if (auto) R.string.voice_auto_note else R.string.voice_draft_note))
                    FilterChip(selected = readReply, onClick = { readReply = !readReply },
                        label = { Text(stringResource(R.string.voice_read_reply)) })
                    if (onReadLatest != null) TextButton(onClick = {
                        show(false)
                        onReadLatest(language)
                    }) { Text(stringResource(R.string.voice_read_latest)) }
                    Text(stringResource(R.string.voice_service_note), style = MaterialTheme.typography.bodySmall)
                    if (localAvailable) TextButton(onClick = { start(false) }) {
                        Text(stringResource(R.string.voice_system_service))
                    }
                } else {
                    val status = when (stage) {
                        1 -> R.string.voice_listening
                        2 -> R.string.voice_processing
                        else -> R.string.voice_permission_wait
                    }
                    Text(stringResource(status))
                }
            }
        },
        confirmButton = {
            when {
                attempt == null -> TextButton(onClick = { start(localAvailable) }) {
                    Text(stringResource(if (localAvailable) R.string.voice_on_device else R.string.voice_system_service))
                }
                stage == 1 -> TextButton(onClick = {
                    val ticket = attempt ?: return@TextButton
                    stage = 2
                    runCatching { voice.recognizer?.stopListening() }
                        .onFailure { finish(ticket, null, R.string.voice_unavailable) }
                }) { Text(stringResource(R.string.voice_finish)) }
            }
        },
        dismissButton = { TextButton(onClick = { clear(); show(false) }) { Text(stringResource(R.string.action_cancel)) } },
    )
}
