package com.orqen.harness.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.delay
import android.os.Build
import androidx.annotation.RequiresApi

internal enum class CallAudioOutput { SPEAKER, EARPIECE }

/** Speaker playback intentionally follows the same default Android TTS stream as 1.1.85. */
internal fun CallAudioOutput.usesCommunicationRoute(): Boolean = this == CallAudioOutput.EARPIECE

internal object CallAudioPreference {
    private fun prefs(context: Context) = context.getSharedPreferences("orqen_call_setup", Context.MODE_PRIVATE)
    fun read(context: Context): CallAudioOutput =
        prefs(context).getString("audio_output", null)?.let { name -> CallAudioOutput.entries.find { it.name == name } }
            ?: CallAudioOutput.SPEAKER
    fun save(context: Context, output: CallAudioOutput) {
        prefs(context).edit().putString("audio_output", output.name).apply()
    }
}

internal fun callAudioTarget(output: CallAudioOutput): Int = when (output) {
    CallAudioOutput.SPEAKER -> AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
    CallAudioOutput.EARPIECE -> AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
}

/** Owns a communication route only while Orqen's microphone foreground call exists. */
internal class CallAudioRouter(context: Context) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private var previousMode: Int? = null
    private var hasRequest = false
    private var silentTrack: AudioTrack? = null

    fun ownsCommunicationMode(): Boolean = previousMode != null

    @RequiresApi(Build.VERSION_CODES.S)
    fun select(output: CallAudioOutput): Boolean = runCatching {
        if (!output.usesCommunicationRoute()) {
            close()
            return true
        }
        if (previousMode == null) {
            val mode = manager.mode
            // Leave another phone, ringtone or communication session alone.
            if (mode != AudioManager.MODE_NORMAL) return false
            previousMode = mode
            manager.mode = AudioManager.MODE_IN_COMMUNICATION
        }
        if (manager.mode != AudioManager.MODE_IN_COMMUNICATION) return false
        val route = manager.availableCommunicationDevices.firstOrNull {
            it.isSink && it.type == callAudioTarget(output)
        } ?: return false
        if (hasRequest && manager.communicationDevice?.id == route.id) return true
        manager.setCommunicationDevice(route).also { if (it) hasRequest = true }
    }.getOrDefault(false)

    /** Warm the actual communication path with silence, then require measured correct routing
     * before allowing audible speech. A preferred device by itself is not routing evidence. */
    @RequiresApi(Build.VERSION_CODES.S)
    suspend fun awaitPlaybackRoute(output: CallAudioOutput): Boolean {
        if (!output.usesCommunicationRoute()) return true
        if (!select(output)) return false
        stopPriming()
        val target = manager.availableCommunicationDevices.firstOrNull {
            it.isSink && it.type == callAudioTarget(output)
        } ?: return false
        val sampleRate = 16_000
        val format = AudioFormat.ENCODING_PCM_16BIT
        val channel = AudioFormat.CHANNEL_OUT_MONO
        val minimum = AudioTrack.getMinBufferSize(sampleRate, channel, format)
        if (minimum <= 0 || minimum > 32_000) return false
        val frames = maxOf((minimum + 1) / 2, 1600)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(format)
                    .setChannelMask(channel).setSampleRate(sampleRate).build())
                .setBufferSizeInBytes(frames * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
        }.getOrNull() ?: return false
        silentTrack = track
        try {
            if (!track.setPreferredDevice(target) ||
                track.write(ShortArray(frames), 0, frames) != frames ||
                track.setLoopPoints(0, frames, -1) != AudioTrack.SUCCESS) {
                stopPriming()
                return false
            }
            track.play()
            val stable = CallRouteStability()
            repeat(34) {
                val right = manager.communicationDevice?.id == target.id && track.routedDevice?.type == callAudioTarget(output)
                if (stable.sample(right)) return true
                delay(45)
            }
        } catch (failure: RuntimeException) {
            stopPriming()
            return false
        }
        stopPriming()
        return false
    }

    fun stopPriming() {
        val track = silentTrack ?: return
        silentTrack = null
        runCatching { track.stop() }
        runCatching { track.release() }
    }

    fun close() {
        stopPriming()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hasRequest)
            runCatching { manager.clearCommunicationDevice() }
        hasRequest = false
        val restore = previousMode
        previousMode = null
        if (restore != null) runCatching {
            if (manager.mode == AudioManager.MODE_IN_COMMUNICATION) manager.mode = restore
        }
    }
}


/** An earpiece-to-speaker transition must settle before the audible first syllable. */
internal class CallRouteStability {
    private var consecutive = 0
    fun sample(isRequestedOutput: Boolean): Boolean {
        if (!isRequestedOutput) consecutive = 0 else consecutive++
        return consecutive >= 5
    }
}
