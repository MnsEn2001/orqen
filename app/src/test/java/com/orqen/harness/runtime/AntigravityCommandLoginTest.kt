package com.orqen.harness.runtime

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AntigravityCommandLoginTest {
    private val help = """
        Usage: antigravity login [flags]

        Sign in to Google Antigravity.

        Options:
          --no-browser  Print a sign-in URL instead of opening a browser
          --status      Check if already signed in
    """.trimIndent()

    @Test fun commandSupportedWithoutUsingInteractiveMenu() {
        val mode = antigravityLoginMode(0, help)
        assertEquals(AntigravityLoginMode.COMMAND, mode)
        assertEquals(mode, antigravityLoginMode(0, help.replace("antigravity login", "agy login")))
        assertEquals(listOf(RuntimeInstaller.AGY_GUEST_PATH, "login", "--no-browser"), mode.command())
        assertEquals(listOf(RuntimeInstaller.AGY_GUEST_PATH, "login", "--help"), antigravityLoginHelpCommand())
    }

    @Test fun legacyOrUnrelatedHelpDoesNotEnableTheDirectCommand() {
        assertEquals(AntigravityLoginMode.TERMINAL, antigravityLoginMode(1, help))
        assertEquals(AntigravityLoginMode.TERMINAL, antigravityLoginMode(0, help.replace("antigravity login", "antigravity agent")))
        assertEquals(AntigravityLoginMode.TERMINAL, antigravityLoginMode(0, help.replace("--no-browser", "--no-browser-preview")))
        assertEquals(listOf(RuntimeInstaller.AGY_GUEST_PATH), AntigravityLoginMode.TERMINAL.command())
    }

    @Test fun theCodeIsWrittenAsOneLineInTheSameProcess() {
        assertArrayEquals("synthetic-code\n".toByteArray(), AntigravityLoginMode.COMMAND.codeInput("synthetic-code"))
        assertArrayEquals("synthetic-code\r\n".toByteArray(), AntigravityLoginMode.TERMINAL.codeInput("synthetic-code"))
    }

    @Test fun plainTextLoginNeedsNoTerminalHandshakeAndPreservesTheUrl() {
        val url = "https://accounts.google.com/o/oauth2/auth?client_id=test.apps.googleusercontent.com" +
            "&code_challenge=test-challenge&state=test%2Bstate&response_type=code"
        assertEquals(url, extractGoogleOAuthUrl("Open this URL in your browser:\n$url\n\nEnter authorization code: "))
        assertNull(extractGoogleOAuthUrl("Open this URL:\n" + url.replace("accounts.google.com", "example.com")))
    }
}
