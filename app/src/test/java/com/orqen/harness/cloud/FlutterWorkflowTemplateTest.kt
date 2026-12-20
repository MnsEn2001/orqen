package com.orqen.harness.cloud

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FlutterWorkflowTemplateTest {
    @get:Rule val temp = TemporaryFolder()

    private fun fixture(): File = temp.newFolder().canonicalFile.apply {
        resolve(".git").mkdir()
        put("pubspec.yaml", "name: demo\ndependencies:\n  flutter:\n    sdk: flutter\n")
        put("lib/main.dart", "void main() {}")
        put("android/app/build.gradle.kts", "")
        put("ios/Runner.xcodeproj/project.pbxproj", "")
    }

    private fun File.put(path: String, content: String) {
        resolve(path).apply {
            parentFile!!.mkdirs()
            writeText(content)
        }
    }

    @Test fun generatesReadOnlyVerificationForRelevantDefaultBranchPushesAndManualRuns() {
        val root = fixture()
        assertTrue(FlutterWorkflowTemplate.install(root))
        assertFalse(FlutterWorkflowTemplate.install(root))
        val yaml = root.resolve(FlutterWorkflowTemplate.PATH).readText()
        assertTrue(yaml.contains("workflow_dispatch:"))
        assertTrue(yaml.contains("contents: read"))
        assertTrue(yaml.contains("flutter build apk --debug"))
        assertTrue(yaml.contains("flutter build ios --simulator --no-codesign"))
        assertTrue(yaml.contains("runs-on: macos-15"))
        assertFalse(yaml.contains("secrets."))
        assertFalse(yaml.contains("pull_request"))
        assertTrue(yaml.contains("push:"))
        assertTrue(yaml.contains("github.ref_name == github.event.repository.default_branch"))
        assertTrue(yaml.contains("- '.github/workflows/orqen-flutter-verify.yml'"))
    }

    @Test fun doesNotReplaceWorkflowAtOwnedPath() {
        val root = fixture()
        root.put(FlutterWorkflowTemplate.PATH, "# custom")
        assertThrows(IllegalArgumentException::class.java) { FlutterWorkflowTemplate.install(root) }
        assertEquals("# custom", root.resolve(FlutterWorkflowTemplate.PATH).readText())
    }

    @Test fun rejectsMissingPlatformAndNestedProject() {
        val root = fixture()
        assertFalse(FlutterWorkflowTemplate.supports(root.resolve("android")))
        root.resolve("ios").deleteRecursively()
        assertFalse(FlutterWorkflowTemplate.supports(root))
        assertFalse(root.resolve(".github").exists())
    }

    @Test fun monorepoUsesOnlyTheRecognizedMobileDirectory() {
        val root = temp.newFolder().canonicalFile
        val app = fixture()
        root.resolve(".git").mkdir()
        root.resolve("apps").mkdir()
        assertTrue(app.renameTo(root.resolve("apps/mobile")))
        assertTrue(FlutterWorkflowTemplate.install(root))
        val yaml = root.resolve(FlutterWorkflowTemplate.PATH).readText()
        assertTrue(yaml.contains("working-directory: apps/mobile"))
        assertTrue(yaml.contains("path: apps/mobile/build/app/outputs/flutter-apk/app-debug.apk"))
        assertTrue(yaml.contains("- 'apps/mobile/lib/**'"))
    }

    @Test fun rejectsSymlinkWorkflowDirectory() {
        val root = fixture()
        val target = temp.newFolder()
        Files.createSymbolicLink(root.resolve(".github").toPath(), target.toPath())
        assertThrows(IllegalArgumentException::class.java) { FlutterWorkflowTemplate.install(root) }
        assertTrue(target.list()!!.isEmpty())
    }
}
