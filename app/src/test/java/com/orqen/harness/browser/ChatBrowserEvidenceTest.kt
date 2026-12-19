package com.orqen.harness.browser

import org.junit.Assert.*
import org.junit.Test

class ChatBrowserEvidenceTest {
    @Test fun requestsMustAskForTheActivePageAndNeverChangeItsDestination() {
        assertTrue(ChatBrowserEvidence.requested("ช่วยตรวจหน้าเว็บที่เปิดอยู่"))
        assertTrue(ChatBrowserEvidence.requested("Read this page"))
        assertFalse(ChatBrowserEvidence.requested("Make a web page"))
        assertFalse(ChatBrowserEvidence.matchesRequestedPage("Read this page https://other.example/", "https://page.example/"))
        assertTrue(ChatBrowserEvidence.matchesRequestedPage("Read this page https://page.example/", "https://page.example/"))
    }

    @Test fun blockedPagesAndAuthenticationInputsCannotBeReadOrShared() {
        assertNull(ChatBrowserEvidence.consentedOrigin("https://example.com/login?token=x"))
        assertNull(ChatBrowserEvidence.consentedOrigin("https://accounts.google.com/"))
        assertNull(ChatBrowserEvidence.consentedOrigin("https://user:password@example.com/"))
        assertEquals("https://example.com", ChatBrowserEvidence.consentedOrigin("https://example.com/report?token=x"))
        val scrubbed = ChatBrowserEvidence.redactVisible("Read user@example.com and https://example.com/?token=secret.")
        assertFalse(scrubbed.contains("user@example.com"))
        assertFalse(scrubbed.contains("secret"))
        assertFalse(ChatBrowserEvidence.readVisibleScript.contains("document.cookie"))
    }

    @org.junit.Test fun explicitInteractiveTestingDoesNotFallBackToTextOnlyReading() {
        val task = "ช่วยทดสอบปุ่มในหน้าเว็บที่เปิดอยู่ ลองกดให้หน่อย"
        org.junit.Assert.assertTrue(ChatBrowserEvidence.interactiveTestRequested(task))
        org.junit.Assert.assertFalse(ChatBrowserEvidence.requested(task))
        org.junit.Assert.assertFalse(ChatBrowserEvidence.interactiveTestRequested("สมมติว่าทดสอบปุ่มในหน้าเว็บจะเป็นยังไง"))
        org.junit.Assert.assertTrue(ChatBrowserEvidence.requested("ตรวจหน้าเว็บที่เปิดอยู่"))
    }
}
