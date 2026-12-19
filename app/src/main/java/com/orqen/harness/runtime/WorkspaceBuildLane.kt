package com.orqen.harness.runtime

import com.orqen.harness.workflow.WorkspaceWorkflow
import com.orqen.harness.workflow.android.AndroidWorkflow
import com.orqen.harness.workflow.game.GameWorkflow
import com.orqen.harness.workflow.packaging.GradleApkTarget
import com.orqen.harness.workflow.website.WebsiteWorkflow
import com.orqen.harness.model.ProjectType
import java.io.File

/** Selects one workflow for the selected workspace root, not for the entire repository. */
internal enum class WorkspaceBuildLane(val routeId: String) {
    ANDROID("android-app"), GAME("game"), WEBSITE("website"), GENERAL("general");

    val workflowGuidance: String?
        get() = when (this) {
            ANDROID -> AndroidWorkflow.guidance
            GAME -> GameWorkflow.defaultGuidance
            WEBSITE -> WebsiteWorkflow.guidance
            else -> null
        }

    data class Targets(val apk: Boolean, val godot: Boolean, val browser: Boolean)

    /** Build entry points owned by the primary lane. A game APK is an export capability,
     * not an Android application capability, even when both delegate to Gradle to package. */
    interface Route {
        val targets: Targets get() = Targets(apk = false, godot = false, browser = false)

        data class Android(val apkAvailable: Boolean) : Route {
            override val targets get() = Targets(apk = apkAvailable, godot = false, browser = false)
        }
        data class Game(val godot: Boolean, val browserPreview: Boolean, val apkExport: Boolean) : Route {
            override val targets get() = Targets(apk = apkExport, godot = godot, browser = browserPreview)
        }
        data object Website : Route {
            override val targets get() = Targets(apk = false, godot = false, browser = true)
        }
        data object General : Route
    }

    /** Typed application registry, not a loader for arbitrary project-supplied code. */
    internal class Registry private constructor(
        private val handlers: Map<String, (File, String?) -> Route>,
    ) {
        constructor() : this(emptyMap())

        fun register(id: String, handler: (File, String?) -> Route): Registry {
            require(id.matches(Regex("[a-z][a-z0-9-]{0,39}")) && id !in handlers)
            return Registry(handlers + (id to handler))
        }

        fun resolve(id: String, root: File, gameApkId: String? = null): Route =
            handlers[id]?.invoke(root, gameApkId) ?: Route.General
    }

    companion object {
        fun inspect(type: ProjectType, root: File, explicitlySelected: Boolean = false): WorkspaceBuildLane =
            when (type) {
                ProjectType.GAME -> GAME
                ProjectType.WEBSITE -> WEBSITE
                ProjectType.ANDROID -> if (!explicitlySelected && GameProjectMarkers.hasGodotEntry(root) &&
                    !canBuildAndroid(root)) GAME else ANDROID
                ProjectType.GENERAL -> when {
                    explicitlySelected -> GENERAL
                    GameProjectMarkers.hasGodotEntry(root) ||
                        GameProjectMarkers.detect(root, includeNested = false) == GameProjectProfile.ANDROID_WEB -> GAME
                    canBuildAndroid(root) -> ANDROID
                    GameProjectMarkers.detect(root, includeNested = false) != null -> GAME
                    WebsiteProjectMarkers.detect(root, includeNested = false) -> WEBSITE
                    else -> GENERAL
                }
            }

        private val workflows = Registry()
            .register(ANDROID.routeId) { root, _ -> AndroidWorkflow.inspect(root) }
            .register(GAME.routeId, GameWorkflow::inspect)
            .register(WEBSITE.routeId) { _, _ -> WebsiteWorkflow.inspect() }

        internal fun routeFor(lane: WorkspaceBuildLane, root: File, gameApkId: String?): Route =
            workflows.resolve(lane.routeId, root, gameApkId)

        fun route(type: ProjectType, root: File, explicitlySelected: Boolean, gameApkId: String?): Route =
            WorkspaceWorkflow.resolve(type, root, explicitlySelected, gameApkId).route

        fun targets(type: ProjectType, root: File, explicitlySelected: Boolean, gameApkId: String?): Targets =
            route(type, root, explicitlySelected, gameApkId).targets

        /** Only a real Android application, never a game export, can auto-build as an Android app. */
        fun supportsAutomaticAndroidBuild(type: ProjectType, root: File, explicitlySelected: Boolean): Boolean =
            WorkspaceWorkflow.resolve(type, root, explicitlySelected, null).mayAutoBuildAndroid

        fun hasBrowserTarget(lane: WorkspaceBuildLane, root: File): Boolean =
            lane == WEBSITE || lane == GAME && GameWorkflow.hasBrowserPreview(root)

        fun canBuildAndroid(root: File): Boolean = GradleApkTarget.isAvailable(root)

        fun allowsAndroidApk(lane: WorkspaceBuildLane, explicitGameApk: Boolean): Boolean =
            lane == ANDROID || lane == GAME && explicitGameApk
    }
}
