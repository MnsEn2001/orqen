package com.orqen.harness.cloud

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ExistingGitHubRepositoryLinkTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun git(root: File, args: List<String>): GitCommandResult {
        val command = ProcessBuilder(listOf("git") + args).directory(root).redirectErrorStream(true)
        command.environment()["GIT_CONFIG_NOSYSTEM"] = "1"
        command.environment()["GIT_CONFIG_GLOBAL"] = "/dev/null"
        val child = command.start()
        val output = child.inputStream.bufferedReader().use { it.readText() }
        return GitCommandResult(child.waitFor(), output)
    }
    private fun linker(root: File, operations: MutableList<String> = mutableListOf()) =
        ExistingGitHubRepositoryLink(root, "/workspace/test", GitRunner { file, _, args, _ ->
            operations += args.first()
            git(file, args)
        })

    @Test fun validatesCanonicalGitHubRepositoryTarget() {
        assertEquals("owner/name", ExistingGitHubRepositoryTarget.parse("owner/name"))
        assertEquals("Owner/Name", ExistingGitHubRepositoryTarget.parse("https://github.com/Owner/Name.git"))
        listOf("https://github.com.evil.test/owner/repo", "https://me@github.com/owner/name",
            "https://github.com/owner/repo?extra=1", "owner/..", "owner/name/branch", "owner/%2e").forEach {
            assertNull(it, ExistingGitHubRepositoryTarget.parse(it))
        }
    }

    @Test fun attachesWithoutUploadingChangingSourceOrCreatingCommit() {
        val root = tmp.newFolder()
        File(root, "README.md").writeText("local bytes")
        val actions = mutableListOf<String>()
        assertEquals(ExistingGitHubRepositoryLink.Result.LINKED, linker(root, actions).attach("owner/existing", "main"))
        assertEquals("https://github.com/owner/existing.git", git(root, listOf("remote", "get-url", "origin")).output.trim())
        assertFalse(git(root, listOf("rev-parse", "--verify", "HEAD")).succeeded)
        assertEquals("local bytes", File(root, "README.md").readText())
        assertFalse(File(root, ".gitignore").exists())
        assertTrue(actions.none { it in listOf("clone", "fetch", "pull", "push", "checkout", "add", "commit") })
    }

    @Test fun neverReplacesDifferentOriginOrMisleadingPushUrl() {
        val root = tmp.newFolder()
        check(git(root, listOf("init", "-b", "main")).succeeded)
        check(git(root, listOf("remote", "add", "origin", "https://github.com/owner/original.git")).succeeded)
        assertEquals(ExistingGitHubRepositoryLink.Result.CONFLICT, linker(root).attach("owner/another", "main"))
        check(git(root, listOf("remote", "set-url", "--push", "origin", "https://github.com/other/destination.git")).succeeded)
        assertEquals(ExistingGitHubRepositoryLink.Result.CONFLICT, linker(root).attach("owner/original", "main"))
        assertEquals("https://github.com/other/destination.git", git(root, listOf("remote", "get-url", "--push", "origin")).output.trim())
    }
}
