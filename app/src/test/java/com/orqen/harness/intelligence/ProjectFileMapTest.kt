package com.orqen.harness.intelligence

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProjectFileMapTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun ranksAnExplicitPathOverADuplicateBasename() {
        val root = temporary.newFolder()
        root.make("features/auth/LoginScreen.kt")
        root.make("sample/LoginScreen.kt")
        assertEquals("features/auth/LoginScreen.kt",
            ProjectFileMap.shortlist(root, "Please fix features/auth/LoginScreen.kt").first())
    }

    @Test fun matchesThaiToRelevantFilenames() {
        val root = temporary.newFolder()
        root.make("src/LoginScreen.kt")
        root.make("src/login/GeneralScreen.kt")
        root.make("src/WelcomeScreen.kt")
        root.make("README.md")
        assertEquals(listOf("src/LoginScreen.kt", "src/login/GeneralScreen.kt"),
            ProjectFileMap.shortlist(root, "ช่วยแก้ส่วนล็อกอินให้หน่อย"))
    }

    @Test fun skipsSymlinksPrivatePathsGeneratedFilesAndContents() {
        val root = temporary.newFolder()
        val outside = temporary.newFolder()
        outside.make("Authentication.kt")
        Files.createSymbolicLink(root.toPath().resolve("linked"), outside.toPath())
        Files.createSymbolicLink(root.toPath().resolve("Aliased.kt"), outside.toPath().resolve("Authentication.kt"))
        root.make(".git/Authentication.kt")
        root.make("private/Authentication.kt")
        root.make("build/Authentication.kt")
        root.make("app/AuthSecrets.kt")
        root.make("app/credentials/Auth.kt")
        root.make("app/Auth.kt", "DO_NOT_SEND_THIS_FILE_CONTENT")
        val hint = ProjectFileMap.prompt(root, "fix Auth.kt")
        assertTrue(hint.contains("app/Auth.kt"))
        assertFalse(hint.contains("DO_NOT_SEND_THIS_FILE_CONTENT"))
        assertEquals(listOf("app/Auth.kt"), ProjectFileMap.shortlist(root, "fix Auth.kt"))
        assertTrue(ProjectFileMap.shortlist(root, "authentication aliased").isEmpty())
    }

    @Test fun boundsHintsAndFallsBackToFewLandmarks() {
        val root = temporary.newFolder()
        repeat(65) { root.make("src/${"authentication".repeat(8)}$it.kt") }
        root.make("README.md")
        root.make("package.json")
        root.make("main.py")
        root.make("index.html")
        val result = ProjectFileMap.shortlist(root, "authentication".repeat(8))
        assertTrue(result.isNotEmpty())
        assertTrue(result.size <= 8)
        assertTrue(result.sumOf { it.length + 3 } <= 620)
        val fallback = ProjectFileMap.shortlist(root, "never seen concept")
        assertEquals(3, fallback.size)
        assertFalse(fallback.any { it.startsWith("src/") })
    }

    @Test fun isolatesProjectsAndIncludesWorkflows() {
        val root = temporary.newFolder()
        val another = temporary.newFolder()
        another.make("src/LoginScreen.kt")
        root.make(".github/workflows/android-build.yml")
        assertEquals(listOf(".github/workflows/android-build.yml"),
            ProjectFileMap.shortlist(root, "เปลี่ยน android-build.yml"))
        assertFalse(ProjectFileMap.prompt(root, "LoginScreen.kt").contains("LoginScreen.kt"))
    }

    private fun File.make(path: String, body: String = "// test") {
        resolve(path).apply { parentFile.mkdirs(); writeText(body) }
    }
}
