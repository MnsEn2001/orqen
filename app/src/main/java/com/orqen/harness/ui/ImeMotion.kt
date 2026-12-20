package com.orqen.harness.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.constrainHeight

/** Read the animated inset in measure, not in composition of a whole screen.
 * The navigation remains measured at its natural size behind the IME. The scaffold's content
 * avoids exactly max(bar, IME), with no disappearing/reappearing bar height jump or double padding.
 * The Central Chat tab may reserve the final keyboard height immediately on open instead.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImeOccludedBottomBar(snapOnKeyboardOpen: Boolean = false, content: @Composable () -> Unit) {
    val ime = WindowInsets.ime
    val target = if (snapOnKeyboardOpen) WindowInsets.imeAnimationTarget else null
    val density = LocalDensity.current
    val contentInset = remember(ime, target, density) {
        derivedStateOf {
            imeOpeningExtent(current = ime.getBottom(density), openingTarget = target?.getBottom(density) ?: 0)
        }
    }
    Layout(
        content = { Box(Modifier.fillMaxWidth()) { content() } },
        modifier = Modifier.fillMaxWidth().clipToBounds(),
    ) { measurables, constraints ->
        val bar = measurables.single().measure(constraints.copy(minHeight = 0))
        val height = constraints.constrainHeight(imeBottomExtent(bar.height, contentInset.value))
        layout(bar.width, height) {
            bar.placeRelative(0, height - bar.height)
        }
    }
}

internal fun imeBottomExtent(navigationHeight: Int, imeHeight: Int): Int =
    maxOf(0, navigationHeight, imeHeight)

/**
 * Jump directly to the platform's known opening height. With a zero target (closing,
 * floating IME, or no target provided), follow the actual inset instead; never move
 * below a keyboard still visible even if its target shrinks.
 */
internal fun imeOpeningExtent(current: Int, openingTarget: Int): Int =
    maxOf(0, current, openingTarget)

/** For the few controls that truly depend on keyboard visibility, invalidate only on a
 * visible/hidden transition, not on each animated pixel of the IME. */
@Composable
internal fun rememberImeVisible(): State<Boolean> {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    return remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
}
