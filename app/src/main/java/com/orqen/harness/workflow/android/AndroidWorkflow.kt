package com.orqen.harness.workflow.android

import com.orqen.harness.runtime.WorkspaceBuildLane.Route
import com.orqen.harness.workflow.packaging.GradleApkTarget
import java.io.File

/** An Android application owns APK compilation, download and Android-specific source repair. */
internal object AndroidWorkflow {
    const val guidance = "Android app workspace: use the selected Gradle application and its Android build workflow. " +
        "Web pages and game assets inside this workspace are ordinary project files, not the primary build target."

    fun inspect(root: File): Route.Android = Route.Android(GradleApkTarget.isAvailable(root))
}
