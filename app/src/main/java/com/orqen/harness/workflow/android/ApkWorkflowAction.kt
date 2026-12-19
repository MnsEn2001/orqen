package com.orqen.harness.workflow.android

import com.orqen.harness.runtime.AndroidAction
import com.orqen.harness.workflow.WorkspaceWorkflow

/**
 * APK packaging is a shared transport, not permission for Android project automation.
 * This immutable plan is made before invoking any Gradle, installer or GitHub code.
 */
internal sealed interface ApkWorkflowAction {
    data object Unavailable : ApkWorkflowAction
    data object None : ApkWorkflowAction
    data class Cloud(val purpose: WorkspaceWorkflow.ApkPurpose) : ApkWorkflowAction
    data class Gradle(val task: String, val reuseArtifact: Boolean = false, val launchAfter: Boolean = false) : ApkWorkflowAction
    data object Install : ApkWorkflowAction
    data object Run : ApkWorkflowAction

    companion object {
        fun plan(workflow: WorkspaceWorkflow, action: AndroidAction, cloudOnly: Boolean): ApkWorkflowAction {
            val purpose = workflow.apkPurpose ?: return Unavailable
            return when (action) {
                AndroidAction.BUILD -> if (cloudOnly) Cloud(purpose) else Gradle("assembleDebug", reuseArtifact = true)
                AndroidAction.FORCE_BUILD -> if (cloudOnly) Cloud(purpose) else Gradle("assembleDebug")
                AndroidAction.BUILD_AND_RUN -> if (cloudOnly) Cloud(purpose)
                    else Gradle("assembleDebug", reuseArtifact = true, launchAfter = true)
                AndroidAction.CLEAN -> Gradle("clean")
                AndroidAction.INSTALL -> Install
                AndroidAction.RUN -> Run
                AndroidAction.NONE -> None
            }
        }
    }
}
