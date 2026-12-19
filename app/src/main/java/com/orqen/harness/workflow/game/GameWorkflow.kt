package com.orqen.harness.workflow.game

import com.orqen.harness.runtime.GameProjectMarkers
import com.orqen.harness.runtime.GameProjectProfile
import com.orqen.harness.runtime.WebsiteProjectMarkers
import com.orqen.harness.runtime.WorkspaceBuildLane.Route
import com.orqen.harness.workflow.packaging.GradleApkTarget
import java.io.File

/** Godot, browser games and explicitly packaged games are all owned by the game workflow. */
internal object GameWorkflow {
    const val defaultGuidance = "Game workspace: preserve the existing engine and use its game checks or export tools. " +
        "Do not create a mobile app or an Android workflow to verify the game."

    fun inspect(root: File, gameApkId: String?): Route.Game {
        val godot = GameProjectMarkers.hasGodotEntry(root)
        val exportRequested = !godot && (!gameApkId.isNullOrBlank() ||
            GameProjectMarkers.detect(root, includeNested = false) == GameProjectProfile.ANDROID_WEB)
        return Route.Game(godot, !godot && hasBrowserFiles(root),
            exportRequested && GradleApkTarget.isAvailable(root))
    }

    fun hasBrowserPreview(root: File): Boolean =
        !GameProjectMarkers.hasGodotEntry(root) && hasBrowserFiles(root)

    private fun hasBrowserFiles(root: File): Boolean =
        GameProjectMarkers.browserEntry(root) != null || WebsiteProjectMarkers.detect(root, includeNested = false)

    fun guidance(root: File): String? =
        GameProjectMarkers.detect(root, includeNested = false)?.guidance() ?: defaultGuidance
}
