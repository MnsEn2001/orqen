package com.orqen.harness.runtime

import android.content.Context
import android.content.Intent
import org.robolectric.RuntimeEnvironment
import com.orqen.harness.R
import com.orqen.harness.ui.launchAntigravityBrowser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AntigravityOAuthRecoveryTest {
    private val url = "https://accounts.google.com/o/oauth2/v2/auth?client_id=test&code_challenge=test&state=test-state&redirect_uri=http%3A%2F%2Flocalhost%3A8484"

    @Test fun shortTerminalQueriesAndChunkBoundaries() {
        val initial = readTerminalQueries("hi\u001b[?202", 0)
        assertEquals("", initial.reply)
        val complete = "hi\u001b[?2026\$p\u001b[?u"
        val answered = readTerminalQueries(complete, initial.nextOffset)
        assertEquals("\u001b[?2026;1\$y\u001b[?1u", answered.reply)
        assertEquals("", readTerminalQueries(complete, answered.nextOffset).reply)
        val arrow = "❯".toByteArray()
        assertEquals(0, completeTerminalUtf8Bytes(arrow, 2))
        assertEquals(3, completeTerminalUtf8Bytes(arrow, 3))
    }

    @Test fun handlesAnsiAndDifferentMenuWithoutAHandshake() {
        assertTrue(isGoogleOAuthSelected("Select login method:\r\n   ❯ 1) Google OAuth\r\n     API key"))
        assertFalse(isGoogleOAuthSelected("Select login method:\n❯ 1. API key\n   2. Google OAuth"))
        assertEquals(url, extractGoogleOAuthUrl("\u001b[32m" + url.substringBefore("&redirect") +
            "\r\n    &redirect" + url.substringAfter("&redirect") + "\u001b[0m\nCopy this link"))
    }

    @Test fun keepsTrailingParametersAndNeverAppendsLabelsToState() {
        val stateLast = url.substringBefore("&redirect")
        assertEquals(stateLast, extractGoogleOAuthUrl(stateLast + "\r\nCopy and paste the URL below"))
        assertEquals(url, extractGoogleOAuthUrl(url + "\nContinue"))
        assertNull(extractGoogleOAuthUrl(url.replace("accounts.google.com", "accounts.google.com.example.org")))
        assertNull(extractGoogleOAuthUrl(url.replace("&state=test-state", "")))
        assertNull(extractGoogleOAuthUrl(url + "&state=other-state"))
    }

    @Test fun launchesExternalBrowsableIntentOnlyForValidatedUrl() {
        val app = RuntimeEnvironment.getApplication()
        val shadow = shadowOf(app)
        assertEquals(R.string.agy_browser_invalid, launchAntigravityBrowser(app, "https://example.org/"))
        assertNull(shadow.nextStartedActivity)
        assertNull(launchAntigravityBrowser(app as Context, url))
        val auth = shadow.nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, auth.action)
        assertEquals(url, auth.dataString)
        assertTrue(auth.hasCategory(Intent.CATEGORY_BROWSABLE))
        assertTrue((auth.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertNull(launchAntigravityBrowser(app, url))
        assertEquals(url, shadow.nextStartedActivity.dataString)
    }

    @Test fun modelsMustProvidePositiveEvidenceDespiteZeroExitCode() {
        assertEquals(AntigravitySignInCheck.UNKNOWN, antigravitySignInCheck("Fetching available models…", 0))
        assertEquals(AntigravitySignInCheck.UNKNOWN, antigravitySignInCheck("Error: timeout", 0))
        assertEquals(AntigravitySignInCheck.SIGNED_IN, antigravitySignInCheck("Available models:\ngemini-4-argon-high", 0))
    }
}
