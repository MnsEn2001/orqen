package com.orqen.harness.cloud

import com.orqen.harness.runtime.GitClonePlan
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScopedFilesPushTest {
    @get:Rule val tmp = TemporaryFolder()
    private class Fixture(val root: File, val name: String) {
        var origin = "https://github.com/team/$name.git"
        var pushOrigin: String? = null
        var branch = "work"
        var keys = "core.repositoryformatversion\u0000remote.origin.url\u0000"
        var staged = "main.kt\u0000"
        var bound = true
        var pushFailure: String? = null
        var configFailure: String? = null
        val calls = mutableListOf<List<String>>()
        val guest = "/workspace/$name"
        init { root.resolve(".git").mkdir(); root.resolve(".git/config").writeText("placeholder") }
        val flow = ScopedFilesPush(root, guest, GitRunner { actualRoot, actualGuest, command, _ ->
            assertEquals(root, actualRoot)
            assertEquals(guest, actualGuest)
            calls += command
            if (command[0] == "push" && pushFailure != null) return@GitRunner GitCommandResult(128, pushFailure!!)
            if (command[0] == "config" && configFailure != null) return@GitRunner GitCommandResult(128, configFailure!!)
            GitCommandResult(0, when {
                command[0] == "config" -> keys
                command[0] == "remote" -> if ("--push" in command) pushOrigin ?: origin else origin
                command[0] == "symbolic-ref" -> branch
                command[0] == "diff" -> staged
                command[0] == "push" -> " \tHEAD:refs/heads/$branch\tupdated"
                command[0] == "rev-parse" -> "a".repeat(40)
                else -> ""
            })
        }) { bound }
    }

    private fun git(root: File, args: List<String>): GitCommandResult {
        val process = ProcessBuilder(listOf("git") + args).directory(root).redirectErrorStream(true).apply {
            environment()["LC_ALL"] = "C"
            environment()["GIT_CONFIG_NOSYSTEM"] = "1"
            environment()["GIT_CONFIG_GLOBAL"] = "/dev/null"
            environment()["GIT_TERMINAL_PROMPT"] = "0"
            environment()["GIT_ALLOW_PROTOCOL"] = "file"
        }.start()
        try {
            process.outputStream.close()
            assertTrue("Git timed out: ${args.first()}", process.waitFor(12, TimeUnit.SECONDS))
            return GitCommandResult(process.exitValue(), process.inputStream.bufferedReader().use { it.readText() })
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    private fun ok(root: File, vararg args: String): String = git(root, args.toList()).let {
        assertEquals(it.output, 0, it.exitCode)
        it.output.trim()
    }

    private fun emulateOldLooseObject(path: Path): Path {
        val marker = path.resolveSibling(".l2s.tmp_obj_TeSt010001")
        val backing = marker.resolveSibling("${marker.fileName}.0001")
        Files.move(path, backing)
        Files.createSymbolicLink(marker, backing)
        Files.createSymbolicLink(path, marker)
        return backing
    }

    @Test fun movedWorkspaceRestoresVerifiedGitHistoryAndUnpushedWorkWithoutRemote() = runBlocking {
        val previous = tmp.newFolder("previous")
        ok(previous, "init", "-b", "main")
        val tracked = previous.resolve("work.txt")
        tracked.writeText("local-only commit")
        ok(previous, "add", "work.txt")
        ok(previous, "-c", "user.name=Fixture", "-c", "user.email=fixture@example.invalid",
            "commit", "-m", "Local-only")
        val head = ok(previous, "rev-parse", "HEAD")
        val blob = ok(previous, "rev-parse", "HEAD:work.txt")
        val relative = ".git/objects/${blob.take(2)}/${blob.drop(2)}"
        val original = previous.resolve(relative).toPath()
        tracked.writeText("staged edit")
        ok(previous, "add", "work.txt")
        tracked.writeText("unstaged edit")
        previous.resolve("draft.txt").writeText("untracked edit")
        ok(previous, "remote", "add", "origin", "https://github.com/team/fixture.git")
        val indexBefore = previous.resolve(".git/index").readBytes()
        val configBefore = previous.resolve(".git/config").readBytes()
        val marker = original.resolveSibling(".proot.l2s.tmp_obj_TeSt010017")
        val backing = marker.resolveSibling("${marker.fileName}.0001")
        Files.move(original, backing)
        Files.createSymbolicLink(marker, backing)
        Files.createSymbolicLink(original, marker)
        val moved = tmp.root.resolve("moved")
        Files.move(previous.toPath(), moved.toPath())
        // Any file now present at the former absolute path is not a source.
        Files.createDirectories(backing.parent)
        Files.write(backing, byteArrayOf(9, 9, 9))
        val repaired = moved.resolve(relative).toPath()
        val recovery = tmp.root.resolve("private-recovery").toPath()
        val calls = mutableListOf<List<String>>()
        val guest = "/workspace/fixture"
        val push = ScopedFilesPush(moved, guest, GitRunner { _, _, cmd, _ ->
            calls += cmd
            assertFalse("local repair must not publish", cmd.first() == "push")
            git(moved, cmd.map { if (it == "$guest/.git/config") moved.resolve(".git/config").path else it })
        }) { true }
        val blocked = runCatching { push.preview() }.exceptionOrNull() as FilesPushException
        assertEquals(FilesPushMetadataIssue.LINK, blocked.metadataIssue)
        assertTrue(calls.isEmpty())

        assertEquals(1, repairWorkspaceGitLinks(moved, recovery) { true })
        assertEquals(0, repairWorkspaceGitLinks(moved, recovery) { true })
        assertFalse(Files.isSymbolicLink(repaired))
        assertTrue(Files.isSymbolicLink(repaired.resolveSibling(marker.fileName)))
        assertArrayEquals(byteArrayOf(9, 9, 9), Files.readAllBytes(backing))
        assertArrayEquals(Files.readAllBytes(repaired.resolveSibling(backing.fileName)), Files.readAllBytes(repaired))
        val snapshot = Files.newDirectoryStream(recovery).use { it.single() }
        assertArrayEquals(Files.readAllBytes(repaired), Files.readAllBytes(snapshot.resolve(blob)))
        val record = java.util.Properties().apply {
            Files.newInputStream(snapshot.resolve("original-links.properties")).use { load(it) }
        }
        assertEquals(marker.toString(), record.getProperty("0.objectLink"))
        assertEquals(backing.toString(), record.getProperty("0.markerLink"))
        assertArrayEquals(indexBefore, moved.resolve(".git/index").readBytes())
        assertArrayEquals(configBefore, moved.resolve(".git/config").readBytes())
        assertEquals(head, ok(moved, "rev-parse", "HEAD"))
        assertEquals("local-only commit", ok(moved, "show", "HEAD:work.txt"))
        assertEquals("staged edit", ok(moved, "show", ":work.txt"))
        assertEquals("unstaged edit", moved.resolve("work.txt").readText())
        assertEquals("untracked edit", moved.resolve("draft.txt").readText())
        ok(moved, "fsck", "--full", "--no-dangling")
        assertEquals(FilesPushDestination("team/fixture", "main"), push.preview())
    }

    @Test fun repairRejectsForeignLinksAndNeverChangesOriginalData() = runBlocking {
        val root = tmp.newFolder("repo")
        ok(root, "init", "-b", "main")
        root.resolve("a").writeText("valid")
        val oid = ok(root, "hash-object", "-w", "a")
        val objectPath = root.resolve(".git/objects/${oid.take(2)}/${oid.drop(2)}").toPath()
        val backing = emulateOldLooseObject(objectPath)
        val foreign = tmp.newFile("foreign")
        foreign.writeText("not inside the project")
        val ref = root.resolve(".git/refs/heads/linked").toPath()
        Files.createSymbolicLink(ref, foreign.toPath())
        val recovery = tmp.root.resolve("secure").toPath()
        val result = runCatching { repairWorkspaceGitLinks(root, recovery) { true } }.exceptionOrNull() as FilesPushException
        assertEquals(FilesPushMetadataIssue.LINK, result.metadataIssue)
        assertTrue(Files.isSymbolicLink(objectPath))
        assertTrue(Files.isRegularFile(backing))
        assertFalse(Files.exists(recovery))
        assertEquals("not inside the project", foreign.readText())

        Files.delete(ref)
        val brokenTarget = objectPath.resolveSibling(".l2s.tmp_obj_BrOkEn0001")
        Files.delete(objectPath)
        Files.createSymbolicLink(objectPath, brokenTarget.fileName)
        val missing = runCatching { repairWorkspaceGitLinks(root, recovery) { true } }.exceptionOrNull() as FilesPushException
        assertEquals(FilesPushMetadataIssue.LINK, missing.metadataIssue)
        assertFalse(Files.exists(recovery))
        assertEquals(brokenTarget.fileName, Files.readSymbolicLink(objectPath))
    }

    @Test fun failedRecoveryOrStaleBindingDoesNotReplaceOlderGitObject() = runBlocking {
        val root = tmp.newFolder("repo")
        ok(root, "init", "-b", "main")
        root.resolve("a").writeText("valid")
        val oid = ok(root, "hash-object", "-w", "a")
        val objectPath = root.resolve(".git/objects/${oid.take(2)}/${oid.drop(2)}").toPath()
        val backing = emulateOldLooseObject(objectPath)
        val occupied = tmp.newFile("not-a-directory").toPath()
        val originalLink = Files.readSymbolicLink(objectPath)
        val blocked = runCatching { repairWorkspaceGitLinks(root, occupied) { true } }.exceptionOrNull() as FilesPushException
        assertEquals(FilesPushIssue.OBJECT_REPAIR_FAILED, blocked.issue)
        assertEquals(originalLink, Files.readSymbolicLink(objectPath))
        val recovery = tmp.root.resolve("secure").toPath()
        var reads = 0
        val stale = runCatching { repairWorkspaceGitLinks(root, recovery) { ++reads < 3 } }.exceptionOrNull() as FilesPushException
        assertEquals(FilesPushIssue.CHANGED, stale.issue)
        assertEquals(originalLink, Files.readSymbolicLink(objectPath))
        assertFalse(Files.exists(recovery))

        // A path with a Git-looking name is not evidence; verify the decoded object ID.
        root.resolve("bad").writeText("different but well-formed Git object")
        val badOid = ok(root, "hash-object", "-w", "bad")
        Files.delete(backing)
        Files.copy(root.resolve(".git/objects/${badOid.take(2)}/${badOid.drop(2)}").toPath(), backing)
        val corrupt = runCatching { repairWorkspaceGitLinks(root, recovery) { true } }.exceptionOrNull() as FilesPushException
        assertEquals(FilesPushIssue.OBJECT_REPAIR_FAILED, corrupt.issue)
        assertEquals(originalLink, Files.readSymbolicLink(objectPath))
        assertFalse(Files.exists(recovery))
    }

    @Test fun shallowNoTagsCloneAndForkMetadataAllowPushOnlyToReviewedOrigin() = runBlocking {
        val seed = tmp.newFolder("seed")
        ok(seed, "init", "-b", "main")
        ok(seed, "-c", "user.name=Fixture", "-c", "user.email=fixture@example.invalid",
            "commit", "--allow-empty", "-m", "Initial")
        val remote = tmp.newFolder("remote")
        ok(remote, "clone", "--bare", seed.path, ".")
        ok(remote, "config", "--local", "uploadpack.allowFilter", "true")
        val root = tmp.newFolder("checkout")
        val guest = "/workspace/checkout"
        val url = "https://github.com/team/clone.git"
        val upstream = "https://github.com/parent/clone.git"
        val server = remote.toPath().toUri().toASCIIString()
        ok(root, *GitClonePlan(url = server, branch = "main").arguments().toTypedArray())
        assertEquals("--no-tags", ok(root, "config", "--local", "--get", "remote.origin.tagOpt"))
        assertTrue(root.resolve(".git/objects/pack").listFiles().orEmpty().any { it.extension == "pack" })
        ok(root, "remote", "set-url", "origin", url)
        val calls = mutableListOf<List<String>>()
        val flow = ScopedFilesPush(root, guest, GitRunner { actualRoot, actualGuest, command, _ ->
            assertEquals(root, actualRoot)
            assertEquals(guest, actualGuest)
            calls += command
            val local = command.map { if (it == "$guest/.git/config") root.resolve(".git/config").path else it }
            if (local.first() == "push") {
                assertEquals(listOf("push", "--porcelain", "--recurse-submodules=no", url, "HEAD:refs/heads/main"), local)
                git(root, local.map { if (it == url) server else it })
            } else git(root, local)
        }) { true }

        val expected = FilesPushDestination("team/clone", "main")
        assertEquals(expected, flow.preview())
        // Options written by the pinned GitHub CLI when importing a fork.
        ok(root, "remote", "add", "upstream", upstream)
        ok(root, "config", "--local", "remote.upstream.gh-resolved", "base")
        assertEquals(expected, flow.preview())
        val configBefore = root.resolve(".git/config").readText()
        root.resolve("work.txt").writeText("Updated project")
        // Same two-hop layout as the old PRoot extension; the bytes are a real Git object.
        val oid = ok(root, "hash-object", "-w", "work.txt")
        val loose = root.resolve(".git/objects/${oid.take(2)}/${oid.drop(2)}").toPath()
        val backing = emulateOldLooseObject(loose)
        assertEquals(expected, flow.preview())
        assertTrue(Files.isSymbolicLink(loose))
        assertTrue(flow.commitAndPush(expected, "Save work").second)
        assertFalse(Files.isSymbolicLink(loose))
        assertArrayEquals(Files.readAllBytes(backing), Files.readAllBytes(loose))
        assertEquals("Updated project", ok(root, "cat-file", "-p", oid))
        assertEquals("Updated project", ok(remote, "show", "main:work.txt"))
        assertEquals(configBefore, root.resolve(".git/config").readText())

        // The inert fork options do not opt another remote into publication or command execution.
        ok(root, "config", "--local", "remote.upstream.pushurl", upstream)
        assertEquals(FilesPushIssue.UNSAFE_CONFIG, (runCatching { flow.preview() }.exceptionOrNull()
            as FilesPushException).issue)
        ok(root, "config", "--local", "--unset", "remote.upstream.pushurl")
        ok(root, "remote", "set-url", "upstream", "https://example.invalid/parent/clone.git")
        assertEquals(FilesPushIssue.UNSAFE_CONFIG, (runCatching { flow.preview() }.exceptionOrNull()
            as FilesPushException).issue)
        assertEquals(1, calls.count { it.first() == "push" })
    }

    @Test fun eachConfirmedProjectPushesOnlyItsOwnDestinationAndCurrentBranch() = runBlocking {
        val a = Fixture(tmp.newFolder("a"), "alpha")
        val b = Fixture(tmp.newFolder("b"), "beta").apply { branch = "feature/mobile" }
        val expected = b.flow.preview()
        assertEquals(FilesPushDestination("team/beta", "feature/mobile"), expected)
        assertTrue(b.flow.commitAndPush(expected, "Save changes").second)
        assertTrue(a.calls.isEmpty())
        assertEquals(listOf("push", "--porcelain", "--recurse-submodules=no",
            "https://github.com/team/beta.git", "HEAD:refs/heads/feature/mobile"),
            b.calls.single { it.first() == "push" })
    }

    @Test fun changedBranchOrPushDestinationNeverStages() = runBlocking {
        val b = Fixture(tmp.newFolder(), "beta")
        val reviewed = b.flow.preview()
        b.branch = "elsewhere"
        assertEquals(FilesPushIssue.CHANGED, (runCatching { b.flow.commitAndPush(reviewed, "Save") }.exceptionOrNull()
            as FilesPushException).issue)
        b.branch = "work"
        b.pushOrigin = "https://github.com/other/repo.git"
        assertEquals(FilesPushIssue.NO_ORIGIN, (runCatching { b.flow.commitAndPush(reviewed, "Save") }.exceptionOrNull()
            as FilesPushException).issue)
        assertFalse(b.calls.any { it.first() in setOf("add", "commit", "push") })
    }

    @Test fun rejectsConfigRedirectsUnsafeRepositoryAndCredentialsInUrl() = runBlocking {
        assertNull(cleanPushRepository("https://account@github.com/team/repo"))
        assertNull(cleanPushRepository("https://github.com/team/repo?token=redacted"))
        assertNull(cleanPushRepository("https://github.com.evil.example/team/repo"))
        val fixture = Fixture(tmp.newFolder(), "beta")
        fixture.keys += "include.path\u0000"
        assertEquals(FilesPushIssue.UNSAFE_CONFIG, (runCatching { fixture.flow.preview() }.exceptionOrNull()
            as FilesPushException).issue)
        val outside = tmp.newFile("external-index")
        Files.createSymbolicLink(fixture.root.resolve(".git/index").toPath(), outside.toPath())
        fixture.calls.clear()
        assertEquals(FilesPushIssue.UNSAFE_METADATA, (runCatching { fixture.flow.preview() }.exceptionOrNull()
            as FilesPushException).issue)
        assertTrue(fixture.calls.isEmpty())
    }

    @Test fun plausibleLooseLinkMayNotEscapeBucketOrRewriteInvalidGitObjects() = runBlocking {
        val fixture = Fixture(tmp.newFolder(), "beta")
        val bucket = fixture.root.resolve(".git/objects/ab").apply { mkdirs() }.toPath()
        val loose = bucket.resolve("d".repeat(38))
        val outside = tmp.newFile("not-a-git-object").apply { writeText("private fixture") }.toPath()
        Files.createSymbolicLink(loose, outside)
        assertEquals(FilesPushIssue.UNSAFE_METADATA, (runCatching { fixture.flow.preview() }.exceptionOrNull()
            as FilesPushException).issue)
        assertTrue(fixture.calls.isEmpty())
        Files.delete(loose)
        Files.write(loose, byteArrayOf(1, 2, 3))
        val backing = emulateOldLooseObject(loose)
        val expected = fixture.flow.preview()
        assertEquals(FilesPushIssue.OBJECT_REPAIR_FAILED,
            (runCatching { fixture.flow.commitAndPush(expected, "Save") }.exceptionOrNull() as FilesPushException).issue)
        assertTrue(Files.isSymbolicLink(loose))
        assertArrayEquals(byteArrayOf(1, 2, 3), Files.readAllBytes(backing))
        assertFalse(fixture.calls.any { it.first() in setOf("add", "commit", "push") || it.getOrNull(4) == "commit" })
    }

    @Test fun linkedObjectBucketIsRejectedWithoutReadingOrWritingTheForeignDirectory() = runBlocking {
        val fixture = Fixture(tmp.newFolder(), "beta")
        val objects = fixture.root.resolve(".git/objects").apply { mkdirs() }.toPath()
        val foreignBucket = tmp.newFolder("foreign-bucket").toPath()
        val sentinel = Files.write(foreignBucket.resolve("sentinel"), byteArrayOf(1, 2, 3))
        Files.createSymbolicLink(objects.resolve("ab"), foreignBucket)
        assertEquals(FilesPushIssue.UNSAFE_METADATA, (runCatching { fixture.flow.preview() }.exceptionOrNull()
            as FilesPushException).issue)
        assertTrue(fixture.calls.isEmpty())
        assertArrayEquals(byteArrayOf(1, 2, 3), Files.readAllBytes(sentinel))
        assertEquals(listOf("sentinel"), Files.list(foreignBucket).use { stream -> stream.iterator().asSequence().map { it.fileName.toString() }.toList() })
    }

    @Test fun missingConfigAndSharedMetadataHaveDifferentSafeReasons() = runBlocking {
        val fixture = Fixture(tmp.newFolder(), "beta")
        val config = fixture.root.resolve(".git/config")
        assertTrue(config.delete())
        val missing = runCatching { fixture.flow.preview() }.exceptionOrNull() as FilesPushException
        assertEquals(FilesPushIssue.UNSAFE_METADATA, missing.issue)
        assertEquals(FilesPushMetadataIssue.CONFIG_FILE, missing.metadataIssue)
        config.writeText("placeholder")
        fixture.root.resolve(".git/commondir").writeText("not opened")
        val shared = runCatching { fixture.flow.preview() }.exceptionOrNull() as FilesPushException
        assertEquals(FilesPushIssue.UNSAFE_METADATA, shared.issue)
        assertEquals(FilesPushMetadataIssue.SHARED_OBJECTS, shared.metadataIssue)
        assertTrue(fixture.calls.isEmpty())
    }

    @Test fun configFailureAndRemoteRefusalAreNotReportedAsUnsafeConfigOrLeaked() = runBlocking {
        val fixture = Fixture(tmp.newFolder(), "beta")
        fixture.configFailure = "error reading /private/config"
        val read = runCatching { fixture.flow.preview() }.exceptionOrNull() as FilesPushException
        assertEquals(FilesPushIssue.CONFIG_READ_FAILED, read.issue)
        assertFalse(read.message.orEmpty().contains("/private"))
        fixture.configFailure = null
        val destination = fixture.flow.preview()
        fixture.pushFailure = "remote: Permission to team/repo.git denied to user-sample."
        val remote = runCatching { fixture.flow.commitAndPush(destination, "Save") }.exceptionOrNull() as FilesPushException
        assertEquals(FilesPushIssue.AUTHENTICATION, remote.issue)
        assertFalse(remote.message.orEmpty().contains("user-sample"))
        assertEquals(FilesPushIssue.REMOTE_AHEAD, filesPushRemoteFailure("! [rejected] main -> main (fetch first)"))
        assertEquals(FilesPushIssue.BRANCH_PROTECTION, filesPushRemoteFailure("remote: error: GH006: Protected branch update failed"))
        assertEquals(FilesPushIssue.WORKFLOW_PERMISSION, filesPushRemoteFailure("refusing to allow a token to create workflow without workflows permission"))
        assertEquals(FilesPushIssue.NETWORK, filesPushRemoteFailure("Could not resolve host: github.com"))
    }

    @Test fun visibleStageWithPrivateAttachmentsDoesNotCommitOrPush() = runBlocking {
        val fixture = Fixture(tmp.newFolder(), "beta")
        fixture.staged = "attachments/5bbaf985-34d7-4809-a414-57c7192c8139/private.png\u0000"
        assertEquals(FilesPushIssue.PRIVATE_FILES,
            (runCatching { fixture.flow.commitAndPush(fixture.flow.preview(), "Save") }.exceptionOrNull()
                as FilesPushException).issue)
        assertFalse(fixture.calls.any { it.first() in setOf("commit", "push") || it.getOrNull(4) == "commit" })
    }
}
