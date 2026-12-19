package com.orqen.harness.ui

import com.orqen.harness.model.Project
import java.nio.file.Files
import java.nio.file.FileAlreadyExistsException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceProvisioningTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun importBusyOnlyWhenAnotherImportOwnsTheFlow() {
        val active = Project(name = "Active", description = "", language = "")
        val background = AppUiState(activeProject = active, isRunning = true,
            projectTerminalRunning = true, androidBuildRunning = true, cloudBuildRunning = true)
        assertFalse(background.workspaceImportInProgress())
        assertTrue(background.canRevealProvisionedProject())
        assertTrue(background.copy(gitCloneRunning = true).workspaceImportInProgress())
        assertTrue(background.copy(projectImporting = true).workspaceImportInProgress())
        assertTrue(background.copy(pendingZipProjectType = PendingZipProjectType(active.id, "a.zip", emptySet()))
            .workspaceImportInProgress())
        assertFalse(background.copy(workspaceVisible = true).canRevealProvisionedProject())
        assertFalse(background.copy(readOnlyProject = active).canRevealProvisionedProject())
    }

    @Test fun separateWorkspaceAndFinalSlugEvenWhenAnotherProjectTakesTheNameDuringClone() {
        val inFlight = Project(name = "Store", description = "GitHub · org/store", language = "Kotlin")
        val other = Project(name = "Store", description = "", language = "Kotlin")
        val firstRoot = reserveProvisionedWorkspace(tmp.root, other.id)
        firstRoot.resolve("preserve.txt").writeText("existing agent work")
        val importRoot = reserveProvisionedWorkspace(tmp.root, inFlight.id)
        importRoot.resolve("preserve.txt").writeText("cloned file")
        val publication = distinctProvisionedProject(inFlight, listOf(other, other.copy(id = "old", slug = "store-2")))
        assertEquals("store-3", publication.slug)
        assertEquals(inFlight.id, publication.id)
        assertEquals(importRoot, provisionedWorkspacePath(tmp.root, publication.id))
        assertEquals("existing agent work", firstRoot.resolve("preserve.txt").readText())
        assertEquals("cloned file", importRoot.resolve("preserve.txt").readText())
        assertTrue(runCatching { reserveProvisionedWorkspace(tmp.root, other.id) }.exceptionOrNull() is FileAlreadyExistsException)
        assertTrue(runCatching { distinctProvisionedProject(other, listOf(other)) }.isFailure)
        val staging = tmp.newFolder("staged")
        staging.resolve("control.txt").writeText("zip import")
        assertTrue(runCatching { publishStagedWorkspace(tmp.root, other.id, staging) }.isFailure)
        assertEquals("existing agent work", firstRoot.resolve("preserve.txt").readText())
        val zipId = Project(name = "Zip", description = "", language = "").id
        publishStagedWorkspace(tmp.root, zipId, staging)
        assertEquals("zip import", provisionedWorkspacePath(tmp.root, zipId).resolve("control.txt").readText())
        assertFalse(staging.exists())
    }

    @Test fun workspaceReservationRejectsTraversalAndSymlinkedParent() {
        val outside = tmp.newFolder("outside")
        val project = Project(name = "Game", description = "", language = "")
        assertTrue(runCatching { provisionedWorkspacePath(tmp.root, "../outside") }.isFailure)
        Files.createSymbolicLink(tmp.root.toPath().resolve("workspaces"), outside.toPath())
        assertTrue(runCatching { reserveProvisionedWorkspace(tmp.root, project.id) }.isFailure)
        assertFalse(outside.resolve(project.id).exists())
    }
}
