package com.orqen.harness.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

/** On-device signal detector while TTS plays. PCM is never saved, transcribed or sent. */
internal class EchoBargeMonitor {
    private var job: Job? = null
    private var alive = AtomicBoolean(false)

    @Synchronized private fun stopCapture() { alive.set(false) }

    @SuppressLint("MissingPermission") // Call service already checks mic permission and owns the foreground session.
    fun start(scope: CoroutineScope, onSpeech: () -> Unit) {
        stop()
        if (!AcousticEchoCanceler.isAvailable()) return
        val running = AtomicBoolean(true)
        alive = running
        job = scope.launch(Dispatchers.IO) {
            val rate = 16_000
            val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            if (min <= 0) return@launch
            val recorder = runCatching {
                AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, rate,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 3200))
            }.getOrNull() ?: return@launch
            var echo: AcousticEchoCanceler? = null
            try {
                if (recorder.state != AudioRecord.STATE_INITIALIZED || !running.get()) return@launch
                val effect = AcousticEchoCanceler.create(recorder.audioSessionId) ?: return@launch
                echo = effect
                if (effect.setEnabled(true) != android.media.audiofx.AudioEffect.SUCCESS || !effect.enabled) return@launch
                val samples = ShortArray(320)
                val detector = BargeInThreshold()
                recorder.startRecording()
                while (running.get() && isActive) {
                    val read = recorder.read(samples, 0, samples.size, AudioRecord.READ_NON_BLOCKING)
                    if (read < 0) break
                    if (read > 0 && detector.window(samples, read)) {
                        // Release the capture first: it must not contend with the speech recognizer.
                        runCatching { recorder.stop() }
                        withContext(Dispatchers.Main.immediate) { if (running.get()) onSpeech() }
                        break
                    } else if (read == 0) delay(8)
                }
                samples.fill(0)
            } catch (stop: CancellationException) { throw stop }
              catch (_: RuntimeException) { /* no simultaneous capture on this device/route */ }
            finally {
                runCatching { recorder.stop() }
                runCatching { echo?.release() }
                runCatching { recorder.release() }
            }
        }
    }

    fun stop() {
        stopCapture()
        job?.cancel()
        job = null
    }
}
