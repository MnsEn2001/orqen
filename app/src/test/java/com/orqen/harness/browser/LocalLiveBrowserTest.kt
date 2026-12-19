package com.orqen.harness.browser

import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class LocalLiveBrowserTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun localQaOriginAndFilesStayInsideOneProjectRun() {
        val origin = LocalPreviewQaPolicy.originForTag(LocalPreviewQaPolicy.sessionTag("a"))!!
        val other = LocalPreviewQaPolicy.originForTag(LocalPreviewQaPolicy.sessionTag("b"))!!
        assertNotEquals(origin, other)
        assertEquals("pages/test.html", LocalPreviewQaPolicy.assetPath(origin, "$origin/ws/pages/test.html"))
        assertNull(LocalPreviewQaPolicy.assetPath(origin, "$other/ws/pages/test.html"))
        assertNull(LocalPreviewQaPolicy.assetPath(origin, "https://example.org/ws/pages/test.html"))
        assertNull(LocalPreviewQaPolicy.assetPath(origin, "$origin/ws/%2e%2e/private.html"))
        assertNull(LocalPreviewQaPolicy.assetPath(origin, "$origin/ws/.git/config.js"))
        assertNull(LocalPreviewQaPolicy.assetPath(origin, "$origin/ws/api-token.js"))
        val normal = folder.newFile("index.html")
        assertTrue(LocalPreviewQaPolicy.safeLocalFile(folder.root, normal.name))
        Files.createSymbolicLink(folder.root.resolve("alias.html").toPath(), normal.toPath())
        assertFalse(LocalPreviewQaPolicy.safeLocalFile(folder.root, "alias.html"))
        assertTrue(LocalPreviewQaPolicy.CSP.contains("connect-src 'none'"))
        assertTrue(LocalPreviewQaPolicy.CSP.contains("form-action 'none'"))
    }

    @Test fun visualIntentIsExplicitAndImageDeliveryIsBoundedToSupportedRoutes() {
        assertTrue(ChatBrowserEvidence.visualReviewRequested("ช่วยตรวจภาพหน้าจอ ดูสีและปุ่มที่ซ้อนกัน"))
        assertFalse(ChatBrowserEvidence.visualReviewRequested("อธิบายว่าภาพหน้าจอใช้ทำอะไร"))
        assertTrue(ChatBrowserEvidence.interactiveTestRequested("ช่วยลองใช้งานหน้าเว็บ"))
        assertTrue(com.orqen.harness.ui.ProjectTurn.requestsProjectChanges("ช่วยแก้หน้าเว็บแล้วลองกดปุ่มให้ดู"))
        assertTrue(ChatBrowserEvidence.nativeClaudeImagePath(
            ProviderProfile(ProviderKind.CLAUDE, model = "claude-sonnet-4-6")))
        assertFalse(ChatBrowserEvidence.nativeClaudeImagePath(
            ProviderProfile(ProviderKind.CUSTOM, model = "claude-sonnet-4-6")))
        val narrow = GuardedBrowserMcpClient("p", "unused", "fixture", {}, allowVisualCapture = true)
        assertTrue(narrow.reserveVisualCapture())
        assertTrue(narrow.reserveVisualCapture())
        assertFalse(narrow.reserveVisualCapture())
        assertFalse(GuardedBrowserMcpClient("p", "unused", "fixture", {}).reserveVisualCapture())
    }
}
