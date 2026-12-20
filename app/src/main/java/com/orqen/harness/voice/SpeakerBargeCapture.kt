package com.orqen.harness.voice

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.system.Os
import android.system.OsConstants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A single on-device audio source for the speaker interrupt or extended idle
 * wake. Only sustained audio starts recognition. The speaker mode cancels and
 * checks echo; idle wake accepts final words locally. No PCM is saved or sent.
 */
internal class SpeakerBargeCapture(
    private val context: Context,
    private val scope: CoroutineScope,
    private val locale: String,
    private val reply: String,
    private val allowed: () -> Boolean,
    private val onInterruption: () -> Unit,
    private val onUtterance: (String) -> Unit,
    private val onStandbyCandidate: ((String) -> Unit)? = null,
    private val onStandbyUnavailable: (() -> Unit)? = null,
    private val requireEchoCanceler: Boolean = true,
    private val onUnavailable: (() -> Unit)? = null,
    private val onLiveWords: (String) -> Unit = {},
    private val onMicLevel: (Float) -> Unit = {},
) {
    private val wakeOnly = onStandbyCandidate != null
    private var capture: Job? = null
    private var listening: SpeechRecognizer? = null
    private var feed: AudioFeed? = null
    private var watchdog: Job? = null
    private var afterReply: (() -> Unit)? = null
    private val attempts = SpeakerBargeAttemptBudget()
    private var playback = reply
    private var transcript: BargeTranscript? = null
    private var closed = false
    @Volatile
    var interrupted = false
        private set

    @SuppressLint("MissingPermission") // The active service owns RECORD_AUDIO and foreground audio focus.
    fun start() {
        if (capture != null || closed || !allowed()) return
        if (!wakeOnly && requireEchoCanceler && !AcousticEchoCanceler.isAvailable()) {
            onUnavailable?.invoke()
            return
        }
        capture = scope.launch(Dispatchers.IO) {
            val pcm = ShortArray(320)
            val lead = ArrayDeque<ByteArray>(24)
            var live: AudioFeed? = null
            var effect: AcousticEchoCanceler? = null
            var mic: AudioRecord? = null
            try {
                val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                if (min <= 0) return@launch
                val source = if (wakeOnly) MediaRecorder.AudioSource.VOICE_RECOGNITION else MediaRecorder.AudioSource.VOICE_COMMUNICATION
                val record = AudioRecord(source, RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 3200))
                mic = record
                if (record.state != AudioRecord.STATE_INITIALIZED || !isActive) return@launch
                if (!wakeOnly) {
                    val aec = runCatching { AcousticEchoCanceler.create(record.audioSessionId) }.getOrNull()
                    effect = aec
                    val enabled = aec != null && runCatching {
                        aec.setEnabled(true) == AudioEffect.SUCCESS && aec.enabled
                    }.getOrDefault(false)
                    if (requireEchoCanceler && !enabled) return@launch
                }
                record.startRecording()
                if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) return@launch
                val detector = SpeakerSpeechWindow()
                var filled = 0
                var attemptAgainAt = 0L
                var endpoint = BargeInputEndpoint()
                while (isActive) {
                    val n = record.read(pcm, filled, pcm.size - filled, AudioRecord.READ_NON_BLOCKING)
                    if (n < 0) break
                    if (n == 0) { delay(8); continue }
                    filled += n
                    if (filled < pcm.size) continue
                    filled = 0
                    val bytes = ByteArray(pcm.size * 2)
                    for (i in pcm.indices) {
                        bytes[2 * i] = pcm[i].toByte()
                        bytes[2 * i + 1] = (pcm[i].toInt() shr 8).toByte()
                    }
                    val open = live
                    if (open?.isOpen() == true) {
                        open.write(bytes)
                        bytes.fill(0)
                        // External audio recognition needs an explicit EOF on engines that
                        // wait for their caller. Keep capturing the SAME utterance after TTS stops.
                        if (!wakeOnly && endpoint.frame(detector.speechFrame(pcm, continuing = true))) {
                            open.finishInput()
                            withContext(Dispatchers.Main.immediate) {
                                if (!closed && feed === open) watchFinal(open)
                            }
                        }
                        continue
                    }
                    if (open != null) {
                        live = null
                        detector.resetCandidate()
                    }
                    if (lead.size >= 24) lead.removeFirst().fill(0)
                    lead.addLast(bytes)
                    if (!detector.sample(pcm) || SystemClock.elapsedRealtime() < attemptAgainAt) continue
                    detector.resetCandidate()
                    val accepted = withContext(Dispatchers.Main.immediate) { beginRecognition() }
                    if (accepted != null) {
                        endpoint = BargeInputEndpoint()
                        live = accepted
                        lead.forEach(accepted::write)
                        lead.forEach { it.fill(0) }
                        lead.clear()
                    } else {
                        attemptAgainAt = SystemClock.elapsedRealtime() + 250L
                    }
                }
            } catch (cancel: CancellationException) { throw cancel }
              catch (_: RuntimeException) { /* keep the explicit interruption control */ }
            finally {
                pcm.fill(0)
                lead.forEach { it.fill(0) }
                live?.closeWrite()
                runCatching { mic?.stop() }
                runCatching { effect?.release() }
                runCatching { mic?.release() }
                if (isActive) scope.launch {
                    if (!closed && allowed()) {
                        if (wakeOnly) onStandbyUnavailable?.invoke()
                        else if (interrupted) {
                            val current = feed
                            if (current != null) watchFinal(current) else finishAttempt(transcript?.finalWords().orEmpty())
                        } else {
                            finishAttempt("")
                            onUnavailable?.invoke()
                        }
                    }
                }
            }
        }
    }

    /** Allow a pending speech candidate near the last syllable to finish briefly. */
    fun waitAtReplyEnd(finish: () -> Unit): Boolean {
        if (feed == null || closed || interrupted) return false
        afterReply = finish
        val pending = feed
        scope.launch {
            delay(3_500L)
            if (!closed && pending === feed && !interrupted && pending != null) {
                pending.closeWrite()
                watchFinal(pending)
            }
        }
        return true
    }

    fun takeReplyEnd(): (() -> Unit)? = afterReply.also { afterReply = null }

    fun updatePlayback(text: String) {
        playback = text
        transcript?.updatePlayback(text)
    }

    private fun beginRecognition(): AudioFeed? {
        if (Build.VERSION.SDK_INT < 33) return null
        val now = SystemClock.elapsedRealtime()
        if (closed || interrupted || feed != null || !attempts.available(now) || !allowed()) return null
        val pipe = runCatching { AudioFeed() }.getOrNull()
        if (pipe == null) { if (wakeOnly) onStandbyUnavailable?.invoke(); return null }
        val mic = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull()
        if (mic == null) {
            pipe.close()
            if (wakeOnly) onStandbyUnavailable?.invoke()
            return null
        }
        val turn = BargeTranscript(playback)
        transcript = turn
        attempts.started(now)
        listening = mic
        feed = pipe
        fun accept(text: String?, final: Boolean, terminal: Boolean = final) {
            if (closed || listening !== mic || !allowed()) return
            if (wakeOnly) {
                if (terminal) {
                    finishAttempt("")
                    text?.takeIf { it.isNotBlank() }?.let { onStandbyCandidate?.invoke(it) }
                }
                return
            }
            val novel = turn.inspect(text.orEmpty(), final)
            if (novel != null) {
                if (!interrupted) {
                    interrupted = true
                    afterReply = null
                    onInterruption()
                    if (!terminal && pipe.isOpen()) watchAttempt(mic, pipe, 60_000L)
                }
                if (!terminal) onLiveWords(novel)
            }
            if (terminal) finishAttempt(turn.finalWords())
        }
        return try {
            mic.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) {
                    if (!closed && listening === mic && interrupted && allowed()) onMicLevel(rmsdB)
                }
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
                override fun onError(error: Int) {
                    if (wakeOnly && !closed && listening === mic && allowed() &&
                        standbyFeedRequiresFallback(error)) {
                        finishAttempt("")
                        onStandbyUnavailable?.invoke()
                    } else if (!wakeOnly && !closed && listening === mic && allowed() &&
                        !interrupted && standbyFeedRequiresFallback(error)) {
                        finishAttempt("")
                        close()
                        scope.launch { awaitReleased(); if (allowed()) onUnavailable?.invoke() }
                    } else accept(null, true)
                }
                override fun onPartialResults(partialResults: Bundle?) = accept(words(partialResults), false)
                override fun onResults(results: Bundle?) = accept(words(results), true)
                override fun onSegmentResults(segmentResults: Bundle) {
                    if (!wakeOnly) accept(words(segmentResults), final = true, terminal = false)
                }
                override fun onEndOfSegmentedSession() {
                    if (!wakeOnly && !closed && listening === mic && allowed()) finishAttempt(turn.finalWords())
                }
            })
            mic.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, !wakeOnly)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe.read)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, RATE)
                .apply {
                    if (!wakeOnly) putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
                })
            watchAttempt(mic, pipe, if (wakeOnly) 6_000L else 8_000L)
            pipe
        } catch (_: RuntimeException) {
            finishAttempt("")
            if (wakeOnly) onStandbyUnavailable?.invoke()
            null
        }
    }

    private fun watchAttempt(mic: SpeechRecognizer, pipe: AudioFeed, budget: Long) {
        watchdog?.cancel()
        watchdog = scope.launch {
            delay(budget)
            if (listening === mic && feed === pipe) {
                pipe.closeWrite()
                delay(FINAL_WAIT_MILLIS)
                if (listening === mic) finishAttempt(transcript?.finalWords().orEmpty())
            }
        }
    }

    private fun watchFinal(pipe: AudioFeed) {
        if (closed || feed !== pipe) return
        watchdog?.cancel()
        watchdog = scope.launch {
            delay(FINAL_WAIT_MILLIS)
            if (!closed && feed === pipe) finishAttempt(transcript?.finalWords().orEmpty())
        }
    }

    private fun words(result: Bundle?) =
        result?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    private fun finishAttempt(text: String) {
        resetAttempt()
        attempts.finished(SystemClock.elapsedRealtime())
        if (interrupted) {
            close()
            onUtterance(text)
        } else {
            val end = afterReply
            afterReply = null
            end?.invoke()
        }
    }

    private fun resetAttempt() {
        watchdog?.cancel()
        watchdog = null
        val old = listening
        listening = null
        runCatching { old?.cancel(); old?.destroy() }
        feed?.close()
        feed = null
        transcript = null
    }

    fun close() {
        if (closed) return
        closed = true
        afterReply = null
        resetAttempt()
        capture?.cancel()
    }

    suspend fun awaitReleased() {
        capture?.join()
    }

    private class AudioFeed {
        private val fds = ParcelFileDescriptor.createPipe()
        private val open = AtomicBoolean(true)
        val read = fds[0]
        private val writer = fds[1]
        private val pending = ArrayDeque<ByteArray>(64)
        private var sent = 0

        init {
            try {
                Os.fcntlInt(writer.fileDescriptor, OsConstants.F_SETFL, OsConstants.O_NONBLOCK)
            } catch (e: Exception) {
                close()
                throw e
            }
        }

        fun isOpen() = open.get()

        @Synchronized
        fun write(pcm: ByteArray) {
            if (!isOpen()) return
            // Startup on some recognizers is slower than the OS pipe capacity.
            // Preserve up to 1.28 seconds in memory and retry nonblocking writes.
            if (pending.size >= 64) pending.removeAt(if (sent == 0) 0 else 1).fill(0)
            pending.addLast(pcm.copyOf())
            flushPending()
        }

        @Synchronized
        private fun flushPending(): Boolean {
            if (!isOpen()) return true
            while (pending.isNotEmpty()) {
                val first = pending.first()
                val n = runCatching { Os.write(writer.fileDescriptor, first, sent, first.size - sent) }
                    .getOrDefault(0)
                if (n <= 0) break
                sent += n
                if (sent == first.size) {
                    pending.removeFirst().fill(0)
                    sent = 0
                }
            }
            return pending.isEmpty()
        }

        suspend fun finishInput() {
            val deadline = SystemClock.elapsedRealtime() + 240L
            while (!flushPending() && SystemClock.elapsedRealtime() < deadline) delay(12L)
            closeWrite()
        }

        @Synchronized
        fun closeWrite() {
            if (open.getAndSet(false)) runCatching { writer.close() }
            pending.forEach { it.fill(0) }
            pending.clear()
            sent = 0
        }
        fun close() {
            closeWrite()
            runCatching { read.close() }
        }
    }

    private companion object { const val RATE = 16_000; const val FINAL_WAIT_MILLIS = 2_000L }
}

/** Busy/no-match/timeout can be ordinary transient candidates; permanent faults use legacy fallback. */
internal fun standbyFeedRequiresFallback(error: Int): Boolean = when (error) {
    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> false
    else -> true
}
