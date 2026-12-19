package com.orqen.harness.voice

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal fun normalizedRms(rms: Float): Float =
    if (!rms.isFinite()) 0f else ((rms + 2f) / 14f).coerceIn(0f, 1f)

internal fun smoothCallLevel(previous: Float, next: Float): Float =
    previous + (next - previous) * if (next > previous) .65f else .26f

internal data class CallMicLevel(val sessionId: String, val level: Float, val sampledAt: Long)

/** Existing recognizer callbacks only. No extra AudioRecord, raw stream or transcript state. */
internal object CallMicLevels {
    private val mutable = MutableStateFlow<CallMicLevel?>(null)
    val levels = mutable.asStateFlow()

    fun sample(id: String, rms: Float, now: Long = SystemClock.elapsedRealtime()) {
        val previous = mutable.value?.takeIf { it.sessionId == id }
        if (previous != null && now - previous.sampledAt in 0..46) return
        mutable.value = CallMicLevel(id, smoothCallLevel(
            previous?.level?.takeIf { now - previous.sampledAt in 0..250 } ?: 0f, normalizedRms(rms),
        ), now)
    }

    fun clear(id: String) {
        if (mutable.value?.sessionId == id) mutable.value = null
    }
}
