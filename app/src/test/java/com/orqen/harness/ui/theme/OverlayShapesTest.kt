package com.orqen.harness.ui.theme

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayShapesTest {
    @Test
    fun menusAndPanelsUseModerateRoundedCornersInBothLayoutDirections() {
        val density = Density(1f)
        for (direction in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
            val menu = OrqenShapes.extraSmall.createOutline(Size(210f, 160f), direction, density)
            val panel = OrqenShapes.extraLarge.createOutline(Size(330f, 620f), direction, density)
            assertTrue(menu is Outline.Rounded)
            assertTrue(panel is Outline.Rounded)
            val menuCorner = (menu as Outline.Rounded).roundRect.topLeftCornerRadius.x
            val panelRect = (panel as Outline.Rounded).roundRect
            assertTrue(menuCorner in 8f..12f)
            assertTrue(panelRect.topLeftCornerRadius.x in 16f..20f)
            assertEquals(panelRect.topLeftCornerRadius.x, panelRect.bottomRightCornerRadius.x, 0f)
        }
    }
}
