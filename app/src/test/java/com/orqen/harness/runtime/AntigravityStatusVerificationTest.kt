package com.orqen.harness.runtime

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AntigravityStatusVerificationTest {
    @Test fun realPinnedHelpAdvertisesNoBrowserAndDedicatedStatus() {
        val help = """
            Usage: antigravity login [flags]

            Sign in to your account

            Flags:
              -h            Show help
              --help        Show help
              --no-browser  Print the sign-in URL and paste the authorization code instead of opening a browser
              --status      Check current authentication status and exit (0 if signed in, 1 otherwise)
        """.trimIndent()
        assertEquals(AntigravityLoginCapabilities(AntigravityLoginMode.COMMAND, true),
            antigravityLoginCapabilities(AntigravityAuthProbe(0, help)))
        assertEquals(AntigravityLoginCapabilities(AntigravityLoginMode.COMMAND, false),
            antigravityLoginCapabilities(AntigravityAuthProbe(0, help.substringBefore("  --status"))))
        assertNull(antigravityLoginCapabilities(AntigravityAuthProbe(124, "timed out")).status)
    }

    @Test fun successfulOfficialStatusDoesNotDependOnModelCatalog() = runBlocking {
        val commands = mutableListOf<List<String>>()
        val result = verifyAntigravityAuthentication(true) { command ->
            commands += command
            if (command.last() == "--status") AntigravityAuthProbe(0, "Signed in")
            else AntigravityAuthProbe(1, "Fetching available models timed out")
        }
        assertEquals(AntigravitySignInCheck.SIGNED_IN, result)
        assertEquals(listOf(antigravityStatusCommand()), commands)
    }

    @Test fun knownSignedOutOutputIsNotMistakenForNetworkTrouble() = runBlocking {
        assertEquals(AntigravitySignInCheck.SIGNED_OUT, verifyAntigravityAuthentication(true) {
            AntigravityAuthProbe(1, "Error: not signed in; run 'antigravity login' to sign in")
        })
        assertEquals(AntigravitySignInCheck.UNKNOWN, verifyAntigravityAuthentication(true) {
            AntigravityAuthProbe(1, "Sorry: network request timed out")
        })
    }

    @Test fun unavailableStatusNeverFallsBackToModelsOnModernCli() = runBlocking {
        val commands = mutableListOf<List<String>>()
        assertEquals(AntigravitySignInCheck.UNKNOWN, verifyAntigravityAuthentication(true) {
            commands += it
            null
        })
        assertEquals(listOf(antigravityStatusCommand()), commands)
        assertEquals(AntigravitySignInCheck.UNKNOWN, verifyAntigravityAuthentication(true) {
            AntigravityAuthProbe(0, "Usage: antigravity")
        })
    }

    @Test fun legacyCliKeepsModelListFallbackAndRejectsEmptyCatalog() = runBlocking {
        val result = verifyAntigravityAuthentication(false) {
            assertEquals("models", it.last())
            AntigravityAuthProbe(0, "Available models:\ngemini-4-argon-high")
        }
        assertEquals(AntigravitySignInCheck.SIGNED_IN, result)
        assertEquals(AntigravitySignInCheck.UNKNOWN, verifyAntigravityAuthentication(false) {
            AntigravityAuthProbe(0, "Fetching available models…")
        })
    }

    @Test fun exchangeFailuresProduceCategoriesNotCliOrCredentialText() {
        assertEquals(AntigravityLoginFailure.CODE,
            classifyAntigravityLoginFailure("OAuth 400: invalid_grant"))
        assertEquals(AntigravityLoginFailure.ACCOUNT,
            classifyAntigravityLoginFailure("Account ineligible for this feature"))
        assertEquals(AntigravityLoginFailure.NETWORK,
            classifyAntigravityLoginFailure("error: TLS handshake timeout"))
        assertEquals(AntigravityLoginFailure.STORAGE,
            classifyAntigravityLoginFailure("could not save credential: permission denied"))
        assertEquals(AntigravityLoginFailure.OTHER,
            classifyAntigravityLoginFailure("unexpected native error"))
    }
}
