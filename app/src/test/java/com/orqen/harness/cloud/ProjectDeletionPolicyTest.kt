package com.orqen.harness.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectDeletionPolicyTest {
    @Test
    fun requiresBothExactStrings() {
        assertTrue(ProjectDeletionPolicy.confirms("แอปส่วนตัว", "แอปส่วนตัว", "delete"))
        assertFalse(ProjectDeletionPolicy.confirms("Orgen", "orgen", "delete"))
        assertFalse(ProjectDeletionPolicy.confirms("Orgen", "Orgen", "DELETE"))
        assertFalse(ProjectDeletionPolicy.confirms("Orgen", "Orgen ", "delete"))
        assertFalse(ProjectDeletionPolicy.confirms("Orgen", "Orgen", ""))
    }

    @Test
    fun acceptsActualGitHubOriginAndRejectsLookalikeHost() {
        assertEquals("EnJirad/concon", ProjectDeletionPolicy.linkedRepository("git@github.com:EnJirad/concon.git", null, "p"))
        assertNull(ProjectDeletionPolicy.linkedRepository("https://githubXcom/owner/Project.git", null, "p"))
        assertNull(ProjectDeletionPolicy.linkedRepository("https://github.com.evil.example/owner/Project.git", null, "p"))
    }

    @Test
    fun rejectsMissingOrMismatchedOriginEvenWithStoredLink() {
        val stored = ProjectRepository(
            projectId = "p", fullName = "owner/project", htmlUrl = "https://github.com/owner/project",
            cloneUrl = "https://github.com/owner/project.git", defaultBranch = "main", private = true,
        )
        assertEquals("Owner/Project", ProjectDeletionPolicy.linkedRepository("https://github.com/Owner/Project.git", stored, "p"))
        assertNull(ProjectDeletionPolicy.linkedRepository(null, stored, "p"))
        assertNull(ProjectDeletionPolicy.linkedRepository("https://github.com/owner/different.git", stored, "p"))
        assertNull(ProjectDeletionPolicy.linkedRepository("https://github.com/owner/project.git", stored, "another-project"))
        assertNull(ProjectDeletionPolicy.linkedRepository("https://github.com/owner/project.git",
            stored.copy(cloneUrl = "https://github.com/owner/different.git"), "p"))
    }

    @Test
    fun remoteDeleteOnlyAccepts204AndDoesNotFollowMovedRepo() {
        val local = java.net.InetAddress.getByName("127.0.0.1")
        java.net.ServerSocket(0, 3, local).use { server ->
            server.soTimeout = 4_000
            val seen = java.util.concurrent.CopyOnWriteArrayList<String>()
            val responder = kotlin.concurrent.thread(isDaemon = true) {
                for (status in listOf("204 No Content", "200 OK", "307 Temporary Redirect")) {
                    server.accept().use { socket ->
                        socket.soTimeout = 4_000
                        val input = socket.getInputStream().bufferedReader()
                        val headers = generateSequence { input.readLine() }.takeWhile(String::isNotBlank).toList()
                        seen += headers.first()
                        val location = if (status.startsWith("307")) "Location: http://127.0.0.1:${server.localPort}/other-target\r\n" else ""
                        socket.getOutputStream().write(("HTTP/1.1 $status\r\n${location}Content-Length: 0\r\n" +
                            "Connection: close\r\n\r\n").toByteArray())
                    }
                }
            }
            val api = GitHubRestApi("http://127.0.0.1:${server.localPort}", readTimeoutMs = 4_000)
            assertTrue(api.deleteRepository("fixture", "owner/demo"))
            assertFalse(api.deleteRepository("fixture", "owner/demo"))
            assertTrue(runCatching { api.deleteRepository("fixture", "owner/demo") }.isFailure)
            responder.join(5_000)
            assertEquals(List(3) { "DELETE /repos/owner/demo HTTP/1.1" }, seen.toList())
        }
    }

    @Test
    fun confirmationCanBeTypedOneLetterAtATimeButNotInsertedAsAWord() {
        val word = "delete"
        for (length in word.indices) {
            assertTrue(ProjectDeletionPolicy.acceptKeywordEdit(word.take(length), word.take(length + 1)))
        }
        assertTrue(ProjectDeletionPolicy.acceptKeywordEdit("dlete", "delete"))
        assertTrue(ProjectDeletionPolicy.acceptKeywordEdit("delete", "dete"))
        assertFalse(ProjectDeletionPolicy.acceptKeywordEdit("", word))
        assertFalse(ProjectDeletionPolicy.acceptKeywordEdit("d", word))
        assertFalse(ProjectDeletionPolicy.acceptKeywordEdit("", "D"))
    }

    @Test
    fun remoteDeletionNeedsBothGrantedScopeAndAnExactAdminRepository() {
        val login = GitHubAuthorization("owner", GitHubWorkflowAccess.GRANTED, GitHubDeletionScope.GRANTED)
        val repo = GitHubRepositoryInfo("owner/project", "", "", "main", true, "owner", canAdmin = true)
        assertEquals(ProjectDeletionAccess.NEEDS_SCOPE, ProjectDeletionPolicy.githubAccess("owner/project",
            login.copy(deletionScope = GitHubDeletionScope.MISSING), repo))
        assertEquals(ProjectDeletionAccess.UNVERIFIED, ProjectDeletionPolicy.githubAccess("owner/project",
            login.copy(deletionScope = GitHubDeletionScope.UNKNOWN), repo))
        assertEquals(ProjectDeletionAccess.NO_ADMIN, ProjectDeletionPolicy.githubAccess("owner/project", login, repo.copy(canAdmin = false)))
        assertEquals(ProjectDeletionAccess.NO_ADMIN, ProjectDeletionPolicy.githubAccess("owner/project", login, repo.copy(fullName = "owner/other")))
        assertEquals(ProjectDeletionAccess.NO_ADMIN, ProjectDeletionPolicy.githubAccess("owner/project", login, null))
        assertEquals(ProjectDeletionAccess.READY, ProjectDeletionPolicy.githubAccess("Owner/Project", login, repo))
    }
    @Test fun retainedSelectionAndPausedWorkDoNotBlockRemoval() {
        assertFalse(ProjectDeletionPolicy.isBusy(false, false, false))
        assertTrue(ProjectDeletionPolicy.isBusy(false, true, false))
        assertTrue(ProjectDeletionPolicy.isBusy(false, false, true))
        assertTrue(ProjectDeletionPolicy.isBusy(true, false, false))
    }

    @Test fun staleUiOnlyUsesTheMatchingTerminalReceipt() {
        assertTrue(ProjectDeletionPolicy.settledRun("task", "session", "task", "session"))
        assertTrue(ProjectDeletionPolicy.settledRun("task", null, "task", "session"))
        assertFalse(ProjectDeletionPolicy.settledRun("new", "session", "task", "session"))
        assertFalse(ProjectDeletionPolicy.settledRun("task", "new", "task", "session"))
        assertFalse(ProjectDeletionPolicy.settledRun(null, null, null, null))
    }

}
