package com.orqen.harness.ui

import com.orqen.harness.model.Project
import com.orqen.harness.model.ProjectKind

/** Repository setup is an explicit, project-owned operation, not an Android build lane. */
internal object ProjectRepositorySetupPolicy {
    fun newLocalOffer(project: Project, visible: Project?, hasRepository: Boolean): Boolean =
        project.kind == ProjectKind.PROJECT && !hasRepository &&
            visible?.let { it.id == project.id && it.rootPath == project.rootPath } == true

    fun target(
        dialogVisible: Boolean, pinned: Project?, primary: Project?, parallel: Project?,
        projects: List<Project>, deletingId: String?,
    ): Project? {
        if (!dialogVisible) return null
        // Legacy Build APK entry is deliberately main-workspace only. A setup picker is pinned
        // even when opened from Settings or while another workspace owns the primary agent.
        val requested = pinned ?: primary.takeIf { parallel == null } ?: return null
        if (requested.id == deletingId) return null
        return projects.firstOrNull { it.id == requested.id && it.rootPath == requested.rootPath }
    }
}

internal fun AppUiState.repositoryDialogProject(): Project? =
    ProjectRepositorySetupPolicy.target(cloudRepositoryDialogVisible, projectRepositorySetup, activeProject,
        readOnlyProject, projects, deletingProjectId)
