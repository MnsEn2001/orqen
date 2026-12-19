package com.orqen.harness.ui

import com.orqen.harness.model.Project
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.util.UUID

internal fun provisionedWorkspacePath(filesDir: File, id: String): File {
    require(UUID.fromString(id).toString() == id)
    return File(filesDir, "workspaces/$id")
}

private fun prepareProvisionedWorkspace(filesDir: File, id: String): File =
    provisionedWorkspacePath(filesDir, id).also { target ->
        val parent = target.toPath().parent
        if (!Files.exists(parent, NOFOLLOW_LINKS)) Files.createDirectories(parent)
        check(Files.isDirectory(parent, NOFOLLOW_LINKS))
    }

/** Provision a fresh UUID directory; never reuse/clean another project's directory. */
internal fun reserveProvisionedWorkspace(filesDir: File, id: String): File =
    prepareProvisionedWorkspace(filesDir, id).also { Files.createDirectory(it.toPath()) }

/** Move a completed, private staging tree without replacing a workspace on collision. */
internal fun publishStagedWorkspace(filesDir: File, id: String, staging: File) {
    val target = prepareProvisionedWorkspace(filesDir, id)
    check(Files.isDirectory(staging.toPath(), NOFOLLOW_LINKS))
    Files.move(staging.toPath(), target.toPath())
}

/** Serialize imports with each other, not with existing project work. */
internal fun AppUiState.workspaceImportInProgress(): Boolean =
    projectImporting || gitCloneRunning || pendingZipProjectType != null

/** Resolve a just-finished import against the current list, not the list at download start. */
internal fun distinctProvisionedProject(candidate: Project, existing: List<Project>): Project {
    require(existing.none { it.id == candidate.id })
    val usedSlugs = existing.mapTo(mutableSetOf()) { it.slug }
    if (candidate.slug !in usedSlugs) return candidate
    val base = candidate.slug.take(48).trimEnd('-')
    val available = generateSequence(2) { it + 1 }.map { "$base-$it" }.first { it !in usedSlugs }
    return candidate.copy(slug = available)
}

/** A background import can publish its card without switching a chat the user opened meanwhile. */
internal fun AppUiState.canRevealProvisionedProject(): Boolean = !workspaceVisible && readOnlyProject == null
