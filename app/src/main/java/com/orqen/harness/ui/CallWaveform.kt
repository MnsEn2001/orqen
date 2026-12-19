package com.orqen.harness.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.orqen.harness.R
import com.orqen.harness.voice.CallMicLevel
import com.orqen.harness.voice.CallMicLevels
import com.orqen.harness.voice.VoicePhase
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun CallWaveform(callId: String, phase: VoicePhase, status: Int) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(status), style = MaterialTheme.typography.labelMedium)
        if (phase == VoicePhase.LISTENING || phase == VoicePhase.STANDBY) {
            LiveMicBars(callId)
        } else {
            Bars { EMPTY_LEVELS }
            if (phase == VoicePhase.SPEAKING) Text(stringResource(R.string.call_playback_meter_unavailable),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** No second mic or audio buffering: each bar stores one smoothed recognizer RMS sample. */
internal class MicWaveWindow(private val callId: String, private val width: Int = 21) {
    private var lastSample = Long.MIN_VALUE
    private val liveLevels = FloatArray(width)

    fun accept(sample: CallMicLevel, now: Long): Boolean {
        if (sample.sessionId != callId || sample.sampledAt <= lastSample ||
            now - sample.sampledAt !in 0..250 || !sample.level.isFinite()) return false
        lastSample = sample.sampledAt
        liveLevels.copyInto(liveLevels, 0, 1, width)
        liveLevels[width - 1] = sample.level.coerceIn(0f, 1f)
        return true
    }

    fun snapshot(): FloatArray = liveLevels.copyOf()

    fun decline(): Boolean {
        var showing = false
        for (idx in liveLevels.indices) {
            liveLevels[idx] = (liveLevels[idx] * .65f).takeIf { it >= .02f } ?: 0f
            showing = showing || liveLevels[idx] != 0f
        }
        return showing
    }

    fun clear() {
        liveLevels.fill(0f)
        lastSample = Long.MIN_VALUE
    }
}

private const val BAR_COUNT = 21
private val EMPTY_LEVELS = FloatArray(BAR_COUNT)

@Composable
private fun LiveMicBars(callId: String, modifier: Modifier = Modifier.widthIn(max = 290.dp).fillMaxWidth().height(44.dp)) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val frame = remember(callId) { mutableStateOf(EMPTY_LEVELS) }
    LaunchedEffect(lifecycle, callId) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val window = MicWaveWindow(callId, BAR_COUNT)
            try {
                CallMicLevels.levels.collectLatest { sample ->
                    if (sample == null || sample.sessionId != callId) {
                        window.clear()
                        frame.value = EMPTY_LEVELS
                    } else if (window.accept(sample, SystemClock.elapsedRealtime())) {
                        frame.value = window.snapshot()
                        delay(240L)
                        while (window.decline()) {
                            frame.value = window.snapshot()
                            delay(40L)
                        }
                        frame.value = EMPTY_LEVELS
                    }
                }
            } finally { frame.value = EMPTY_LEVELS }
        }
    }
    Bars(modifier) { frame.value }
}

@Composable
private fun Bars(modifier: Modifier = Modifier.widthIn(max = 290.dp).fillMaxWidth().height(44.dp), readLevels: () -> FloatArray) {
    val tint = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        // The latest sample is the rightmost bar; all other bars are older measurements.
        val levels = readLevels()
        val step = size.width / (levels.size + 1)
        val stroke = minOf(4.dp.toPx(), step * .55f)
        for (index in levels.indices) {
            val amplitude = levels[index]
            val height = stroke + (size.height - 2 * stroke) * amplitude
            val x = (index + 1) * step
            drawLine(tint.copy(alpha = .41f + amplitude * .59f),
                Offset(x, (size.height - height) / 2), Offset(x, (size.height + height) / 2),
                strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

/** Same session-bound microphone meter, not a second recorder or playback approximation. */
@Composable
internal fun CapsuleCallWaveform(callId: String, phase: VoicePhase, muted: Boolean) {
    val modifier = Modifier.width(38.dp).height(16.dp)
    if (!muted && (phase == VoicePhase.LISTENING || phase == VoicePhase.STANDBY))
        LiveMicBars(callId, modifier)
    else Bars(modifier) { EMPTY_LEVELS }
}
