package com.orqen.harness.ui

import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.orqen.harness.R
import java.util.Locale

@Composable
internal fun ChatVoicePlayback(request: ChatVoiceUtterance?, onEnd: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val end by rememberUpdatedState(onEnd)
    if (request == null) return
    DisposableEffect(request.id, lifecycle) {
        val handler = Handler(Looper.getMainLooper())
        var active = true
        var engine: TextToSpeech? = null
        fun release() {
            active = false
            val current = engine
            engine = null
            runCatching { current?.stop() }
            runCatching { current?.shutdown() }
        }
        fun finish(res: Int? = null) {
            if (!active) return
            release()
            if (res != null && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                Toast.makeText(context, res, Toast.LENGTH_LONG).show()
            }
            end(request.id)
        }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) finish() }
        lifecycle.addObserver(observer)
        val plain = voiceReplyPlainText(request.text)
        if (plain.isBlank() || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            handler.post { finish(if (plain.isBlank()) R.string.voice_no_spoken_text else null) }
        } else {
            try {
                engine = TextToSpeech(context) { init ->
                    handler.post {
                        val tts = engine
                        if (!active || tts == null) return@post
                        try {
                            val language = if (plain.any { it in '\u0e01'..'\u0e5b' }) "th" else "en"
                            val preferred = Locale.forLanguageTag(request.locale)
                            val voice = if (init != TextToSpeech.SUCCESS) null else tts.voices.orEmpty()
                                .filter { !it.isNetworkConnectionRequired && it.locale.language == language &&
                                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
                                .sortedWith(compareByDescending<android.speech.tts.Voice> { it.locale == preferred }
                                    .thenByDescending { it.quality }.thenBy { it.latency })
                                .firstOrNull()
                            if (voice == null || tts.setVoice(voice) != TextToSpeech.SUCCESS) {
                                finish(R.string.voice_no_offline_reply)
                                return@post
                            }
                            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) = Unit
                                override fun onDone(utteranceId: String?) { handler.post { finish() } }
                                @Deprecated("Required by Android's compatibility listener")
                                override fun onError(utteranceId: String?) { handler.post { finish(R.string.voice_no_offline_reply) } }
                            })
                            if (tts.speak(plain.take(TextToSpeech.getMaxSpeechInputLength()), TextToSpeech.QUEUE_FLUSH,
                                    null, request.id) != TextToSpeech.SUCCESS) finish(R.string.voice_no_offline_reply)
                        } catch (_: RuntimeException) {
                            finish(R.string.voice_no_offline_reply)
                        }
                    }
                }
                handler.postDelayed({ finish() }, 180_000L)
            } catch (_: RuntimeException) {
                handler.post { finish(R.string.voice_no_offline_reply) }
            }
        }
        onDispose {
            lifecycle.removeObserver(observer)
            handler.removeCallbacksAndMessages(null)
            release()
        }
    }
}
