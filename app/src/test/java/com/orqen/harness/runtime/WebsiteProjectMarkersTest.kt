package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class WebsiteProjectMarkersTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun detectsWebModuleBesideAndroidWithoutTreatingGeneratedPagesAsWeb() {
        val root = tmp.newFolder()
        root.resolve("android").mkdir()
        root.resolve("android/build.gradle").writeText("plugins {}")
        root.resolve("build").mkdir()
        root.resolve("build/index.html").writeText("<p>generated</p>")
        assertFalse(WebsiteProjectMarkers.detect(root))
        root.resolve("frontend").mkdir()
        root.resolve("frontend/package.json").writeText("""{"dependencies":{"react":"1"}}""")
        assertTrue(WebsiteProjectMarkers.detect(root))
    }

    @Test fun ignoresUnrelatedNodeScriptsAndExternalLinks() {
        val root = tmp.newFolder()
        root.resolve("package.json").writeText("""{"dependencies":{"lodash":"1"}}""")
        val outside = tmp.newFolder()
        outside.resolve("index.html").writeText("<p>outside</p>")
        Files.createSymbolicLink(root.resolve("external").toPath(), outside.toPath())
        assertFalse(WebsiteProjectMarkers.detect(root))
    }
}
