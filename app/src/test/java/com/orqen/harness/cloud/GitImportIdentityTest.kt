package com.orqen.harness.cloud

import com.orqen.harness.model.Project
import org.junit.Assert.*
import org.junit.Test

class GitImportIdentityTest {
    @Test fun githubPickerUsesRepoNameExactly() {
        val identity = gitImportIdentity("https://github.com/N/Pixel_Game.git", "N/Pixel_Game", emptySet())
        assertEquals("Pixel_Game", identity.name)
        assertEquals("pixel-game", identity.slug)
        assertEquals("N/Pixel_Game", importedGitHubRepository(identity.description))
    }

    @Test fun pastedGitUrlAndPastedGitHubUrlIgnoreQueryAndTrailingSlash() {
        val github = gitImportIdentity("https://github.com/owner/Engine.git/?ignored=anything", null, emptySet())
        assertEquals("Engine", github.name)
        assertEquals("owner/Engine", github.githubRepository)
        val git = gitImportIdentity("https://example.invalid/my/repo.git/", null, emptySet())
        assertEquals("repo", git.name)
        assertNull(git.githubRepository)
        assertNull(gitImportIdentity("https://github.com.example.invalid/team/Engine.git", null, emptySet()).githubRepository)
    }

    @Test fun duplicateClonesKeepDisplayNameAndGetIndependentWorkspaceIdentity() {
        fun clone(owner: String, used: Set<String>): Project {
            val identity = gitImportIdentity("https://github.com/$owner/Engine.git", null, used)
            return Project(name = identity.name, description = identity.description, language = "", slug = identity.slug)
        }
        val first = clone("one", emptySet())
        val second = clone("two", setOf(first.slug))
        val third = clone("one", setOf(first.slug, second.slug))
        assertEquals(listOf("Engine", "Engine", "Engine"), listOf(first.name, second.name, third.name))
        assertEquals(listOf("engine", "engine-2", "engine-3"), listOf(first.slug, second.slug, third.slug))
        assertEquals(3, setOf(first.id, second.id, third.id).size)
        assertEquals("one/Engine", importedGitHubRepository(first.copy(name = "Personal title").description))
    }
}
