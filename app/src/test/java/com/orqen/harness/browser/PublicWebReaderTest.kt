package com.orqen.harness.browser

import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress

class PublicWebReaderTest {
    @Test fun normalizesVisibleLinksWithoutAllowingOtherTargetsOnTheSameHost() {
        val target = requireNotNull(PublicWebReader.target("https://example.com/help#faq", null))
        assertEquals("https://example.com/help", target.toString())
        assertTrue(PublicWebReader.authorizes("อ่าน [คู่มือ](https://example.com/help#faq) ให้ที", target))
        assertTrue(PublicWebReader.authorizes("Open http://example.com/help.", target))
        assertFalse(PublicWebReader.authorizes("Open https://example.com/other", target))
        assertFalse(PublicWebReader.authorizes("Look at example.com", target))
    }

    @Test fun looksUpAnExactPlayStorePackageWithoutInstallingAnything() {
        val play = requireNotNull(PublicWebReader.target(null, "org.godotengine.editor.v4"))
        assertEquals("https://play.google.com/store/apps/details?id=org.godotengine.editor.v4", play.toString())
        assertTrue(PublicWebReader.authorizes("เช็ก org.godotengine.editor.v4 ใน Google Play", play))
        assertFalse(PublicWebReader.authorizes("ตรวจ Play Store org.godotengine.editor.v40", play))
        assertFalse(PublicWebReader.authorizes("แก้ package org.godotengine.editor.v4", play))
        assertNull(PublicWebReader.target(null, "org.godotengine.editor.v4&other=one"))
        assertNull(PublicWebReader.target("https://example.com", "org.example.app"))
    }

    @Test fun refusesNonWebUrlsPrivilegedOriginsAndExplicitCredentials() {
        for (input in listOf("file:///etc/passwd", "content://private/app", "market://details?id=a.b",
            "https://127.0.0.1/", "https://[::1]/", "https://192.168.0.1/",
            "https://printer.local/docs", "https://service.internal/docs", "https://orqen.workspace/ws/index.html", "https://example.com:8443/",
            "https://hello@example.com/", "https://@example.com/", "https://example.com/?access_token=private")) {
            assertNull(input, PublicWebReader.safeUrl(input))
        }
    }

    @Test fun blocksPrivateAndReservedDnsResultsInTheConnectionLookup() {
        for (address in listOf("127.0.0.1", "10.1.1.1", "169.254.169.254", "100.100.100.200",
            "198.18.0.1", "192.0.2.1", "172.16.0.1", "224.0.0.1", "255.255.255.255", "2001:db8::1",
            "::ffff:127.0.0.1", "64:ff9b::a9fe:a9fe")) {
            assertFalse(address, PublicWebReader.isPublicAddress(InetAddress.getByName(address)))
        }
        assertTrue(PublicWebReader.isPublicAddress(InetAddress.getByName("1.1.1.1")))
    }

    @Test fun declinesCrossOriginPrivateAndDowngradeRedirects() {
        val start = requireNotNull(PublicWebReader.safeUrl("https://example.com/"))
        assertEquals("https://example.com/article", PublicWebReader.redirect(start, "/article").toString())
        assertEquals("https://www.example.com/", PublicWebReader.redirect(start, "https://www.example.com/").toString())
        assertNull(PublicWebReader.redirect(start, "http://example.com/"))
        assertNull(PublicWebReader.redirect(start, "https://unrelated.example.net/"))
        assertNull(PublicWebReader.redirect(start, "//127.0.0.1/"))
        assertNull(PublicWebReader.redirect(start, "/private?signature=auth"))
    }
}
