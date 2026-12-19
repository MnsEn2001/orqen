package com.orqen.harness.runtime

import com.orqen.harness.cloud.FilesPushDestination
import com.orqen.harness.cloud.GitCommandResult
import com.orqen.harness.cloud.GitRunner
import com.orqen.harness.cloud.ScopedFilesPush
import com.orqen.harness.ui.gitCommitAndPushScript
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EmptyGitCloneTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun command(dir: File, args: List<String>): Pair<Int, String> {
        val process = ProcessBuilder(args).directory(dir).redirectErrorStream(true).apply {
            environment()["LC_ALL"] = "C"
            environment()["GIT_CONFIG_NOSYSTEM"] = "1"
            environment()["GIT_CONFIG_GLOBAL"] = "/dev/null"
            environment()["GIT_TERMINAL_PROMPT"] = "0"
        }.start()
        try {
            process.outputStream.close()
            assertTrue("Git command timed out: ${args.first()}", process.waitFor(12, TimeUnit.SECONDS))
            return process.exitValue() to process.inputStream.bufferedReader().use { it.readText() }
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    private fun git(dir: File, vararg args: String) = command(dir, listOf("git") + args)
    private fun ok(dir: File, vararg args: String): String {
        val (exit, output) = git(dir, *args)
        assertEquals(output, 0, exit)
        return output.trim()
    }

    private fun newRemote(): File = tmp.newFolder("origin").apply { ok(this, "init", "--bare", "--initial-branch=old-default") }

    private suspend fun importEmpty(remote: File, branch: String): File {
        val root = tmp.newFolder("checkout")
        val url = remote.toPath().toUri().toASCIIString()
        val first = command(root, listOf("git") + GitClonePlan(url = url, branch = branch).arguments())
        assertNotEquals(0, first.first)
        assertTrue(first.second, mayRetryUnbornClone(branch, first.second))
        assertTrue(provedNoAdvertisedGitRefs(command(root, listOf("git") + emptyCloneProbeArguments(url))))
        val fallback = command(root, listOf("git") + GitClonePlan(url = url, branch = null, depth = 1,
            partial = false, singleBranch = false, tags = true).arguments())
        assertEquals(fallback.second, 0, fallback.first)
        assertTrue(bindEmptyCloneHead(branch) { command(root, listOf("git") + it) })
        assertEquals("refs/heads/$branch", ok(root, "symbolic-ref", "HEAD"))
        assertEquals(setOf(".git"), root.list()?.toSet())
        assertEquals("", ok(remote, "for-each-ref", "--format=%(refname)"))
        return root
    }

    @Test fun emptyImportAcceptsFilesAndTheMainFilesActionPushesTheFirstCommit() = runBlocking {
        val remote = newRemote()
        val root = importEmpty(remote, "main")
        root.resolve("my-project").apply { mkdir(); resolve("story.txt").writeText("First project file") }
        val (exit, output) = command(root, listOf("bash", "-c", gitCommitAndPushScript("Import my project", "/nonexistent/gh")))
        assertEquals(output, 0, exit)
        assertEquals("First project file", ok(remote, "show", "main:my-project/story.txt"))
        assertEquals(ok(root, "rev-parse", "HEAD"), ok(remote, "rev-parse", "refs/heads/main"))
    }

    @Test fun scopedFilesPushPreviewsAndPublishesAnUnbornBranchToTheReviewedOrigin() = runBlocking {
        val remote = newRemote()
        val root = importEmpty(remote, "user/files")
        val expectedUrl = "https://github.com/example/work.git"
        val guest = "/workspace/checkout"
        ok(root, "remote", "set-url", "origin", expectedUrl)
        val flow = ScopedFilesPush(root, guest, GitRunner { directory, guestPath, args, _ ->
            assertEquals(root, directory)
            assertEquals(guest, guestPath)
            var resolved = args.map { if (it == "$guest/.git/config") File(root, ".git/config").path else it }
            if (resolved.first() == "push") {
                assertEquals(listOf("push", "--porcelain", "--recurse-submodules=no", expectedUrl,
                    "HEAD:refs/heads/user/files"), resolved)
                // Substitute only the local test server after checking the reviewed HTTPS destination.
                resolved = resolved.map { if (it == expectedUrl) remote.toPath().toUri().toASCIIString() else it }
            }
            val (exit, output) = command(directory, listOf("git") + resolved)
            GitCommandResult(exit, output)
        }) { true }
        val target = flow.preview()
        assertEquals(FilesPushDestination("example/work", "user/files"), target)
        root.resolve("upload.txt").writeText("Scoped first push")
        assertTrue(flow.commitAndPush(target, "Initial files").second)
        assertEquals("Scoped first push", ok(remote, "show", "user/files:upload.txt"))
    }

    @Test fun existingRefsCannotBeMistakenForAnEmptyRepository() = runBlocking {
        val remote = newRemote()
        val seed = tmp.newFolder("seed")
        ok(seed, "init", "--initial-branch=live")
        ok(seed, "-c", "user.name=Fixture", "-c", "user.email=fixture@example.invalid", "commit", "--allow-empty", "-m", "Live")
        ok(seed, "push", remote.path, "HEAD:refs/heads/live")
        val root = tmp.newFolder("checkout")
        ok(root, "clone", remote.path, ".")
        val originalHead = ok(root, "symbolic-ref", "HEAD")
        assertFalse(bindEmptyCloneHead("main") { command(root, listOf("git") + it) })
        assertEquals(originalHead, ok(root, "symbolic-ref", "HEAD"))
    }

    @Test fun directPublicUrlWithoutAnExplicitBranchAlreadyClonesEmptyRemotes() {
        val remote = newRemote()
        val root = tmp.newFolder("public-checkout")
        val arguments = GitClonePlan(url = remote.toPath().toUri().toASCIIString()).arguments()
        assertFalse(arguments.contains("--branch"))
        val (exit, output) = command(root, listOf("git") + arguments)
        assertEquals(output, 0, exit)
        assertEquals("refs/heads/old-default", ok(root, "symbolic-ref", "HEAD"))
        assertEquals(setOf(".git"), root.list()?.toSet())
        assertEquals("", ok(remote, "for-each-ref", "--format=%(refname)"))
    }

    @Test fun remoteWithOnlyATagIsNotProvenEmpty() {
        val remote = newRemote()
        val seed = tmp.newFolder("seed-tag")
        ok(seed, "init")
        ok(seed, "-c", "user.name=Fixture", "-c", "user.email=fixture@example.invalid", "commit", "--allow-empty", "-m", "Tag target")
        ok(seed, "tag", "only-tag")
        ok(seed, "push", remote.path, "refs/tags/only-tag")
        val url = remote.toPath().toUri().toASCIIString()
        val proof = command(seed, listOf("git") + emptyCloneProbeArguments(url))
        assertEquals(proof.second, 0, proof.first)
        assertFalse(provedNoAdvertisedGitRefs(proof))
        assertFalse(provedNoAdvertisedGitRefs(128 to "fatal: Authentication failed"))
    }

    @Test fun authOrMissingRepositoryNeverSelectsTheEmptyFallback() {
        assertFalse(mayRetryUnbornClone("main", "fatal: Authentication failed"))
        assertFalse(mayRetryUnbornClone("main", "fatal: repository not found"))
        assertFalse(mayRetryUnbornClone("main", "fatal: Remote branch other not found in upstream origin"))
        assertTrue(mayRetryUnbornClone("main", "Cloning into '.'...\nfatal: Remote branch main not found in upstream origin"))
    }
}
