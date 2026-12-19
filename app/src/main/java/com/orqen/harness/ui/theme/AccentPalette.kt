package com.orqen.harness.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** RGB-only accents: transparency would make contrast dependent on the content behind an accent. */
data class AccentPalette(val primary: Int?, val secondary: Int?) {
    fun encode(): String = "${formatRgb(primary)}:${formatRgb(secondary)}"

    companion object {
        fun parseRgb(input: String): Int? =
            input.trim().removePrefix("#").takeIf { it.length == 6 && it.all { c -> c in "0123456789abcdefABCDEF" } }?.toInt(16)

        fun formatRgb(value: Int?): String = value?.let { "%06X".format(it) } ?: "default"

        fun decode(input: String?): AccentPalette? {
            val parts = input?.split(':') ?: return null
            if (parts.size != 2) return null
            if (parts.any { it != "default" && parseRgb(it) == null }) return null
            return AccentPalette(parseRgb(parts[0]), parseRgb(parts[1])).takeUnless { it.primary == null && it.secondary == null }
        }
    }
}

internal fun rgb(value: Int): Color = Color(value or 0xFF000000.toInt())

internal fun contrastRatio(a: Color, b: Color): Float {
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** Preserve the selected hue where possible; meet text contrast on both surface and background. */
internal fun readableAccent(raw: Color, surface: Color, background: Color, dark: Boolean): Color {
    val endpoint = if (dark) Color.White else Color.Black
    if (contrastRatio(raw, surface) >= 4.5f && contrastRatio(raw, background) >= 4.5f) return raw
    var low = 0f
    var high = 1f
    repeat(12) {
        val mid = (low + high) / 2
        val candidate = lerp(raw, endpoint, mid)
        if (contrastRatio(candidate, surface) >= 4.5f && contrastRatio(candidate, background) >= 4.5f) high = mid else low = mid
    }
    return lerp(raw, endpoint, high)
}
