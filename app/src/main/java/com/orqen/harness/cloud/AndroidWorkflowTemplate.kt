package com.orqen.harness.cloud

import java.io.File

/**
 * Everything Orqen needs to build a project's APK on GitHub Actions.
 *
 * The plan is derived from the project on disk (never hardcoded), so generated
 * projects with a different module, variant, SDK level or native build still get
 * the correct Gradle task and APK output directory.
 */
data class AndroidBuildPlan(
    /** Gradle module path without the leading colon, e.g. `app` or `mobile`. */
    val modulePath: String,
    /** Build variant, e.g. `debug`. */
    val variant: String,
    /** Fully qualified Gradle task, e.g. `:app:assembleDebug`. */
    val buildTask: String,
    /** Unit-test task for the same variant, e.g. `:app:testDebugUnitTest`. */
    val unitTestTask: String,
    /** Directory (relative to the repository root) that receives the APK. */
    val apkOutputDir: String,
    val needsNdk: Boolean = false,
    val needsCmake: Boolean = false,
    val jdkVersion: Int = 17,
    val compileSdk: Int? = null,
    val minSdk: Int? = null,
    val targetSdk: Int? = null,
    val ndkVersion: String? = null,
    val namespace: String? = null,
    val applicationId: String? = null,
    val gradleWrapper: Boolean = false,
) {
    val moduleName: String get() = if (modulePath.isBlank()) "root" else modulePath.substringAfterLast('/')

    /** Task name without the module prefix; used for logs. */
    val taskName: String get() = buildTask.substringAfterLast(':')
}

object AndroidWorkflowTemplate {
    const val FIRST_WORKFLOW_PATH = ".github/workflows/gradle-build.yml"
    const val WORKFLOW_PATH = ".github/workflows/android-build.yml"
    const val TEMPLATE_RELATIVE_PATH = ".orqen/templates/android-build.yml"
    const val APK_ARTIFACT_NAME = "orqen-apk"
    const val APK_DIRECTORY = "orqen-artifacts"
    const val METADATA_FILE = "build-metadata.json"

    private const val D = "$"

    const val SIGNING_MARKER = "ORQEN_APK_SIGNING_V2"
    const val SIGNING_BLOCKED = "ORQEN_APK_SIGNING_BLOCKED"
    const val VERIFY_SIGNING_STEP = "Sign and verify the pinned APK identity"

    /** Gradle version used when a generated project does not ship a wrapper. */
    const val DEFAULT_GRADLE_VERSION = "8.14.3"

    /**
     * Detects the build plan for the Android project rooted at [root].
     *
     * Returns null when [root] does not contain a Gradle Android application
     * module, so callers can report a clear error instead of pushing a repository
     * that can never build.
     */
    fun detect(root: File): AndroidBuildPlan? {
        if (!root.isDirectory) return null
        val modules = candidateModules(root)
        if (modules.isEmpty()) return null
        val module = modules.first()
        val buildScript = module.gradleFile() ?: return null
        val text = runCatching { buildScript.readText() }.getOrDefault("")
        val settingsText = runCatching { root.settingsFile()?.readText().orEmpty() }.getOrDefault("")
        val combined = text + "\n" + settingsText

        val variant = detectVariant(combined)
        val modulePath = module.relativeTo(root).invariantSeparatorsPath.trim('/')
        if (modulePath.isNotEmpty() && !Regex("[A-Za-z0-9_.-]+(/[A-Za-z0-9_.-]+)*").matches(modulePath)) return null
        val taskPrefix = if (modulePath.isBlank()) ":" else ":${modulePath.replace('/', ':')}:"
        val buildType = if (variant.endsWith("Release", ignoreCase = true)) "release" else "debug"
        val flavor = variant.dropLast(buildType.length)
        val flavorPath = if (flavor.isEmpty()) buildType else "$flavor/$buildType"
        val variantTask = variant.replaceFirstChar { it.uppercaseChar() }
        val apkOutputDir = if (modulePath.isBlank()) {
            "build/outputs/apk/$flavorPath"
        } else {
            "$modulePath/build/outputs/apk/$flavorPath"
        }
        return AndroidBuildPlan(
            modulePath = modulePath,
            variant = variant,
            buildTask = "$taskPrefix" + "assemble$variantTask",
            unitTestTask = "$taskPrefix" + "test$variantTask" + "UnitTest",
            apkOutputDir = apkOutputDir,
            needsNdk = Regex("externalNativeBuild|\\bndk\\s*\\{|ndkVersion\\s*[=(]").containsMatchIn(combined),
            needsCmake = Regex("externalNativeBuild[\\s\\S]{0,120}cmake", RegexOption.IGNORE_CASE)
                .containsMatchIn(combined),
            compileSdk = intProperty(combined, "compileSdk", "compileSdkVersion"),
            minSdk = intProperty(combined, "minSdk", "minSdkVersion"),
            targetSdk = intProperty(combined, "targetSdk", "targetSdkVersion"),
            ndkVersion = stringProperty(combined, "ndkVersion")?.takeIf { Regex("[0-9.]+").matches(it) },
            namespace = stringProperty(combined, "namespace"),
            applicationId = stringProperty(combined, "applicationId"),
            gradleWrapper = File(root, "gradlew").isFile,
        )
    }

    /** Renders the project-specific workflow installed into the repository. */
    fun render(
        plan: AndroidBuildPlan,
        gradleVersion: String = DEFAULT_GRADLE_VERSION,
        branch: String = ProjectRepository.DEFAULT_BRANCH,
    ): String {
        require(branch.isEmpty() || branch.none { it.isISOControl() }) { "Invalid GitHub branch" }
        val branchFilter = branch.ifBlank { ProjectRepository.DEFAULT_BRANCH }
            .replace("'", "''").map { if (it in "+?*[]!") "\\$it" else it.toString() }.joinToString("")
        val sdkVersion = plan.compileSdk ?: 36
        val testStep = if (plan.unitTestTask.isNotBlank()) {
            """
      - name: Run unit tests
        run: |
          set -euo pipefail
          bash "${D}RUNNER_TEMP/orqen-gradle.sh" --no-daemon --stacktrace ${plan.unitTestTask}
""".trimEnd('\n')
        } else {
            ""
        }
        val nativeSteps = buildString {
            if (plan.needsNdk) {
                appendLine(
                    """
      - name: Install Android NDK
        run: |
          set -euo pipefail
          if [ -f "${D}ANDROID_HOME/ndk/${plan.ndkVersion ?: "28.2.13676358"}/source.properties" ]; then exit 0; fi
          [ -x "${D}SDKMANAGER" ] || { echo "::error::Android NDK is missing and sdkmanager is unavailable."; exit 1; }
          sdkmanager_install() { "${D}SDKMANAGER" --sdk_root="${D}ANDROID_HOME" --install "${D}@"; }
          sdkmanager_install "${if (plan.ndkVersion != null) "ndk;${plan.ndkVersion}" else "ndk;28.2.13676358"}"
""".trimEnd('\n'),
                )
            }
            if (plan.needsCmake) {
                appendLine(
                    """
      - name: Install CMake
        run: |
          set -euo pipefail
          if [ -x "${D}ANDROID_HOME/cmake/3.22.1/bin/cmake" ]; then exit 0; fi
          [ -x "${D}SDKMANAGER" ] || { echo "::error::CMake is missing and sdkmanager is unavailable."; exit 1; }
          "${D}SDKMANAGER" --sdk_root="${D}ANDROID_HOME" --install "cmake;3.22.1"
""".trimEnd('\n'),
                )
            }
        }

        val sdkLine = plan.compileSdk?.let { "platforms;android-$it" }
            ?: "platforms;android-36"
        val workflow = """
name: Android Build

# Generated by Orqen. Builds the project's APK on a GitHub-hosted Ubuntu runner
# and uploads only an APK signed by this project's existing update key.
# ORQEN_APK_SIGNING_V2: signing material is never kept in source or cache.
on:
  push:
    branches: [ '$branchFilter' ]
    paths-ignore:
      - "**.md"
      - ".orqen/artifacts/**"
      - "**/*.apk"
      - "**/*.apk.sha256"
  workflow_dispatch:

permissions:
  contents: read

concurrency:
  group: android-build-${D}{{ github.ref }}
  cancel-in-progress: false

env:
  ORQEN_GRADLE_VERSION: "${gradleVersion}"
  ORQEN_BUILD_TOOLS: "35.0.0"
  ORQEN_APK_DIR: "${APK_DIRECTORY}"

jobs:
  build:
    name: Build APK
    runs-on: ubuntu-latest
    timeout-minutes: 60

    steps:
      - name: Check out repository
        uses: actions/checkout@v4
        with:
          ref: ${'$'}{{ github.sha }}
          fetch-depth: 1
          submodules: recursive
          persist-credentials: false

      - name: Set up JDK ${plan.jdkVersion}
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "${plan.jdkVersion}"

      - name: Locate the preinstalled Android SDK
        run: |
          set -euo pipefail
          sdk="${D}{ANDROID_HOME:-${D}{ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
          if [ ! -d "${D}sdk" ]; then
            echo "::error::No Android SDK found at ${D}sdk."
            exit 1
          fi
          sdkmanager_bin="${D}(command -v sdkmanager || true)"
          if [ -z "${D}sdkmanager_bin" ]; then
            sdkmanager_bin="${D}(find "${D}sdk/cmdline-tools" -path '*/bin/sdkmanager' -type f 2>/dev/null | sort -V | tail -n 1 || true)"
          fi
          {
            echo "ANDROID_HOME=${D}sdk"
            echo "ANDROID_SDK_ROOT=${D}sdk"
            echo "SDKMANAGER=${D}sdkmanager_bin"
          } >> "${D}GITHUB_ENV"

      - name: Install Android platform and build tools
        run: |
          set -euo pipefail
          missing=()
          [ -f "${D}ANDROID_HOME/platforms/android-$sdkVersion/android.jar" ] || missing+=("$sdkLine")
          [ -x "${D}ANDROID_HOME/platform-tools/adb" ] || missing+=("platform-tools")
          [ -x "${D}ANDROID_HOME/build-tools/${D}{ORQEN_BUILD_TOOLS}/aapt2" ] || missing+=("build-tools;${D}{ORQEN_BUILD_TOOLS}")
          if [ "${D}{#missing[@]}" -gt 0 ]; then
            if [ -z "${D}SDKMANAGER" ] || [ ! -x "${D}SDKMANAGER" ]; then
              echo "::error::Android SDK packages are missing and this runner has no sdkmanager: ${D}{missing[*]}"
              exit 1
            fi
            yes | "${D}SDKMANAGER" --sdk_root="${D}ANDROID_HOME" --licenses >/dev/null 2>&1 || true
            "${D}SDKMANAGER" --sdk_root="${D}ANDROID_HOME" --install "${D}{missing[@]}"
          fi
$nativeSteps
      - name: Set up Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: ${D}{{ env.ORQEN_GRADLE_VERSION }}

      - name: Select the Gradle launcher
        run: |
          set -euo pipefail
          if [ -s ./gradlew ] && [ -s ./gradle/wrapper/gradle-wrapper.jar ] && [ -s ./gradle/wrapper/gradle-wrapper.properties ]; then
            chmod +x ./gradlew
            echo "ORQEN_GRADLE=./gradlew" >> "${D}GITHUB_ENV"
          else
            echo "No complete Gradle wrapper; using the Gradle installed by setup-gradle."
            echo "ORQEN_GRADLE=${D}(command -v gradle)" >> "${D}GITHUB_ENV"
          fi
          cat > "${D}RUNNER_TEMP/orqen-gradle.sh" <<'BASH'
          set -euo pipefail
          log="${D}(mktemp)"
          trap 'rm -f "${D}log"' EXIT
          for attempt in 1 2 3; do
            set +e
            "${D}ORQEN_GRADLE" "${D}@" 2>&1 | tee "${D}log"
            result=${D}{PIPESTATUS[0]}
            set -e
            if [ "${D}result" -eq 0 ]; then exit 0; fi
            if [ "${D}attempt" -eq 3 ] || ! grep -Eiq 'status code 429|HTTP (429|Too Many Requests)|429 Too Many Requests' "${D}log"; then
              exit "${D}result"
            fi
            echo "::warning::Dependency server rate limited Gradle; retrying after a cooldown."
            sleep "${D}((45 * attempt))"
          done
          BASH

      - name: Show build plan
        run: |
          echo "Module: ${plan.modulePath.ifBlank { "<root>" }}"
          echo "Task: ${plan.buildTask}"
          echo "APK output: ${plan.apkOutputDir}"
$testStep
      - name: Build ${plan.variant} APK
        run: |
          set -euo pipefail
          bash "${D}RUNNER_TEMP/orqen-gradle.sh" --no-daemon --stacktrace --console=plain ${plan.buildTask}

      - name: Prepare the signing input
        run: |
          set -euo pipefail
          mapfile -d '' apks < <(find "${plan.apkOutputDir}" -maxdepth 1 -type f -name '*.apk' -print0)
          if [ "${D}{#apks[@]}" -ne 1 ] || [ ! -s "${D}{apks[0]:-}" ]; then
            echo "::error::Expected exactly one nonempty APK in ${plan.apkOutputDir}. Choose a single universal APK variant, not split APKs."
            exit 1
          fi
          mkdir -p "${D}RUNNER_TEMP/orqen-signing-input"
          cp -- "${D}{apks[0]}" "${D}RUNNER_TEMP/orqen-signing-input/candidate.bin"

      - name: Pass the candidate to the isolated signer
        uses: actions/upload-artifact@v4
        with:
          name: signing-input-${D}{{ github.run_id }}
          path: ${D}{{ runner.temp }}/orqen-signing-input/candidate.bin
          if-no-files-found: error
          retention-days: 1
          overwrite: true

  sign:
    name: Sign APK with the original project key
    needs: build
    # Never expose signing credentials to fork/PR builds or manual runs on other refs.
    if: ${D}{{ (github.event_name == 'push' || github.event_name == 'workflow_dispatch') && github.ref == format('refs/heads/{0}', github.event.repository.default_branch) }}
    runs-on: ubuntu-latest
    timeout-minutes: 15
    steps:
      - name: Download the candidate APK from this run
        uses: actions/download-artifact@v4
        with:
          name: signing-input-${D}{{ github.run_id }}
          path: ${D}{{ runner.temp }}/orqen-signing-input

      - name: Locate Android signing tools
        run: |
          set -euo pipefail
          sdk="${D}{ANDROID_HOME:-${D}{ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
          tools="${D}sdk/build-tools/${D}ORQEN_BUILD_TOOLS"
          if [ ! -x "${D}tools/apksigner" ] || [ ! -x "${D}tools/zipalign" ] || [ ! -x "${D}tools/aapt" ]; then
            manager="${D}(command -v sdkmanager || true)"
            if [ -z "${D}manager" ]; then
              manager="${D}(find "${D}sdk/cmdline-tools" -path '*/bin/sdkmanager' -type f 2>/dev/null | sort -V | tail -n 1 || true)"
            fi
            [ -x "${D}manager" ] || { echo "::error::Android signing tools are missing and sdkmanager is unavailable."; exit 1; }
            "${D}manager" --sdk_root="${D}sdk" --install "build-tools;${D}ORQEN_BUILD_TOOLS"
          fi
          echo "ORQEN_SIGNING_TOOLS=${D}tools" >> "${D}GITHUB_ENV"

      - name: ${VERIFY_SIGNING_STEP}
        env:
          PROJECT_APK_KEYSTORE_B64: ${D}{{ secrets.PROJECT_APK_KEYSTORE_B64 }}
          PROJECT_APK_STORE_PASSWORD: ${D}{{ secrets.PROJECT_APK_STORE_PASSWORD }}
          PROJECT_APK_KEY_ALIAS: ${D}{{ secrets.PROJECT_APK_KEY_ALIAS }}
          PROJECT_APK_KEY_PASSWORD: ${D}{{ secrets.PROJECT_APK_KEY_PASSWORD }}
          PROJECT_APK_SIGNER_SHA256: ${D}{{ vars.PROJECT_APK_SIGNER_SHA256 }}
          PROJECT_APK_PACKAGE: ${D}{{ vars.PROJECT_APK_PACKAGE }}
          PROJECT_APK_MIN_VERSION_CODE: ${D}{{ vars.PROJECT_APK_MIN_VERSION_CODE }}
        run: |
          set -euo pipefail
          fail_signing() { printf '::error::ORQEN_APK_SIGNING_BLOCKED: %s\n' "${D}1"; exit 1; }
          expected="${D}(printf '%s' "${D}PROJECT_APK_SIGNER_SHA256" | tr -d '[:space:]:' | tr 'A-F' 'a-f')"
          [[ "${D}expected" =~ ^[0-9a-f]{64}${D} ]] && [[ "${D}PROJECT_APK_PACKAGE" =~ ^[A-Za-z_][A-Za-z0-9_.]*${D} ]] ||
            fail_signing "Set Actions variables PROJECT_APK_SIGNER_SHA256 and PROJECT_APK_PACKAGE from the installed APK. Do not pin a newly generated key for an existing install."
          [ -n "${D}PROJECT_APK_KEYSTORE_B64" ] && [ -n "${D}PROJECT_APK_STORE_PASSWORD" ] && [ -n "${D}PROJECT_APK_KEY_ALIAS" ] ||
            fail_signing "Set Actions secrets PROJECT_APK_KEYSTORE_B64, PROJECT_APK_STORE_PASSWORD and PROJECT_APK_KEY_ALIAS for the original key."
          candidate="${D}RUNNER_TEMP/orqen-signing-input/candidate.bin"
          [ -f "${D}candidate" ] && [ ! -L "${D}candidate" ] && [ -s "${D}candidate" ] || fail_signing "This run produced no signing input."
          tools="${D}ORQEN_SIGNING_TOOLS"
          before="${D}("${D}tools/aapt" dump badging "${D}candidate" | sed -n '/^package: /p')" ||
            fail_signing "Cannot read the APK package and version."
          package="${D}(printf '%s\n' "${D}before" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")"
          code="${D}(printf '%s\n' "${D}before" | sed -n "s/.* versionCode='\([0-9]*\)'.*/\1/p")"
          [ "${D}package" = "${D}PROJECT_APK_PACKAGE" ] ||
            fail_signing "The APK applicationId differs from the pinned package. Keep the installed application's applicationId."
          [[ "${D}code" =~ ^[1-9][0-9]{0,9}${D} ]] || fail_signing "Invalid APK versionCode."
          floor="${D}{PROJECT_APK_MIN_VERSION_CODE:-1}"
          [[ "${D}floor" =~ ^[1-9][0-9]{0,9}${D} ]] && [ "${D}code" -ge "${D}floor" ] ||
            fail_signing "APK versionCode is below the migration floor. Increase versionCode in the project and retry."
          umask 077
          work="${D}(mktemp -d "${D}RUNNER_TEMP/orqen-sign.XXXXXXXX")"
          trap 'rm -rf -- "${D}work"' EXIT
          if ! printf '%s' "${D}PROJECT_APK_KEYSTORE_B64" | base64 --decode > "${D}work/key" 2>/dev/null; then
            fail_signing "The configured keystore secret is not valid Base64."
          fi
          unset PROJECT_APK_KEYSTORE_B64
          export PROJECT_APK_KEY_PASSWORD="${D}{PROJECT_APK_KEY_PASSWORD:-${D}PROJECT_APK_STORE_PASSWORD}"
          "${D}tools/zipalign" -P 16 -f 4 "${D}candidate" "${D}work/aligned.apk"
          "${D}tools/apksigner" sign --ks "${D}work/key" --ks-key-alias "${D}PROJECT_APK_KEY_ALIAS" \
            --ks-pass env:PROJECT_APK_STORE_PASSWORD --key-pass env:PROJECT_APK_KEY_PASSWORD \
            --out "${D}work/signed.apk" "${D}work/aligned.apk" >/dev/null 2>&1 ||
            fail_signing "Signing failed. Check the original keystore, alias and passwords."
          unset PROJECT_APK_STORE_PASSWORD PROJECT_APK_KEY_PASSWORD PROJECT_APK_KEY_ALIAS
          verified="${D}("${D}tools/apksigner" verify --print-certs "${D}work/signed.apk")" ||
            fail_signing "The APK signature could not be verified."
          actual="${D}(printf '%s\n' "${D}verified" | awk -F': ' '/^Signer #[0-9]+ certificate SHA-256 digest: / {print tolower(${D}2)}')"
          [ "${D}actual" = "${D}expected" ] ||
            fail_signing "The APK certificate does not match the pinned installed certificate. No APK will be published."
          after="${D}("${D}tools/aapt" dump badging "${D}work/signed.apk" | sed -n '/^package: /p')" ||
            fail_signing "Cannot confirm that signing preserved APK identity."
          [ "${D}after" = "${D}before" ] || fail_signing "Signing changed APK identity."
          mkdir -p "${D}{ORQEN_APK_DIR}"
          apk_file="${D}{ORQEN_APK_DIR}/app-${plan.variant}.apk"
          cp -- "${D}work/signed.apk" "${D}apk_file"
          apk_size="${D}(stat -c %s "${D}apk_file")"
          apk_sha="${D}(sha256sum "${D}apk_file" | cut -d' ' -f1)"
          cat > "${D}{ORQEN_APK_DIR}/${METADATA_FILE}" <<EOF
          {
            "project": "${D}{GITHUB_REPOSITORY}",
            "module": "${plan.modulePath}",
            "variant": "${plan.variant}",
            "gradleTask": "${plan.buildTask}",
            "runId": "${D}{GITHUB_RUN_ID}",
            "runNumber": "${D}{GITHUB_RUN_NUMBER}",
            "runAttempt": "${D}{GITHUB_RUN_ATTEMPT}",
            "commit": "${D}{GITHUB_SHA}",
            "ref": "${D}{GITHUB_REF}",
            "builtAt": "${D}(date -u +%Y-%m-%dT%H:%M:%SZ)",
            "apkFile": "app-${plan.variant}.apk",
            "apkSizeBytes": ${D}apk_size,
            "sha256": "${D}apk_sha",
            "packageName": "${D}package",
            "versionCode": ${D}code,
            "signerSha256": "${D}actual",
            "workflow": "${D}{GITHUB_WORKFLOW}",
            "runner": "${D}{RUNNER_OS}"
          }
          EOF

      - name: Upload APK artifact
        uses: actions/upload-artifact@v4
        with:
          name: ${APK_ARTIFACT_NAME}-${D}{{ github.run_number }}
          path: |
            ${APK_DIRECTORY}/
          if-no-files-found: error
          retention-days: 30
          overwrite: true

      - name: Summarise build
        if: always()
        run: |
          {
            echo "### Orqen Android build"
            echo ""
            echo "* Repository: \`${D}{GITHUB_REPOSITORY}\`"
            echo "* Commit: \`${D}{GITHUB_SHA}\`"
            echo "* Task: \`${plan.buildTask}\`"
            echo "* Artifact: \`${APK_ARTIFACT_NAME}-${D}{{ github.run_number }}\`"
          } >> "${D}GITHUB_STEP_SUMMARY"
"""
        // The raw template starts with a newline and ends with one; normalise so the
        // file written into the repository begins exactly at `name:`. The common
        // indent is already zero, so this only trims the surrounding blank lines.
        return workflow.trimIndent()
    }

    /** Validates that a rendered workflow is structurally sane before it is pushed. */
    fun validate(workflow: String): List<String> {
        val problems = mutableListOf<String>()
        if (!workflow.startsWith("name:")) problems += "Workflow must start with a name"
        if (!workflow.contains("\non:")) problems += "Workflow is missing an 'on:' trigger block"
        if (!workflow.contains("push:")) problems += "Workflow must trigger on push"
        if (!workflow.contains("workflow_dispatch:")) problems += "Workflow must support workflow_dispatch"
        if (!workflow.contains("runs-on: ubuntu-latest")) problems += "Workflow must use a GitHub-hosted Ubuntu runner"
        if (!workflow.contains("actions/checkout@")) problems += "Workflow must check out the repository"
        if (!workflow.contains("actions/setup-java@")) problems += "Workflow must set up a JDK"
        if (!workflow.contains("actions/upload-artifact@")) problems += "Workflow must upload the APK artifact"
        if (!workflow.contains("gradlew")) problems += "Workflow must use the Gradle wrapper"
        if (!workflow.contains(SIGNING_MARKER) || !workflow.contains("secrets.PROJECT_APK_KEYSTORE_B64") ||
            !workflow.contains("vars.PROJECT_APK_SIGNER_SHA256") || !workflow.contains("apksigner\" verify --print-certs") ||
            workflow.contains("~/.android/debug.keystore") || workflow.contains("actions/cache@") ||
            Regex("ORQEN_KEYSTORE|keytool\\s+-genkey", RegexOption.IGNORE_CASE).containsMatchIn(workflow)
        ) {
            problems += "Workflow must use only the pinned project's signing credentials without a cache or key generation"
        }
        return problems
    }

    // --- project inspection helpers -----------------------------------------

    private fun candidateModules(root: File): List<File> {
        // `declaredModules` resolves `settings.gradle(.kts)` itself, so it needs the
        // project root rather than the settings file.
        val declared = declaredModules(root)
        val fromSettings = declared.mapNotNull { path ->
            val directory = if (path.isBlank()) root else File(root, path)
            if (directory.isDirectory && hasAndroidModule(directory)) directory else null
        }
        if (fromSettings.isNotEmpty()) return fromSettings
        // No usable settings declaration: discover shallow Android modules.
        val discovered = root.walkTopDown()
            .maxDepth(4)
            .onEnter { it == root || (it.name != "build" && it.name != ".git" && it.name != ".gradle") }
            .filter { it.isDirectory && it.gradleFile() != null && hasAndroidModule(it) }
            .sortedBy { it.absolutePath.length }
            .toList()
        return discovered
    }

    private fun declaredModules(root: File): List<String> {
        val file = root.settingsFile() ?: return emptyList()
        val text = runCatching { file.readText() }.getOrDefault("")
        val regex = Regex("""include\s*\(?\s*(["\'])([^"\']+)\1""")
        return regex.findAll(text).mapNotNull { match -> match.groupValues.getOrNull(2) }
            .map { it.removePrefix(":").replace(':', '/') }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    private fun hasAndroidModule(directory: File): Boolean {
        val script = directory.gradleFile()?.readText().orEmpty()
        if ("com.android.library" in script && "com.android.application" !in script) return false
        return "com.android.application" in script || File(directory, "src/main/AndroidManifest.xml").isFile
    }

    private fun File.settingsFile(): File? = listOf("settings.gradle", "settings.gradle.kts", "settings.gradle.dcl")
        .map { File(this, it) }
        .firstOrNull(File::isFile)

    private fun File.gradleFile(): File? = listOf("build.gradle", "build.gradle.kts")
        .map { File(this, it) }
        .firstOrNull(File::isFile)

    private fun detectVariant(text: String): String {
        val flavors = productFlavorNames(text)
        val buildType = "debug"
        val flavor = flavors.firstOrNull()
        return if (flavor != null) flavor + buildType.replaceFirstChar { it.uppercaseChar() } else buildType
    }

    private fun productFlavorNames(text: String): List<String> {
        val block = blockAfter(text, "productFlavors") ?: return emptyList()
        val names = Regex("""create\s*\(\s*["']([A-Za-z0-9_]+)["']\s*\)""")
            .findAll(block).map { it.groupValues[1] }
            .plus(
                Regex("""(?m)^\s*([A-Za-z_][A-Za-z0-9_]*)\s*\{""").findAll(block)
                    .map { it.groupValues[1] }
                    .filterNot { it in setOf("create", "dimension", "if", "else") },
            )
        return names.distinct().toList()
    }

    /** Extracts the body of a Gradle DSL block by brace matching. */
    private fun blockAfter(text: String, name: String): String? {
        val start = text.indexOf(name) 
        if (start < 0) return null
        val open = text.indexOf('{', start)
        if (open < 0) return null
        var depth = 0
        for (index in open until text.length) {
            when (text[index]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return text.substring(open + 1, index)
                }
            }
        }
        return null
    }

    private fun intProperty(text: String, vararg names: String): Int? {
        names.forEach { name ->
            Regex("""$name\s*=?\s*(\d+)""").find(text)?.groupValues?.getOrNull(1)
                ?.toIntOrNull()?.let { return it }
        }
        return null
    }

    private fun stringProperty(text: String, name: String): String? =
        Regex("""$name\s*=?\s*["']([^"']+)["']""").find(text)?.groupValues?.getOrNull(1)
}
