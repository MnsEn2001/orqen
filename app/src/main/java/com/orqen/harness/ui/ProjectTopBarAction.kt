package com.orqen.harness.ui

import com.orqen.harness.model.Project
import com.orqen.harness.model.ProjectType

enum class ProjectTopBarAction { ANDROID_APK, WEBSITE, GODOT_GAME, APK_GAME, WEB_GAME, NO_GAME_TARGET }

/**
 * The saved category owns the icon. Detection selects a runner within Game or supplies a
 * fallback for uncategorized legacy workspaces; it never replaces a selected category.
 */
internal fun projectTopBarAction(
    project: Project?,
    androidDetected: Boolean,
    godotDetected: Boolean,
    webDetected: Boolean,
): ProjectTopBarAction? = when (project?.type) {
    ProjectType.ANDROID -> if (!project.typeExplicitlySelected && godotDetected)
        ProjectTopBarAction.GODOT_GAME else ProjectTopBarAction.ANDROID_APK
    ProjectType.WEBSITE -> ProjectTopBarAction.WEBSITE
    ProjectType.GAME -> when {
        godotDetected -> ProjectTopBarAction.GODOT_GAME
        androidDetected -> ProjectTopBarAction.APK_GAME
        webDetected -> ProjectTopBarAction.WEB_GAME
        else -> ProjectTopBarAction.NO_GAME_TARGET
    }
    ProjectType.GENERAL -> when {
        project.typeExplicitlySelected -> null
        godotDetected -> ProjectTopBarAction.GODOT_GAME
        androidDetected -> ProjectTopBarAction.ANDROID_APK
        webDetected -> ProjectTopBarAction.WEBSITE
        else -> null
    }
    null -> null
}

/** Authoritative projection after inspection; the compatibility overload is only a loading fallback. */
internal fun com.orqen.harness.workflow.WorkspaceWorkflow.topBarAction(): ProjectTopBarAction? =
    when (route) {
        is com.orqen.harness.runtime.WorkspaceBuildLane.Route.Android -> ProjectTopBarAction.ANDROID_APK
        is com.orqen.harness.runtime.WorkspaceBuildLane.Route.Game -> when {
            targets.godot -> ProjectTopBarAction.GODOT_GAME
            targets.apk -> ProjectTopBarAction.APK_GAME
            targets.browser -> ProjectTopBarAction.WEB_GAME
            else -> ProjectTopBarAction.NO_GAME_TARGET
        }
        com.orqen.harness.runtime.WorkspaceBuildLane.Route.Website -> ProjectTopBarAction.WEBSITE
        else -> null
    }
