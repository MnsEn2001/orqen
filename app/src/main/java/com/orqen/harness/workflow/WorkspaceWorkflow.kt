package com.orqen.harness.workflow

import com.orqen.harness.model.Project
import com.orqen.harness.model.ProjectType
import com.orqen.harness.runtime.WorkspaceBuildLane
import java.io.File

/**
 * Saved category and selected folder belong to the project, not to its chat or currently visible UI.
 * Compare this binding again before applying an asynchronous result. This is not a permission token.
 */
internal data class WorkspaceWorkflowBinding(
    val projectId: String,
    val relativeRoot: String,
    val category: ProjectType,
    val explicitCategory: Boolean,
    val gameApkId: String?,
) {
    constructor(project: Project) : this(project.id, project.rootPath, project.type,
        project.typeExplicitlySelected, project.gameApkApplicationId)

    fun matches(project: Project?): Boolean = project != null && this == WorkspaceWorkflowBinding(project)

    fun resolve(root: File): WorkspaceWorkflow = WorkspaceWorkflow.resolve(category, root, explicitCategory, gameApkId)
}

/**
 * One primary workflow per workspace; the target snapshot is local to the supplied root.
 * The meaningful operation (Android build vs. game APK export vs. verification) is retained even
 * when the game and Android implementations share the underlying APK toolchain.
 */
internal data class WorkspaceWorkflow(val lane: WorkspaceBuildLane, val route: WorkspaceBuildLane.Route) {
    val targets get() = route.targets
    val mayAutoBuildAndroid get() = apkPurpose == ApkPurpose.ANDROID_APP
    val apkPurpose: ApkPurpose? get() = when (val resolved = route) {
        is WorkspaceBuildLane.Route.Android -> ApkPurpose.ANDROID_APP.takeIf { lane == WorkspaceBuildLane.ANDROID && resolved.apkAvailable }
        is WorkspaceBuildLane.Route.Game -> ApkPurpose.GAME_EXPORT.takeIf { lane == WorkspaceBuildLane.GAME && resolved.apkExport }
        else -> null
    }
    val mayVerifyGodot get() = lane == WorkspaceBuildLane.GAME && targets.godot
    val mayPreviewInBrowser get() = targets.browser

    fun guidance(root: File): String? = when (lane) {
        WorkspaceBuildLane.GAME -> com.orqen.harness.workflow.game.GameWorkflow.guidance(root)
        else -> lane.workflowGuidance
    }

    enum class ApkPurpose { ANDROID_APP, GAME_EXPORT }

    companion object {
        fun resolve(type: ProjectType, root: File, explicit: Boolean, gameApkId: String?): WorkspaceWorkflow {
            val lane = WorkspaceBuildLane.inspect(type, root, explicit)
            return forLane(lane, root, gameApkId)
        }

        /** Reinspect capabilities for a later operation but never reclassify the task mid-turn. */
        fun forLane(lane: WorkspaceBuildLane, root: File, gameApkId: String? = null) =
            WorkspaceWorkflow(lane, WorkspaceBuildLane.routeFor(lane, root, gameApkId))
    }
}
