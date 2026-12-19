package com.orqen.harness.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler

internal fun voiceAudioModePermitsCapture(mode: Int, ownsCommunicationMode: Boolean): Boolean =
    mode == AudioManager.MODE_NORMAL ||
        (mode == AudioManager.MODE_IN_COMMUNICATION && ownsCommunicationMode)

/** Only explicit/normal turn boundaries open another platform recognition session. Idle doesn't retry. */
internal enum class VoiceListeningBoundary { USER_TAP, NEW_CALL, REPLY_FINISHED, BARGE_IN, STANDBY_WAKE_ONLY, IDLE, ENGINE_ERROR }
internal fun voiceListeningCanOpen(boundary: VoiceListeningBoundary): Boolean = when (boundary) {
    VoiceListeningBoundary.USER_TAP, VoiceListeningBoundary.NEW_CALL, VoiceListeningBoundary.REPLY_FINISHED,
    VoiceListeningBoundary.BARGE_IN, VoiceListeningBoundary.STANDBY_WAKE_ONLY -> true
    VoiceListeningBoundary.IDLE, VoiceListeningBoundary.ENGINE_ERROR -> false
}

/** Gates only Orqen audio. Never reads telephony records, changes volume or denies incoming calls. */
internal class VoiceAudioGuard(
    context: Context,
    handler: Handler,
    private val ownsCommunicationMode: () -> Boolean,
    private val onAudioLost: () -> Unit,
) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val mainExecutor = context.mainExecutor
    private val callbackHandler = handler
    private var focus: AudioFocusRequest? = null
    private var focusEpoch = 0L
    private var watching = false
    private val listener = AudioManager.OnModeChangedListener {
        // Read current mode rather than trusting a callback queued before an Orqen route transition.
        if (watching && !modeAllowed()) onAudioLost()
    }

    fun startWatching() {
        if (watching || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        watching = runCatching { manager.addOnModeChangedListener(mainExecutor, listener); true }.getOrDefault(false)
    }

    private fun modeAllowed() = runCatching {
        voiceAudioModePermitsCapture(manager.mode, ownsCommunicationMode())
    }.getOrDefault(false)

    fun acquire(): Boolean {
        if (!watching || !modeAllowed()) return false
        if (focus != null) return true
        val epoch = ++focusEpoch
        val wanted = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAcceptsDelayedFocusGain(false)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener({ change ->
                if (watching && focusEpoch == epoch && change < 0) onAudioLost()
            }, callbackHandler)
            .build()
        val granted = runCatching { manager.requestAudioFocus(wanted) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED }
            .getOrDefault(false)
        if (!granted) return false
        focus = wanted
        if (!modeAllowed()) { relinquish(); return false }
        return true
    }

    fun available() = watching && focus != null && modeAllowed()

    fun relinquish() {
        ++focusEpoch
        val previous = focus ?: return
        focus = null
        runCatching { manager.abandonAudioFocusRequest(previous) }
    }

    fun close() {
        val remove = watching
        watching = false
        relinquish()
        if (remove && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            runCatching { manager.removeOnModeChangedListener(listener) }
    }
}
