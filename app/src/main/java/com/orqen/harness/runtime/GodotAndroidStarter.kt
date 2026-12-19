package com.orqen.harness.runtime

/** Export configuration for NEW Godot games only. Imported projects keep their own identities. */
internal object GodotAndroidStarter {
    private const val VERSION = "4.7.2"
    const val WORKFLOW_PATH = ".github/workflows/godot-android.yml"
    private const val EDITOR_HASH = "cadd3204e728a35d3f13adb7fd0d7902636b79f6b95c40c265eb73b6c35329e4"
    private const val TEMPLATE_HASH = "f298490b8d44d934be425a5a65a51bf15f422428b229a06a6e11d9ffea248011"

    fun files(applicationId: String): Map<String, String> {
        require(Regex("""[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+""").matches(applicationId))
        return linkedMapOf(
            "export_presets.cfg" to (preset(0, "Android Test APK", "$applicationId.preview", false) +
                "\n" + preset(1, "Google Play AAB", applicationId, true)),
            WORKFLOW_PATH to workflow,
            "ANDROID-EXPORT.md" to instructions,
        )
    }

    private fun preset(index: Int, name: String, applicationId: String, play: Boolean) = """
        [preset.$index]
        name="$name"
        platform="Android"
        runnable=${!play}
        export_filter="all_resources"
        include_filter=""
        exclude_filter="*.jks,*.keystore,*.p12,*.pfx,*.pem,*.key,.env,.env.*,*.aab,*.apk"
        export_path=""
        encrypt_pck=false
        encrypt_directory=false

        [preset.$index.options]
        gradle_build/use_gradle_build=$play
        gradle_build/export_format=${if (play) 1 else 0}
        gradle_build/target_sdk="${if (play) "36" else ""}"
        architectures/armeabi-v7a=false
        architectures/arm64-v8a=true
        architectures/x86=false
        architectures/x86_64=${!play}
        version/code=1
        version/name="1.0.0"
        package/unique_name="$applicationId"
        package/signed=${!play}
    """.trimIndent() + "\n"

    fun isManagedWorkflow(text: String): Boolean = text.trimEnd() == workflow.trimEnd()

    private val workflow = """
        name: Godot Android
        on:
          push:
            branches: [main, master]
          workflow_dispatch:
            inputs:
              play_bundle:
                description: Build an unsigned Google Play AAB as well
                type: boolean
                default: false
        permissions:
          contents: read
        jobs:
          export:
            name: Verify game and export Android files
            runs-on: ubuntu-24.04
            timeout-minutes: 35
            steps:
              - uses: actions/checkout@v4
                with:
                  persist-credentials: false
              - uses: actions/setup-java@v4
                with:
                  distribution: temurin
                  java-version: '17'
              - name: Install pinned Godot editor and Android export templates
                shell: bash
                run: |
                  set -euo pipefail
                  cd "${'$'}RUNNER_TEMP"
                  base=Godot_v$VERSION-stable
                  url="https://github.com/godotengine/godot-builds/releases/download/$VERSION-stable"
                  curl --fail --location --retry 3 --max-time 480 -o godot.zip "${'$'}url/${'$'}{base}_linux.x86_64.zip"
                  curl --fail --location --retry 3 --max-time 480 -o templates.tpz "${'$'}url/${'$'}{base}_export_templates.tpz"
                  printf '%s\n' '$EDITOR_HASH  godot.zip' '$TEMPLATE_HASH  templates.tpz' | sha256sum --check -
                  unzip -q godot.zip
                  mv "${'$'}{base}_linux.x86_64" godot
                  chmod +x godot
                  dir="${'$'}HOME/.local/share/godot/export_templates/$VERSION.stable"
                  mkdir -p "${'$'}dir"
                  unzip -jq templates.tpz templates/android_debug.apk templates/android_release.apk templates/android_source.zip -d "${'$'}dir"
                  sdkmanager="${'$'}ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
                  "${'$'}sdkmanager" "platforms;android-36" "build-tools;36.1.0"
                  mkdir -p "${'$'}HOME/.config/godot"
                  printf '[gd_resource type="EditorSettings" format=3]\n\n[resource]\nexport/android/java_sdk_path = "%s"\nexport/android/android_sdk_path = "%s"\n' \
                    "${'$'}JAVA_HOME" "${'$'}ANDROID_HOME" > "${'$'}HOME/.config/godot/editor_settings-4.7.tres"
              - name: Load project and smoke-test the main scene
                shell: bash
                run: |
                  set -euo pipefail
                  timeout 180 "${'$'}RUNNER_TEMP/godot" --headless --editor --import --path . 2>&1 | tee "${'$'}RUNNER_TEMP/import.log"
                  timeout 30 "${'$'}RUNNER_TEMP/godot" --headless --path . --quit-after 15 2>&1 | tee "${'$'}RUNNER_TEMP/game.log"
                  if grep -Eq '^[[:space:]]*(ERROR:|SCRIPT ERROR:)|Parse Error' "${'$'}RUNNER_TEMP/"{import,game}.log; then exit 1; fi
              - name: Build and verify device test APK
                shell: bash
                run: |
                  set -euo pipefail
                  out="${'$'}RUNNER_TEMP/godot-apk"
                  mkdir -p "${'$'}out"
                  "${'$'}RUNNER_TEMP/godot" --headless --path . --export-debug "Android Test APK" "${'$'}out/game-test.apk"
                  "${'$'}ANDROID_HOME/build-tools/36.1.0/zipalign" -c -P 16 4 "${'$'}out/game-test.apk"
                  "${'$'}ANDROID_HOME/build-tools/36.1.0/apksigner" verify --print-certs "${'$'}out/game-test.apk"
                  unzip -Z1 "${'$'}out/game-test.apk" | grep -Fx 'lib/arm64-v8a/libgodot_android.so'
                  (cd "${'$'}out"; sha256sum game-test.apk > SHA256SUMS; printf '%s\n' "${'$'}GITHUB_SHA" > commit.txt)
              - uses: actions/upload-artifact@v4
                with:
                  name: godot-test-apk-${'$'}{{ github.run_attempt }}
                  path: ${'$'}{{ runner.temp }}/godot-apk/
                  if-no-files-found: error
              - name: Build unsigned Google Play bundle
                if: github.event_name == 'workflow_dispatch' && inputs.play_bundle
                shell: bash
                run: |
                  set -euo pipefail
                  "${'$'}ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "ndk;29.0.14206865"
                  out="${'$'}RUNNER_TEMP/godot-play"
                  mkdir -p "${'$'}out"
                  "${'$'}RUNNER_TEMP/godot" --headless --path . --install-android-build-template --export-release "Google Play AAB" "${'$'}out/game-unsigned.aab"
                  unzip -tq "${'$'}out/game-unsigned.aab"
                  unzip -Z1 "${'$'}out/game-unsigned.aab" > "${'$'}RUNNER_TEMP/aab-entries"
                  grep -Fx 'base/manifest/AndroidManifest.xml' "${'$'}RUNNER_TEMP/aab-entries"
                  grep -Fx 'base/lib/arm64-v8a/libgodot_android.so' "${'$'}RUNNER_TEMP/aab-entries"
                  bundletool="${'$'}RUNNER_TEMP/bundletool.jar"
                  curl --fail --location --retry 3 --max-time 180 -o "${'$'}bundletool" \
                    https://github.com/google/bundletool/releases/download/1.18.3/bundletool-all-1.18.3.jar
                  echo "a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29  ${'$'}bundletool" | sha256sum --check -
                  java -jar "${'$'}bundletool" validate --bundle="${'$'}out/game-unsigned.aab"
                  java -jar "${'$'}bundletool" dump config --bundle="${'$'}out/game-unsigned.aab" > "${'$'}RUNNER_TEMP/aab-config"
                  grep -F PAGE_ALIGNMENT_16K "${'$'}RUNNER_TEMP/aab-config"
                  java -jar "${'$'}bundletool" dump manifest --bundle="${'$'}out/game-unsigned.aab" > "${'$'}RUNNER_TEMP/aab-manifest.xml"
                  python3 -c 'import sys, xml.etree.ElementTree as E; root=E.parse(sys.argv[1]).getroot(); v=root.find("uses-sdk").get("{http://schemas.android.com/apk/res/android}targetSdkVersion"); sys.exit(0 if int(v) >= 36 else 1)' "${'$'}RUNNER_TEMP/aab-manifest.xml"
                  (cd "${'$'}out"; sha256sum game-unsigned.aab > SHA256SUMS; printf '%s\n' "${'$'}GITHUB_SHA" > commit.txt)
              - uses: actions/upload-artifact@v4
                if: github.event_name == 'workflow_dispatch' && inputs.play_bundle
                with:
                  name: godot-unsigned-play-aab-${'$'}{{ github.run_attempt }}
                  path: ${'$'}{{ runner.temp }}/godot-play/
                  if-no-files-found: error
    """.trimIndent() + "\n"

    private val instructions = """
        # Android export from this Godot game

        This is a native Godot game, not an HTML/WebView Android app.

        - **Test APK:** push to the GitHub repository's main or master branch, or run
          **Actions → Godot Android → Run workflow**. Download `godot-test-apk-*`
          from the matching commit's run and extract `game-test.apk`. The test
          package ends in `.preview` and will not overwrite the Play version.
          CI uses a temporary debug key; different runs may not update each other.
          Use Play internal testing for stable updates on real devices.
        - **Play Store:** run the same workflow with **play_bundle** enabled. The
          `godot-unsigned-play-aab-*` artifact is intentionally unsigned. Sign it
          on your trusted computer with your own Play upload key, not Orqen's key
          or the preview key. For example, with JDK 17:
          `jarsigner -keystore /safe/path/upload.jks -signedjar game-play.aab game-unsigned.aab UPLOAD_ALIAS`
          Then verify using `jarsigner -verify -verbose -certs game-play.aab` and
          check the signer against the **upload** certificate shown in Play Console.
          Never commit or upload the keystore to a build artifact.
        - Before the first Play upload, choose your final production package name
          in `export_presets.cfg`. Preserve it and increase `version/code` for
          subsequent releases. The release preset targets Android API 36 and
          ARM64. Check Play Console for current requirements and test on a device
          before publishing. The AAB is not an installable APK.
        - For offline work, open `project.godot` with Godot $VERSION and install
          its exact matching export templates. The build can also be run from
          that editor using the same presets; Gradle is required for the AAB.
        - Open GitHub Actions for build status and downloads. This workflow is
          separate from Orqen's standard Kotlin/Gradle APK verification.
    """.trimIndent() + "\n"
}
