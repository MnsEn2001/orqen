package com.orqen.harness.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class AccentPaletteTest {
    @Test fun rgbRoundTripsAndRejectsAlphaOrMalformedValues() {
        val pair = AccentPalette(0x0102A0, 0x0BAD00)
        assertEquals(pair, AccentPalette.decode(pair.encode()))
        assertEquals(0xABCDEF, AccentPalette.parseRgb("  #abcdef  "))
        listOf("#123", "11223344", "+ABCDE", "ABC EZ", "abcdex").forEach {
            assertNull(AccentPalette.parseRgb(it))
        }
        assertNull(AccentPalette.decode("AABBCC"))
        assertNull(AccentPalette.decode("AABBCC:EEFF00:112233"))
    }

    @Test fun customPaletteIsLegibleOnLightAndDarkSurfaces() {
        listOf(Color.White, Color.Black, rgb(0x507C4B), rgb(0xE3A283), rgb(0xAC4AB6)).forEach { color ->
            val dark = readableAccent(color, OrqenDarkSurface, OrqenDarkBackground, true)
            val light = readableAccent(color, Color.White, OrqenLight, false)
            assertTrue(contrastRatio(dark, OrqenDarkSurface) >= 4.5f)
            assertTrue(contrastRatio(dark, OrqenDarkBackground) >= 4.5f)
            assertTrue(contrastRatio(light, Color.White) >= 4.5f)
            assertTrue(contrastRatio(light, OrqenLight) >= 4.5f)
        }
    }
}
