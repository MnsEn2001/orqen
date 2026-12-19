package com.orqen.harness.cloud

import java.io.File
import java.nio.file.Files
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
        val calls = mutableListOf<List<String>>()
        val guest = "/workspace/$name"
        init { root.resolve(".git").mkdir(); root.resolve(".git/config").writeText("placeholder") }
        val flow = ScopedFilesPush(root, guest, GitRunner { actualRoot, actualGuest, command, _ ->
            assertEquals(root, actualRoot)
            assertEquals(guest, actualGuest)
            calls += command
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
        assertEquals(FilesPushIssue.UNSAFE_CONFIG, (runCatching { fixture.flow.preview() }.exceptionOrNull()
            as FilesPushException).issue)
        assertTrue(fixture.calls.isEmpty())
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
