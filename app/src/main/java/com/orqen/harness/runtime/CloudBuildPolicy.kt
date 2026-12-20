package com.orqen.harness.runtime

import android.content.Context
import com.orqen.harness.data.AppPreferences
import com.orqen.harness.model.ProjectType
import java.io.File
import com.orqen.harness.cloud.CloudBuildStore
import com.orqen.harness.cloud.SharedPreferencesCloudBuildStorage

/**
 * Global policy helper for the "Build with GitHub Actions only" setting.
 *
 * Only the Android app lane inherits this setting. Other workspace types use their own tools.
 */
object CloudBuildPolicy {
    fun isBuildOnlyEnabled(context: Context, projectId: String? = null): Boolean =
        runCatching { CloudBuildStore(SharedPreferencesCloudBuildStorage(context)).buildOnlyEnabledFor(projectId) }.getOrDefault(false)

    internal fun lane(context: Context, projectId: String, root: File): WorkspaceBuildLane {
        val project = AppPreferences(context).loadProjects().firstOrNull { it.id == projectId }
        return WorkspaceBuildLane.inspect(project?.type ?: ProjectType.GENERAL, root,
            project?.typeExplicitlySelected == true)
    }

    internal const val MANDATORY_DIRECTIVE: String = """
<github_actions_build_only>
GitHub Actions is the selected build route for this Android app.
1. NEVER build an APK locally on this phone. Do NOT run `gradle`, `./gradlew`, `assembleDebug`, `assembleRelease`, or any local Android Gradle build command under any circumstances. Never decide on your own to bypass this rule.
2. Leave publishing, Actions monitoring and APK download to Orqen's build manager after coding. Do not push, dispatch CI, or claim that an APK was built just because edits finished.
3. PER-PROJECT SIGNING KEY: Always preserve each project's existing signing key / keystore configuration on GitHub Actions. Never replace, regenerate, or overwrite a project's signing key when rebuilding, so every APK remains update-compatible with previous installs.
4. After successful source edits and inspection, use a final "Build APK" checklist step for compilation. Leave this step for the build manager; do not keep retrying unavailable local Kotlin/Gradle checks. Report UI/device limitations separately; compiling an APK does not prove UI or device behavior. If the owner requires real runtime testing, keep that distinct and do not mark it done from a build.
5. Orqen reports the build result and verifies the artifact separately.
</github_actions_build_only>
"""
}
