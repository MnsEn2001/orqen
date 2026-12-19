package com.orqen.harness.workflow.website

import com.orqen.harness.runtime.WorkspaceBuildLane.Route

/** Browser preview is a web operation; APK/signing and Godot runners are never prerequisites. */
internal object WebsiteWorkflow {
    const val guidance = "Website workspace: use the existing web toolchain, scripts, browser preview and tests. " +
        "Do not create an Android app or run an APK build."

    fun inspect(): Route = Route.Website
}
