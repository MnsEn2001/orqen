package com.orqen.harness.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectWorkAppearanceTest {
    private val themes = listOf(lightColorScheme(), darkColorScheme())

    @Test fun failedWorkHasTheSameNeutralCardAsIdleButKeepsAnErrorIcon() {
        themes.forEach { theme ->
            val idle = projectWorkAppearance(null, theme)
            val failed = projectWorkAppearance(ProjectWorkBadge.FAILED, theme)
            assertEquals(idle.card, failed.card)
            assertEquals(idle.border, failed.border)
            assertEquals(idle.statusBackground, failed.statusBackground)
            assertEquals(theme.error, failed.statusIcon)
        }
    }

    @Test fun onlyLiveWorkColorsTheCard() {
        val live = setOf(ProjectWorkBadge.WORKING, ProjectWorkBadge.EDITING, ProjectWorkBadge.BUILDING,
            ProjectWorkBadge.TERMINAL, ProjectWorkBadge.VERIFYING)
        themes.forEach { theme ->
            ProjectWorkBadge.entries.forEach { status ->
                val appearance = projectWorkAppearance(status, theme)
                if (status in live) assertNotEquals(status.name, theme.surface, appearance.card)
                else assertEquals(status.name, theme.surface, appearance.card)
            }
        }
    }

    @Test fun statusTextIsReadableOnDefaultLightAndDarkThemes() {
        themes.forEach { theme ->
            val text = theme.onSurface.luminance()
            ProjectWorkBadge.entries.forEach { status ->
                val bg = projectWorkAppearance(status, theme).statusBackground.luminance()
                assertTrue(status.name, (maxOf(text, bg) + .05f) / (minOf(text, bg) + .05f) >= 4.5f)
            }
        }
    }
}
