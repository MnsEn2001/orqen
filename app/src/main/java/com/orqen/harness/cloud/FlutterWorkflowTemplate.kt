package com.orqen.harness.cloud

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW

/** App-owned, opt-in verification only. This never signs a distribution build or deploys. */
object FlutterWorkflowTemplate {
    const val PATH = ".github/workflows/orqen-flutter-verify.yml"
    private const val FLUTTER_VERSION = "3.38.5"
    private val flutterSdk = Regex("""(?m)^ {4,}sdk:\s*flutter\s*(?:#.*)?$""")

    fun supports(root: File): Boolean = projectDirectory(root) != null

    private fun projectDirectory(root: File): String? = runCatching {
        val path = root.toPath().toAbsolutePath()
        if (path != path.normalize() || !Files.isDirectory(path, NOFOLLOW_LINKS) || path != path.toRealPath()) {
            return null
        }
        val git = path.resolve(".git")
        if (!Files.isDirectory(git, NOFOLLOW_LINKS) && !Files.isRegularFile(git, NOFOLLOW_LINKS)) return null
        val matches = listOf(".", "apps/mobile").filter { isFlutterApp(path.resolve(it).normalize()) }
        matches.singleOrNull()
    }.getOrNull()

    private fun isFlutterApp(path: Path): Boolean {
        if (!Files.isDirectory(path, NOFOLLOW_LINKS) || path != path.toRealPath()) return false
        val spec = path.resolve("pubspec.yaml")
        return Files.isRegularFile(spec, NOFOLLOW_LINKS) && Files.size(spec) in 1L..131072L &&
            flutterSdk.containsMatchIn(spec.toFile().readText()) &&
            listOf("lib", "android", "ios").all { Files.isDirectory(path.resolve(it), NOFOLLOW_LINKS) } &&
            listOf("lib/main.dart", "ios/Runner.xcodeproj/project.pbxproj").all {
                val candidate = path.resolve(it)
                Files.isRegularFile(candidate, NOFOLLOW_LINKS) && candidate == candidate.toRealPath()
            } &&
            listOf("android/app/build.gradle", "android/app/build.gradle.kts").any {
                val candidate = path.resolve(it)
                Files.isRegularFile(candidate, NOFOLLOW_LINKS) && candidate == candidate.toRealPath()
            }
    }

    /** Returns false if the exact managed workflow is already present. Never replaces existing files. */
    @Synchronized
    fun install(root: File): Boolean {
        require(supports(root)) { "Expected one Flutter Android and iOS app at the Git root or apps/mobile" }
        val base = root.toPath().toAbsolutePath()
        fun ensureDirectory(path: Path): Path {
            if (!Files.exists(path, NOFOLLOW_LINKS)) Files.createDirectory(path)
            require(Files.isDirectory(path, NOFOLLOW_LINKS) && path == path.toRealPath()) {
                "Workflow directory is not a regular directory"
            }
            return path
        }
        val folder = ensureDirectory(ensureDirectory(base.resolve(".github")).resolve("workflows"))
        val file = folder.resolve("orqen-flutter-verify.yml")
        val contents = render(root).toByteArray(Charsets.UTF_8)
        if (Files.exists(file, NOFOLLOW_LINKS)) {
            require(Files.isRegularFile(file, NOFOLLOW_LINKS) && Files.size(file) == contents.size.toLong() &&
                Files.readAllBytes(file).contentEquals(contents)) { "Existing workflow will not be overwritten" }
            return false
        }
        Files.write(file, contents, CREATE_NEW)
        return true
    }

    fun render(root: File): String =
        render(requireNotNull(projectDirectory(root)) { "Expected one Flutter app at the Git root or apps/mobile" })

    fun render(): String = render(".")

    private fun render(directory: String): String {
        val prefix = if (directory == ".") "" else "apps/mobile/"
        return """
        # Managed by Orqen: Flutter verification v1.
        name: Orqen Flutter Verify
        on:
          workflow_dispatch:
          push:
            paths:
              - '$PATH'
              - '${prefix}pubspec.yaml'
              - '${prefix}pubspec.lock'
              - '${prefix}analysis_options.yaml'
              - '${prefix}lib/**'
              - '${prefix}test/**'
              - '${prefix}android/**'
              - '${prefix}ios/**'
        permissions:
          contents: read

        jobs:
          android:
            if: ${'$'}{{ github.event_name == 'workflow_dispatch' || github.ref_name == github.event.repository.default_branch }}
            runs-on: ubuntu-24.04
            timeout-minutes: 30
            steps:
              - uses: actions/checkout@11bd71901bbe5b1630ceea73d27597364c9af683
                with:
                  persist-credentials: false
              - name: Set up Flutter and JDK 17
                shell: bash
                run: |
                  set -euo pipefail
                  test -x "${'$'}JAVA_HOME_17_X64/bin/java"
                  printf 'JAVA_HOME=%s\n' "${'$'}JAVA_HOME_17_X64" >> "${'$'}GITHUB_ENV"
                  printf '%s/bin\n' "${'$'}JAVA_HOME_17_X64" >> "${'$'}GITHUB_PATH"
                  git clone --depth 1 --branch "$FLUTTER_VERSION" https://github.com/flutter/flutter.git "${'$'}RUNNER_TEMP/flutter"
                  printf '%s/flutter/bin\n' "${'$'}RUNNER_TEMP" >> "${'$'}GITHUB_PATH"
              - name: Verify and build a debug APK
                working-directory: $directory
                shell: bash
                run: |
                  set -euo pipefail
                  flutter --version
                  flutter pub get
                  flutter analyze
                  if [ -d test ]; then flutter test; fi
                  flutter build apk --debug
              - uses: actions/upload-artifact@ea165f8d65b6e75b540449e92b4886f43607fa02
                with:
                  name: orqen-flutter-debug-apk
                  path: ${prefix}build/app/outputs/flutter-apk/app-debug.apk
                  if-no-files-found: error
                  retention-days: 7

          ios:
            if: ${'$'}{{ github.event_name == 'workflow_dispatch' || github.ref_name == github.event.repository.default_branch }}
            runs-on: macos-15
            timeout-minutes: 30
            steps:
              - uses: actions/checkout@11bd71901bbe5b1630ceea73d27597364c9af683
                with:
                  persist-credentials: false
              - name: Set up Flutter
                shell: bash
                run: |
                  set -euo pipefail
                  git clone --depth 1 --branch "$FLUTTER_VERSION" https://github.com/flutter/flutter.git "${'$'}RUNNER_TEMP/flutter"
                  printf '%s/flutter/bin\n' "${'$'}RUNNER_TEMP" >> "${'$'}GITHUB_PATH"
              - name: Build unsigned iOS simulator app
                working-directory: $directory
                shell: bash
                run: |
                  set -euo pipefail
                  flutter --version
                  flutter pub get
                  flutter build ios --simulator --no-codesign
                  ditto -c -k --keepParent build/ios/iphonesimulator/Runner.app "${'$'}RUNNER_TEMP/orqen-ios-simulator.zip"
              - uses: actions/upload-artifact@ea165f8d65b6e75b540449e92b4886f43607fa02
                with:
                  name: orqen-flutter-ios-simulator
                  path: ${'$'}{{ runner.temp }}/orqen-ios-simulator.zip
                  if-no-files-found: error
                  retention-days: 7
    """.trimIndent() + "\n"
    }
}
