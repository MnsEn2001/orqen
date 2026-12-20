package com.orqen.harness.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImeMotionTest {
    @Test fun hiddenKeyboardKeepsNaturalNavigationHeight() {
        assertEquals(104, imeBottomExtent(104, 0))
    }

    @Test fun partialKeyboardOverlapDoesNotJumpOrDoublePad() {
        assertEquals(104, imeBottomExtent(104, 40))
        assertEquals(104, imeBottomExtent(104, 104))
        assertEquals(105, imeBottomExtent(104, 105))
        assertEquals(320, imeBottomExtent(104, 320))
    }

    @Test fun openingAndClosingAreContinuousAtEveryPixel() {
        val opening = (0..420).map { imeBottomExtent(104, it) }
        assertTrue(opening.zipWithNext().all { (a, b) -> b - a in 0..1 })
        val closing = (420 downTo 0).map { imeBottomExtent(104, it) }
        assertEquals(opening.reversed(), closing)
    }

    @Test fun chatUsesTheFullKeyboardHeightFromTheFirstOpeningFrame() {
        val opening = (0..420).map { actual -> imeBottomExtent(104, imeOpeningExtent(actual, 420)) }
        assertEquals(setOf(420), opening.toSet())
    }

    @Test fun keyboardHidingAndMissingTargetUseActualInsets() {
        val frames = (420 downTo 0).map { actual -> imeOpeningExtent(actual, 0) }
        assertEquals((420 downTo 0).toList(), frames)
        assertEquals(104, imeBottomExtent(104, imeOpeningExtent(0, 0)))
        assertEquals(350, imeOpeningExtent(350, 270))
    }
}
