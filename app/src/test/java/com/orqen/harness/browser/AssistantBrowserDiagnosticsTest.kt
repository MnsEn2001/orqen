package com.orqen.harness.browser

import org.junit.Assert.*
import org.junit.Test

class AssistantBrowserDiagnosticsTest {
    @Test fun deniesChangedPageRendererOrProjectAfterReview() {
        val tab = BrowserTabState(tabId = "x", projectId = "p", profileId = "priv", url = "https://example.test/main?q=local")
        val grant = AssistantBrowserDiagnostics.Binding("p", "x", "https://example.test", tab.url, "priv", 7, 0)
        assertTrue(grant.matches(tab, 7))
        assertFalse(grant.matches(tab, 8))
        assertFalse(grant.matches(tab.copy(rendererGeneration = 1), 7))
        assertFalse(grant.matches(tab.copy(url = "https://example.test/another"), 7))
        assertFalse(grant.matches(tab.copy(projectId = "another"), 7))
        assertFalse(grant.matches(tab.copy(isLoading = true), 7))
    }

    @Test fun scrollingHasCanonicalBoundedVerticalArgument() {
        assertEquals(600, AssistantBrowserDiagnostics.scrollDelta("down", "600"))
        assertEquals(-1, AssistantBrowserDiagnostics.scrollDelta("up", "1"))
        listOf("0", "-1", "601", "001", "1.5", "1e2", " 1", "600000000").forEach {
            assertNull(AssistantBrowserDiagnostics.scrollDelta("up", it))
        }
        assertNull(AssistantBrowserDiagnostics.scrollDelta("left", "25"))
    }

    @Test fun summaryContainsOnlyCountsAndEnumeratedKindsFromConsentedTabGeneration() {
        val console = listOf(
            BrowserConsoleEntry("error", "TypeError: SECRET-LIKE-CONSOLE", tabId = "x", navigationGeneration = 2),
            BrowserConsoleEntry("error", "SyntaxError different tab", tabId = "foreign", navigationGeneration = 2),
            BrowserConsoleEntry("error", "SyntaxError previous navigation", tabId = "x", navigationGeneration = 1),
        )
        val network = listOf(
            BrowserNetworkEntry("https://example.test/?session=private", statusCode = 403, isError = true,
                errorDetail = "SECRET-LIKE-DETAIL", tabId = "x", navigationGeneration = 2),
            BrowserNetworkEntry("https://another.test", statusCode = 500, isError = true,
                tabId = "other", navigationGeneration = 2),
        )
        val result = AssistantBrowserDiagnostics.summary("x", 2, console, network)
        assertEquals(1, result.getInt("console_errors"))
        assertEquals(1, result.getInt("network_errors"))
        assertEquals(1, result.getJSONObject("http_error_codes").getInt("403"))
        assertEquals(1, result.getJSONObject("console_error_types").getInt("TypeError"))
        assertFalse(result.toString().contains("SECRET"))
        assertFalse(result.toString().contains("private"))
    }
}
