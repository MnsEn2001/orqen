package com.orqen.harness.ui

import android.os.SystemClock
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.voice.*
import kotlinx.coroutines.delay

internal fun VoiceCallView?.globalCallOnly(): VoiceCallView? = this?.takeIf { it.owner == GLOBAL_CALL }

internal fun callStatusLabel(active: VoiceCallView?): Int {
    if (active?.micMuted == true) return R.string.call_capsule_muted
    return when (active?.phase) {
        VoicePhase.STARTING -> active.notice ?: R.string.call_starting
        VoicePhase.LISTENING -> R.string.voice_listening
        VoicePhase.STANDBY -> R.string.call_standby
        VoicePhase.THINKING -> R.string.call_thinking
        VoicePhase.CHECKING -> R.string.call_checking_lookup
        VoicePhase.SPEAKING -> R.string.call_speaking
        VoicePhase.PAUSED -> R.string.call_paused
        null -> R.string.call_ready
    }
}

internal fun callCapsulePosition(current: Float, drag: Float, travel: Float): Float =
    if (travel <= 0f || !travel.isFinite() || !drag.isFinite()) current
    else (current + drag / travel).coerceIn(0f, 1f)

@Composable
internal fun GlobalCallCapsule(call: VoiceCallView, modifier: Modifier = Modifier, onReveal: () -> Unit) {
    val elapsed by produceState(0L, call.id) {
        while (true) {
            value = (SystemClock.elapsedRealtime() - call.startedAt).coerceAtLeast(0) / 1000
            delay(1000)
        }
    }
    var horizontal by rememberSaveable { mutableStateOf(1f) }
    var vertical by rememberSaveable { mutableStateOf(.16f) }
    var heightPx by remember { mutableIntStateOf(0) }
    val moveLabel = stringResource(R.string.call_move_capsule)
    BoxWithConstraints(
        modifier.safeDrawingPadding().padding(8.dp),
        contentAlignment = AbsoluteAlignment.TopLeft,
    ) {
        // If split screen/IME leave no safe touch area, the existing call
        // panel and notification still control the active call.
        if (maxWidth < 48.dp || maxHeight < 48.dp) return@BoxWithConstraints
        val width = maxWidth.coerceAtMost(204.dp)
        val density = LocalDensity.current
        val height = with(density) { if (heightPx == 0) 48.dp else heightPx.toDp() }
        val travelX = maxWidth - width
        val travelY = (maxHeight - height).coerceAtLeast(0.dp)
        val pixelsX = with(density) { travelX.toPx() }
        val pixelsY = with(density) { travelY.toPx() }
        Surface(
            onClick = onReveal,
            modifier = Modifier.absoluteOffset(x = travelX * horizontal, y = travelY * vertical)
                .width(width).heightIn(min = 48.dp, max = maxHeight)
                .onSizeChanged { heightPx = it.height }
                .pointerInput(pixelsX, pixelsY) {
                    detectDragGestures { change, delta ->
                        change.consume()
                        horizontal = callCapsulePosition(horizontal, delta.x, pixelsX)
                        vertical = callCapsulePosition(vertical, delta.y, pixelsY)
                    }
                }
                .semantics {
                    customActions = listOf(CustomAccessibilityAction(moveLabel) {
                        horizontal = if (horizontal >= .5f) 0f else 1f
                        // Provide a usable vertical move when the window has no horizontal travel.
                        if (pixelsX <= 0f) vertical = if (vertical >= .5f) 0f else 1f
                        true
                    })
                },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            shadowElevation = 4.dp,
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (call.micMuted) Icons.Default.MicOff else Icons.Default.Call, null, Modifier.size(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.call_capsule_title), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(callStatusLabel(call)), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                }
                CapsuleCallWaveform(call.id, call.phase, call.micMuted)
                Text("%02d:%02d".format(elapsed / 60, elapsed % 60),
                    maxLines = 1, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
