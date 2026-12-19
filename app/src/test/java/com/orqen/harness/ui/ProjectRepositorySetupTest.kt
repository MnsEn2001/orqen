package com.orqen.harness.ui

import com.orqen.harness.model.Project
import com.orqen.harness.model.ProjectKind
import com.orqen.harness.model.ProjectType
import org.junit.Assert.*
import org.junit.Test

class ProjectRepositorySetupTest {
    private fun project(id: String, type: ProjectType, root: String = ""): Project =
        Project(id = id, name = id, description = "", language = "", rootPath = root, type = type)

    @Test fun everySelectedProjectTypeCanOfferSetupWithoutCheckingBuildModeOrAuth() {
        for (type in ProjectType.entries) {
            val imported = project("import", type, "selected/root")
            assertTrue("ZIP type $type", ProjectRepositorySetupPolicy.newLocalOffer(imported, imported, false))
        }
    }

    @Test fun skipsAlreadyLinkedScratchAndUnseenWorkspace() {
        val p = project("p", ProjectType.ANDROID)
        assertFalse(ProjectRepositorySetupPolicy.newLocalOffer(p, p, true))
        val scratch = p.copy(kind = ProjectKind.QUICK_PROJECT)
        assertFalse(ProjectRepositorySetupPolicy.newLocalOffer(scratch, scratch, false))
        assertFalse(ProjectRepositorySetupPolicy.newLocalOffer(p, null, false))
        assertFalse(ProjectRepositorySetupPolicy.newLocalOffer(p, p.copy(rootPath = "other"), false))
    }

    @Test fun importedSecondaryOwnsPromptWhilePrimaryKeepsWorking() {
        val primary = project("primary", ProjectType.ANDROID)
        val imported = project("new-project", ProjectType.WEBSITE)
        assertEquals(imported, ProjectRepositorySetupPolicy.target(
            true, imported, primary, imported, listOf(primary, imported), null,
        ))
    }

    @Test fun settingsCanPickAProjectWithoutAnOpenWorkspace() {
        val p = project("game-project", ProjectType.GAME)
        assertEquals(p, ProjectRepositorySetupPolicy.target(true, p, null, null, listOf(p), null))
    }

    @Test fun staleOrMissingTargetAndClosedDialogCannotResolve() {
        val p = project("p", ProjectType.GAME, "world")
        val replacement = p.copy(rootPath = "android")
        assertNull(ProjectRepositorySetupPolicy.target(true, p, replacement, null, listOf(replacement), null))
        assertNull(ProjectRepositorySetupPolicy.target(true, p, null, null, emptyList(), null))
        assertNull(ProjectRepositorySetupPolicy.target(true, p, p, null, listOf(p), p.id))
        assertNull(ProjectRepositorySetupPolicy.target(false, p, p, null, listOf(p), null))
    }

    @Test fun legacyActionsBuildDialogNeverInheritsTheSecondaryProject() {
        val primary = project("app", ProjectType.ANDROID)
        val other = project("site", ProjectType.WEBSITE)
        val candidates = listOf(primary, other)
        assertEquals(primary, ProjectRepositorySetupPolicy.target(true, null, primary, null, candidates, null))
        assertNull(ProjectRepositorySetupPolicy.target(true, null, primary, other, candidates, null))
    }
}
