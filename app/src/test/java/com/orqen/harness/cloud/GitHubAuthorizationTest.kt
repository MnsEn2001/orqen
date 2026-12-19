package com.orqen.harness.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubAuthorizationTest {
    @Test
    fun firstConnectionRequestsBothProjectAndWorkflowPermissionsWithoutDelete() {
        val args = GitHubAuthorizationPolicy.cliArguments(refresh = false)
        assertEquals(listOf("auth", "login"), args.take(2))
        assertEquals("repo,workflow", args[args.indexOf("--scopes") + 1])
        assertTrue("--web" in args)
        assertFalse(args.any { "delete_repo" in it })
    }

    @Test
    fun olderConnectionUsesTheSameAccountForOneTimeScopeUpgrade() {
        val args = GitHubAuthorizationPolicy.cliArguments(refresh = true)
        assertEquals(listOf("auth", "refresh"), args.take(2))
        assertEquals("repo,workflow", args[args.indexOf("--scopes") + 1])
        assertFalse("--reset-scopes" in args)
    }

    @Test
    fun destructiveScopeIsRequestedOnlyByExplicitDeleteAuthorization() {
        val args = GitHubAuthorizationPolicy.cliArguments(refresh = true, allowRepositoryDeletion = true)
        assertEquals("repo,workflow,delete_repo", args[args.indexOf("--scopes") + 1])
        assertFalse(GitHubAuthorizationPolicy.cliArguments(refresh = true).any { "delete_repo" in it })
    }

    @Test
    fun reportsConfirmedLegacyAndUnknownAccessSeparately() {
        assertEquals(GitHubWorkflowAccess.GRANTED, GitHubAuthorizationPolicy.workflowAccess("gist, repo, workflow"))
        assertEquals(GitHubWorkflowAccess.MISSING, GitHubAuthorizationPolicy.workflowAccess("repo, read:org"))
        assertEquals(GitHubWorkflowAccess.MISSING, GitHubAuthorizationPolicy.workflowAccess("workflow"))
        assertEquals(GitHubWorkflowAccess.UNKNOWN, GitHubAuthorizationPolicy.workflowAccess(null))
        assertEquals(GitHubWorkflowAccess.UNKNOWN, GitHubAuthorizationPolicy.workflowAccess("  "))
    }
    @Test
    fun distinguishesRequestedFromActuallyGrantedDeleteScope() {
        assertEquals(GitHubDeletionScope.MISSING, GitHubAuthorizationPolicy.deletionScope("repo, workflow"))
        assertEquals(GitHubDeletionScope.GRANTED, GitHubAuthorizationPolicy.deletionScope("repo, workflow, delete_repo"))
        assertEquals(GitHubDeletionScope.UNKNOWN, GitHubAuthorizationPolicy.deletionScope(null))
    }

    @Test
    fun verifiesAccountAndScopesUsingStoredTokenWithoutAnotherAuthorizationFlow() {
        val localhost = java.net.InetAddress.getByName("127.0.0.1")
        java.net.ServerSocket(0, 3, localhost).use { server ->
            server.soTimeout = 3_000
            val responder = kotlin.concurrent.thread(isDaemon = true) {
                repeat(3) {
                    server.accept().use { socket ->
                        socket.soTimeout = 3_000
                        val input = socket.getInputStream().bufferedReader()
                        val headers = generateSequence { input.readLine() }.takeWhile { it.isNotBlank() }.toList()
                        val authorized = headers.any { it.equals("Authorization: Bearer fixture-token", ignoreCase = true) }
                        val body = if (authorized) """{"login":"fixture"}""" else """{"message":"Bad credentials"}"""
                        val status = if (authorized) "200 OK" else "401 Unauthorized"
                        val scopes = if (authorized) "X-OAuth-Scopes: repo, workflow\r\n" else ""
                        socket.getOutputStream().write(
                            ("HTTP/1.1 $status\r\n${scopes}Content-Length: ${body.length}\r\nConnection: close\r\n\r\n$body").toByteArray(),
                        )
                    }
                }
            }
            val rest = GitHubRestApi(apiBase = "http://127.0.0.1:${server.localPort}", readTimeoutMs = 3_000)
            var tokenReads = 0
            val stored = GitHubCliTokenProvider {
                tokenReads++
                0 to "fixture-token"
            }
            repeat(2) {
                assertEquals(GitHubAuthorization("fixture", GitHubWorkflowAccess.GRANTED, GitHubDeletionScope.MISSING), rest.authorization(stored.token()))
            }
            assertEquals(1, tokenReads)
            val rejected = runCatching { rest.authorization("invalid") }.exceptionOrNull()
            assertTrue(rejected is GitHubApiException && rejected.unauthorized)
            responder.join(4_000)
        }
    }
}
