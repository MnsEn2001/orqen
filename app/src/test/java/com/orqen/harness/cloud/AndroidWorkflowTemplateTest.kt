package com.orqen.harness.cloud

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AndroidWorkflowTemplateTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun File.write(relative: String, content: String): File {
        val file = File(this, relative)
        file.parentFile?.mkdirs()
        file.writeText(content)
        return file
    }

    private fun androidProject(withFlavor: Boolean = false): File {
        val root = temporary.newFolder("project")
        root.write("settings.gradle.kts", "include(\":app\")\n")
        root.write(
            "build.gradle.kts",
            "plugins { id(\"com.android.application\") version \"8.11.0\" apply false }\n",
        )
        val flavors = if (withFlavor) {
            """
                productFlavors {
                    create("free") {
                        dimension = "tier"
                    }
                }
            """.trimIndent()
        } else {
            ""
        }
        root.write(
            "app/build.gradle.kts",
            """
                plugins {
                    id("com.android.application")
                    id("org.jetbrains.kotlin.android")
                }
                android {
                    namespace = "com.example.demo"
                    compileSdk = 35
                    defaultConfig {
                        applicationId = "com.example.demo"
                        minSdk = 28
                        targetSdk = 35
                    }
                    buildTypes {
                        debug {
                        }
                        release {
                        }
                    }
                    $flavors
                }
            """.trimIndent(),
        )
        root.write("app/src/main/AndroidManifest.xml", "<manifest package=\"com.example.demo\" />")
        root.write("app/src/main/java/com/example/demo/MainActivity.kt", "package com.example.demo")
        return root
    }

    @Test
    fun detectsModuleTaskVariantAndSdkLevelsFromTheProject() {
        val root = androidProject()
        val plan = requireNotNull(AndroidWorkflowTemplate.detect(root))

        assertEquals("app", plan.modulePath)
        assertEquals("debug", plan.variant)
        assertEquals(":app:assembleDebug", plan.buildTask)
        assertEquals(":app:testDebugUnitTest", plan.unitTestTask)
        assertEquals("app/build/outputs/apk/debug", plan.apkOutputDir)
        assertEquals(35, plan.compileSdk)
        assertEquals(28, plan.minSdk)
        assertEquals(35, plan.targetSdk)
        assertEquals("com.example.demo", plan.namespace)
        assertEquals("com.example.demo", plan.applicationId)
        assertFalse(plan.needsNdk)
        assertFalse(plan.needsCmake)
        assertFalse(plan.gradleWrapper)
    }

    @Test
    fun detectsFlavorSpecificBuildTaskAndOutputDirectory() {
        val root = androidProject(withFlavor = true)
        val plan = AndroidWorkflowTemplate.detect(root)!!

        assertEquals("freeDebug", plan.variant)
        assertEquals(":app:assembleFreeDebug", plan.buildTask)
        assertEquals(":app:testFreeDebugUnitTest", plan.unitTestTask)
        assertEquals("app/build/outputs/apk/free/debug", plan.apkOutputDir)
    }

    @Test
    fun reportsNativeBuildRequirements() {
        val root = androidProject()
        File(root, "app/build.gradle.kts").appendText(
            """
                android {
                    externalNativeBuild {
                        cmake {
                            path = file("src/main/cpp/CMakeLists.txt")
                        }
                    }
                    defaultConfig {
                        ndkVersion = "27.0.12077973"
                    }
                }
            """.trimIndent(),
        )
        val plan = AndroidWorkflowTemplate.detect(root)!!
        assertTrue(plan.needsNdk)
        assertTrue(plan.needsCmake)
        assertEquals("27.0.12077973", plan.ndkVersion)
    }

    @Test
    fun returnsNullForNonAndroidProjects() {
        val root = temporary.newFolder("plain")
        File(root, "README.md").writeText("# Not Android")
        assertNull(AndroidWorkflowTemplate.detect(root))
    }

    @Test
    fun renderedWorkflowUsesOnlyAVerifiedProjectSigningKeyInAnIsolatedJob() {
        val plan = AndroidWorkflowTemplate.detect(androidProject())!!
        val workflow = AndroidWorkflowTemplate.render(plan)

        assertEquals(emptyList<String>(), AndroidWorkflowTemplate.validate(workflow))
        assertTrue(workflow.contains("runs-on: ubuntu-latest"))
        assertTrue(workflow.contains("actions/checkout@v4"))
        assertTrue(workflow.contains("actions/setup-java@v4"))
        assertTrue(workflow.contains("actions/upload-artifact@v4"))
        assertTrue(workflow.contains("workflow_dispatch:"))
        assertTrue(workflow.contains("${'$'}{{ github.run_number }}"))
        assertTrue(workflow.contains(":app:assembleDebug"))
        assertTrue(workflow.contains(":app:testDebugUnitTest"))
        assertTrue(workflow.contains("sha256sum"))
        assertTrue(workflow.contains("build-metadata.json"))
        assertFalse(workflow.contains("ORQEN_KEYSTORE"))
        assertTrue(workflow.contains("secrets.PROJECT_APK_KEYSTORE_B64"))
        assertTrue(workflow.contains("vars.PROJECT_APK_SIGNER_SHA256"))
        assertTrue(workflow.contains("vars.PROJECT_APK_PACKAGE"))
        assertTrue(workflow.contains("versionCode is below the migration floor"))
        assertFalse(workflow.contains("debug.keystore"))
        assertFalse(workflow.contains("actions/cache@"))
        assertFalse(workflow.contains("keytool -genkey"))
        assertFalse(workflow.substringBefore("  sign:").contains("secrets."))
        val sign = workflow.substringAfter("  sign:")
        assertFalse(sign.contains("actions/checkout"))
        assertTrue(sign.contains("github.event.repository.default_branch"))
        assertTrue(sign.contains("apksigner\" verify --print-certs"))
        assertTrue(sign.indexOf("apksigner\" verify --print-certs") < sign.indexOf("name: Upload APK artifact"))
    }

    @Test
    fun rendersYamlForSelectedBranchAndHandlesPreinstalledSdk() {
        val plan = requireNotNull(AndroidWorkflowTemplate.detect(androidProject(withFlavor = true)))
        val workflow = AndroidWorkflowTemplate.render(plan, branch = "feature/android")
        val yaml = org.yaml.snakeyaml.Yaml().load<Map<*, *>>(workflow)
        assertTrue(yaml.containsKey("jobs"))
        val triggers = WorkflowTriggerInspector.parseYaml(AndroidWorkflowTemplate.WORKFLOW_PATH, workflow)
        assertTrue(triggers.matchesBranch("feature/android"))
        assertFalse(triggers.matchesBranch("main"))
        assertTrue(workflow.contains("app/build/outputs/apk/free/debug"))
        assertTrue(workflow.contains("submodules: recursive"))
        assertTrue(workflow.contains("if [ \"${'$'}{#missing[@]}\" -gt 0 ]; then"))
    }

    @Test
    fun incompleteWrapperUsesInstalledGradleAndRetriesOnlyThrottling() {
        val plan = requireNotNull(AndroidWorkflowTemplate.detect(androidProject()))
        val workflow = AndroidWorkflowTemplate.render(plan)
        assertTrue(workflow.contains("./gradle/wrapper/gradle-wrapper.jar"))
        assertFalse(workflow.contains("gradle wrapper --gradle-version"))
        assertTrue(workflow.contains("status code 429"))
        assertTrue(workflow.contains("for attempt in 1 2 3"))
    }

    @Test
    fun validationCatchesSigningSecrets() {
        val plan = AndroidWorkflowTemplate.detect(androidProject())!!
        val tampered = AndroidWorkflowTemplate.render(plan)
            .replaceFirst("env:", "env:\n  ORQEN_KEYSTORE_B64: \"x\"")
        assertTrue(AndroidWorkflowTemplate.validate(tampered).any { "signing credentials" in it })
        val unpinned = AndroidWorkflowTemplate.render(plan).replace("vars.PROJECT_APK_SIGNER_SHA256", "vars.OTHER_SHA")
        assertTrue(AndroidWorkflowTemplate.validate(unpinned).any { "signing credentials" in it })
        assertEquals(UnrecoverableBuildReason.SIGNING_IDENTITY, BuildLogParser.unrecoverableReason(
            "2026-03-08T07:00:00.1234Z ##[error]ORQEN_APK_SIGNING_BLOCKED: The APK certificate does not match the pinned installed certificate."
        ))
        assertFalse(BuildLogParser.containsSigningFailure(
            "2026-03-08T07:00:00.1234Z \t fail_signing() { printf '::error::ORQEN_APK_SIGNING_BLOCKED: %s'; }"
        ))
    }

    @Test
    fun sanitizesRepositoryNamesForGitHub() {
        assertEquals("My-Cool-App", CloudBuildEngine.sanitizeRepositoryName("  My Cool App  "))
        assertEquals("a-b", CloudBuildEngine.sanitizeRepositoryName("a///b"))
        assertEquals("", CloudBuildEngine.sanitizeRepositoryName("   "))
        assertTrue(CloudBuildEngine.sanitizeRepositoryName("-").isBlank())
    }

    @Test
    fun templateFileInRepositoryMatchesRequiredShape() {
        val template = File(".orqen/templates/android-build.yml")
        if (!template.isFile) return // tests may run outside the repository root
        val text = template.readText()
        assertTrue(text.contains("workflow_dispatch:"))
        assertTrue(text.contains("actions/upload-artifact@v4"))
        assertTrue(text.contains("runs-on: ubuntu-latest"))
        assertFalse(text.contains("ORQEN_KEYSTORE"))
        assertTrue(text.contains(AndroidWorkflowTemplate.SIGNING_MARKER))
        assertTrue(text.contains("secrets.PROJECT_APK_KEYSTORE_B64"))
    }
}
