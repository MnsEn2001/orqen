package com.orqen.harness.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildLogParserTest {
    private val kotlinLog = """
        > Task :app:compileDebugKotlin FAILED
        e: file:///home/runner/work/mobile-app/mobile-app/app/src/main/java/com/example/MainActivity.kt:42:17 Unresolved reference: missingThing
        e: file:///home/runner/work/mobile-app/mobile-app/app/src/main/java/com/example/MainActivity.kt:50:5 Type mismatch: inferred type is String but Int was expected
        FAILURE: Build failed with an exception.
        * What went wrong:
        Execution failed for task ':app:compileDebugKotlin'.
    """.trimIndent()

    @Test
    fun extractsKotlinDiagnosticsWithRelativePathsAndLocations() {
        val diagnostics = BuildLogParser.extract(kotlinLog)
        assertEquals(2, diagnostics.size)
        val first = diagnostics.first()
        assertEquals("app/src/main/java/com/example/MainActivity.kt", first.file)
        assertEquals(42, first.line)
        assertEquals(17, first.column)
        assertTrue(first.message.contains("Unresolved reference"))
        assertTrue(BuildLogParser.isActionable(first))
    }

    @Test
    fun extractsJavaAndXmlDiagnostics() {
        val log = """
            app/src/main/java/com/example/Foo.java:12: error: cannot find symbol
            app/src/main/res/values/strings.xml:7: error: resource string/bar not found
        """.trimIndent()
        val diagnostics = BuildLogParser.extract(log)
        assertTrue(diagnostics.any { it.file == "app/src/main/java/com/example/Foo.java" && it.line == 12 })
        assertTrue(diagnostics.any { it.file == "app/src/main/res/values/strings.xml" && it.line == 7 })
    }

    @Test
    fun fallsBackToGradleFailureSummaryWhenNoSourceLocationExists() {
        val log = """
            > Task :app:processDebugResources FAILED
            FAILURE: Build failed with an exception.
            * What went wrong:
            Execution failed for task ':app:processDebugResources'.
            > A failure occurred while executing com.android.build.gradle.internal.tasks.Workers

            * Try:
            Run with --stacktrace option to get the stack trace.
        """.trimIndent()
        val diagnostics = BuildLogParser.extract(log)
        assertTrue(diagnostics.isNotEmpty())
        assertFalse(BuildLogParser.actionable(diagnostics).isNotEmpty())
    }

    @Test
    fun classifiesInfrastructureFailuresThatAiCannotFix() {
        assertEquals(
            UnrecoverableBuildReason.EXHAUSTED_QUOTA,
            BuildLogParser.unrecoverableReason("API rate limit exceeded for user"),
        )
        assertEquals(
            UnrecoverableBuildReason.MISSING_PERMISSIONS,
            BuildLogParser.unrecoverableReason("remote: Permission to EnJirad/repo.git denied"),
        )
        assertEquals(
            UnrecoverableBuildReason.MISSING_PERMISSIONS,
            BuildLogParser.unrecoverableReason("Resource not accessible by integration"),
        )
        assertEquals(
            UnrecoverableBuildReason.GITHUB_SERVICE_UNAVAILABLE,
            BuildLogParser.unrecoverableReason("Service Unavailable"),
        )
        assertEquals(
            UnrecoverableBuildReason.GITHUB_AUTHENTICATION,
            BuildLogParser.unrecoverableReason("anything", httpStatus = 401),
        )
        assertEquals(
            UnrecoverableBuildReason.MISSING_PERMISSIONS,
            BuildLogParser.unrecoverableReason("anything", httpStatus = 403),
        )
        assertNull(BuildLogParser.unrecoverableReason(kotlinLog))
    }

    @Test
    fun timestampedSettingsErrorWinsOverIncidentalSigningNoiseButNotActualSigningFailure() {
        val source = "\uFEFF2026-12-13T11:49:47.6760573Z \u001b[31me: file:///home/runner/work/demo/demo/settings.gradle.kts:9:5: Unresolved reference: it\u001b[0m"
        val log = "2026-12-13T11:49:46.000Z checking signingConfig and keystore elsewhere\n$source"
        val diagnostic = BuildLogParser.actionable(BuildLogParser.extract(log)).single()
        assertEquals("settings.gradle.kts", diagnostic.file)
        assertEquals(9, diagnostic.line)
        assertEquals(5, diagnostic.column)
        assertEquals("Unresolved reference: it", diagnostic.message)
        assertNull(BuildLogParser.unrecoverableReason(log))
        assertEquals(UnrecoverableBuildReason.SIGNING_IDENTITY,
            BuildLogParser.unrecoverableReason(log + "\n::error::ORQEN_APK_SIGNING_BLOCKED: Invalid APK versionCode."))
        assertFalse(BuildLogParser.isActionable(BuildDiagnostic("test", "../../settings.gradle.kts")))
        assertFalse(BuildLogParser.isActionable(BuildDiagnostic("test", ".github/settings.gradle.kts")))
    }

    @Test
    fun dependencyFailureAndSigningSetupEchoAreNotEvidenceOfMissingKeys() {
        val noise = """
            > Task :app:checkDebugAarMetadata FAILED
            > Could not resolve all files for configuration ':app:debugRuntimeClasspath'.
            echo "keystore signingConfig"
        """.trimIndent()
        assertNull(BuildLogParser.unrecoverableReason(noise))
        assertEquals(UnrecoverableBuildReason.MISSING_SECRETS,
            BuildLogParser.unrecoverableReason("::error::Required secret CI_TOKEN is not set."))
    }

    @Test
    fun identicalDiagnosticDoesNotBecomeNewJustBecauseItsLineMoved() {
        val old = BuildDiagnostic("Cannot infer type", "app/src/Foo.kt", 3)
        val moved = old.copy(line = 8)
        assertEquals(BuildLogParser.failureSignature(listOf(old), ""), BuildLogParser.failureSignature(listOf(moved), ""))
    }

    @Test
    fun failureSignatureIsStableForTheSameDiagnostics() {
        val first = BuildLogParser.failureSignature(BuildLogParser.extract(kotlinLog), kotlinLog)
        val second = BuildLogParser.failureSignature(BuildLogParser.extract("prefix\n$kotlinLog"), "prefix\n$kotlinLog")
        assertEquals(first, second)
    }

    @Test
    fun repairPromptCarriesLocationsAndRulesForTheAgent() {
        val diagnostics = BuildLogParser.extract(kotlinLog)
        val prompt = BuildLogParser.repairPrompt(
            projectName = "Mobile App",
            branch = "main",
            commitSha = "abc1234",
            diagnostics = diagnostics,
            attempt = 1,
        )
        assertTrue(prompt.contains("Mobile App"))
        assertTrue(prompt.contains("main"))
        assertTrue(prompt.contains("abc1234"))
        assertTrue(prompt.contains("MainActivity.kt:42"))
        assertTrue(prompt.contains("Do not delete project data"))
        assertTrue(prompt.contains("edit only the files needed"))
    }

    @Test
    fun excerptOfHugeLogsStaysBounded() {
        val huge = (1..20_000).joinToString("\n") { "line $it ordinary output" } +
            "\ne: /repo/app/Main.kt:3:1 unresolved reference: nope"
        val excerpt = BuildLogParser.excerpt(huge, maxChars = 2_000)
        assertTrue(excerpt.length <= 2_000)
        assertTrue(excerpt.contains("Main.kt"))
    }
    @Test
    fun recognizesSigningSetupAndMismatchWithoutReadingSecretValues() {
        fun classify(details: String) = BuildLogParser.signingFailureDiagnosis(
            "2026-12-13T11:40:22.012Z ##[error]ORQEN_APK_SIGNING_BLOCKED: $details"
        )
        assertEquals(SigningFailureDiagnosis.IDENTITY_VARIABLES, classify(
            "Set Actions variables PROJECT_APK_SIGNER_SHA256 and PROJECT_APK_PACKAGE from the installed APK."
        ))
        assertEquals(SigningFailureDiagnosis.KEY_SECRETS, classify(
            "Set Actions secrets PROJECT_APK_KEYSTORE_B64, PROJECT_APK_STORE_PASSWORD and PROJECT_APK_KEY_ALIAS for the original key."
        ))
        assertEquals(SigningFailureDiagnosis.KEY_FORMAT_OR_CREDENTIALS, classify(
            "Signing failed. Check the original keystore, alias and passwords."
        ))
        assertEquals(SigningFailureDiagnosis.CERTIFICATE_MISMATCH, classify(
            "The APK certificate does not match the pinned installed certificate. No APK will be published."
        ))
        assertEquals(SigningFailureDiagnosis.PACKAGE_MISMATCH, classify(
            "The APK applicationId differs from the pinned package."
        ))
        assertEquals(SigningFailureDiagnosis.VERSION_CODE, classify(
            "APK versionCode is below the migration floor."
        ))
        assertEquals(SigningFailureDiagnosis.UNKNOWN, classify("This run produced no signing input."))
        assertEquals(null, BuildLogParser.signingFailureDiagnosis(
            "2026-12-13T11:40:22.002Z fail_signing() { printf '::error::ORQEN_APK_SIGNING_BLOCKED: %s'; }"
        ))
    }
}
