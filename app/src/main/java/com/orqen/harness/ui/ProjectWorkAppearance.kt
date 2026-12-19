package com.orqen.harness.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.orqen.harness.ui.theme.OrqenEmerald

internal data class ProjectWorkAppearance(
    val card: Color,
    val border: Color,
    val statusBackground: Color,
    val statusIcon: Color,
)

/** Only live work colors the card. Historical failures are visible, but never make a project red. */
internal fun projectWorkAppearance(status: ProjectWorkBadge?, colors: ColorScheme): ProjectWorkAppearance {
    val dark = colors.surface.luminance() < .45f
    val live = when (status) {
        ProjectWorkBadge.WORKING, ProjectWorkBadge.EDITING, ProjectWorkBadge.BUILDING,
        ProjectWorkBadge.TERMINAL, ProjectWorkBadge.VERIFYING -> true
        else -> false
    }
    val card = if (live) lerp(colors.surface, OrqenEmerald, if (dark) .10f else .055f) else colors.surface
    val border = if (live) lerp(colors.outlineVariant, OrqenEmerald, .22f) else colors.outlineVariant
    val icon = when (status) {
        ProjectWorkBadge.FAILED -> colors.error
        ProjectWorkBadge.WAITING_APPROVAL, ProjectWorkBadge.INTERRUPTED, ProjectWorkBadge.NEEDS_REVIEW ->
            if (dark) Color(0xFFF3BC63) else Color(0xFF865500)
        ProjectWorkBadge.QUEUED -> if (dark) Color(0xFF91B9E4) else Color(0xFF365F8B)
        ProjectWorkBadge.COMPLETED, null -> colors.onSurfaceVariant
        else -> if (dark) Color(0xFF6EE7B7) else Color(0xFF0A7655)
    }
    val statusBackground = if (live) lerp(card, OrqenEmerald, .06f) else lerp(card, colors.onSurface, .065f)
    return ProjectWorkAppearance(card, border, statusBackground, icon)
}
