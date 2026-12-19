package com.orqen.harness.runtime

import com.orqen.harness.model.ProjectType
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceBuildLaneTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun androidAt(root: File) {
        File(root, "settings.gradle.kts").writeText("include(\":app\")")
        File(root, "app").mkdirs()
        File(root, "app/build.gradle.kts").writeText("plugins { id(\"com.android.application\") }")
    }

    @Test fun standaloneAndroidAutoDetectsWithoutUsingOtherWorkspace() {
        val android = temporary.newFolder("mobile")
        val other = temporary.newFolder("web")
        File(other, "index.html").writeText("<html></html>")
        androidAt(android)
        assertEquals(WorkspaceBuildLane.ANDROID, WorkspaceBuildLane.inspect(ProjectType.ANDROID, android))
        assertTrue(WorkspaceBuildLane.canBuildAndroid(android))
        assertEquals(WorkspaceBuildLane.ANDROID, WorkspaceBuildLane.inspect(ProjectType.GENERAL, android))
        assertEquals(WorkspaceBuildLane.WEBSITE, WorkspaceBuildLane.inspect(ProjectType.GENERAL, other))
        assertFalse(WorkspaceBuildLane.canBuildAndroid(other))
    }

    @Test fun explicitWebsiteAndGameNeverInheritAnApkWorkflowFromGradleFiles() {
        val root = temporary.newFolder()
        androidAt(root)
        for (type in listOf(ProjectType.WEBSITE, ProjectType.GAME)) {
            val lane = WorkspaceBuildLane.inspect(type, root)
            assertFalse(WorkspaceBuildLane.allowsAndroidApk(lane, explicitGameApk = false))
            assertNotNull(lane.workflowGuidance)
        }
        assertTrue(WorkspaceBuildLane.allowsAndroidApk(WorkspaceBuildLane.GAME, explicitGameApk = true))
        assertFalse(WorkspaceBuildLane.allowsAndroidApk(WorkspaceBuildLane.WEBSITE, explicitGameApk = true))
    }

    @Test fun godotWithGeneratedAndroidFolderStillUsesTheGameLane() {
        val root = temporary.newFolder()
        File(root, "project.godot").writeText("config_version=5")
        androidAt(File(root, "android").apply { mkdir() })
        assertEquals(WorkspaceBuildLane.GAME, WorkspaceBuildLane.inspect(ProjectType.ANDROID, root))
        assertEquals(WorkspaceBuildLane.GAME, WorkspaceBuildLane.inspect(ProjectType.GENERAL, root))
    }

    @Test fun selectedNestedAndroidAppIsSeparateFromMixedRepositoryRoot() {
        val mixed = temporary.newFolder()
        File(mixed, "index.html").writeText("<html></html>")
        val mobile = File(mixed, "mobile").apply { mkdir() }
        androidAt(mobile)
        assertNotEquals(WorkspaceBuildLane.ANDROID, WorkspaceBuildLane.inspect(ProjectType.GENERAL, mixed))
        assertFalse(WorkspaceBuildLane.canBuildAndroid(mixed))
        assertEquals(WorkspaceBuildLane.ANDROID, WorkspaceBuildLane.inspect(ProjectType.ANDROID, mobile))
        assertTrue(WorkspaceBuildLane.canBuildAndroid(mobile))
    }
    @Test fun explicitAndroidWithHtmlAndGodotAssetsKeepsTheAndroidWorkflow() {
        val root = temporary.newFolder()
        androidAt(root)
        File(root, "index.html").writeText("<html>supported workspace file</html>")
        File(root, "project.godot").writeText("config_version=5")
        assertEquals(WorkspaceBuildLane.ANDROID, WorkspaceBuildLane.inspect(ProjectType.ANDROID, root, true))
        assertEquals(WorkspaceBuildLane.ANDROID, WorkspaceBuildLane.inspect(ProjectType.ANDROID, root))
        assertEquals(WorkspaceBuildLane.Targets(apk = true, godot = false, browser = false),
            WorkspaceBuildLane.targets(ProjectType.ANDROID, root, true, null))
        assertEquals(WorkspaceBuildLane.Targets(apk = false, godot = false, browser = true),
            WorkspaceBuildLane.targets(ProjectType.WEBSITE, root, true, null))
        assertEquals(WorkspaceBuildLane.Targets(apk = false, godot = true, browser = false),
            WorkspaceBuildLane.targets(ProjectType.GAME, root, true, "example.game"))
    }

    @Test fun independentGradleSampleDoesNotBecomeRootApkTarget() {
        val root = temporary.newFolder()
        File(root, "build.gradle").writeText("// tooling for this root")
        File(root, "index.html").writeText("<html>website</html>")
        val mobile = File(root, "samples/mobile").apply { mkdirs() }
        androidAt(mobile)
        assertFalse(WorkspaceBuildLane.canBuildAndroid(root))
        assertFalse(WorkspaceBuildLane.targets(ProjectType.ANDROID, root, true, null).apk)
        assertTrue(WorkspaceBuildLane.targets(ProjectType.ANDROID, mobile, true, null).apk)
    }

    @Test fun realAndroidRootIsNotReclassifiedByNestedWebsiteOrGame() {
        val root = temporary.newFolder()
        androidAt(root)
        val documentation = File(root, "docs").apply { mkdir() }
        File(documentation, "index.html").writeText("<html></html>")
        val demo = File(root, "sample-game").apply { mkdir() }
        File(demo, "project.godot").writeText("config_version=5")
        File(root, "example.gd").writeText("# standalone asset")
        File(root, "example.tscn").writeText("[gd_scene]")
        assertEquals(WorkspaceBuildLane.ANDROID, WorkspaceBuildLane.inspect(ProjectType.GENERAL, root))
        assertFalse(WorkspaceBuildLane.targets(ProjectType.ANDROID, root, true, null).godot)
    }

    @Test fun gameApkNeedsAnActualSelectedAndroidTargetAndExplicitGameIntent() {
        val root = temporary.newFolder()
        File(root, "gradlew").writeText("#!/bin/sh")
        assertFalse(WorkspaceBuildLane.targets(ProjectType.GAME, root, true, "example.game").apk)
        androidAt(root)
        assertFalse(WorkspaceBuildLane.targets(ProjectType.GAME, root, true, null).apk)
        assertTrue(WorkspaceBuildLane.targets(ProjectType.GAME, root, true, "example.game").apk)
        val game = File(root, "game").apply { mkdir() }
        File(game, "index.html").writeText("<html></html>")
        File(game, "orqen-game.json").writeText("{}")
        assertEquals(WorkspaceBuildLane.Targets(apk = true, godot = false, browser = true),
            WorkspaceBuildLane.targets(ProjectType.GAME, root, true, null))
    }

    @Test fun automaticAndroidWorkNeverRunsForWebsiteOrGameEvenWithAnExplicitGameExport() {
        val root = temporary.newFolder()
        androidAt(root)
        File(root, "index.html").writeText("<html>same files, different target</html>")
        assertTrue(WorkspaceBuildLane.supportsAutomaticAndroidBuild(ProjectType.ANDROID, root, true))
        assertFalse(WorkspaceBuildLane.supportsAutomaticAndroidBuild(ProjectType.WEBSITE, root, true))
        assertFalse(WorkspaceBuildLane.supportsAutomaticAndroidBuild(ProjectType.GAME, root, true))
        assertFalse(WorkspaceBuildLane.supportsAutomaticAndroidBuild(ProjectType.GENERAL, root, true))
        assertEquals(WorkspaceBuildLane.Route.Android(apkAvailable = true),
            WorkspaceBuildLane.route(ProjectType.ANDROID, root, true, null))
        assertEquals(WorkspaceBuildLane.Route.Website, WorkspaceBuildLane.route(ProjectType.WEBSITE, root, true, null))
        assertEquals(WorkspaceBuildLane.Route.Game(godot = false, browserPreview = true, apkExport = true),
            WorkspaceBuildLane.route(ProjectType.GAME, root, true, "example.game"))
        File(root, "project.godot").writeText("config_version=5")
        assertTrue(WorkspaceBuildLane.targets(ProjectType.GAME, root, true, null).godot)
        assertFalse(WorkspaceBuildLane.supportsAutomaticAndroidBuild(ProjectType.GENERAL, root, false))
        assertTrue(WorkspaceBuildLane.supportsAutomaticAndroidBuild(ProjectType.ANDROID, root, true))
    }

    @Test fun registryAddsFutureWorkflowWithoutChangingAndroidOrTellingUnknownTypesToBuild() {
        val root = temporary.newFolder()
        androidAt(root)
        val original = WorkspaceBuildLane.Registry()
            .register("android-app") { folder, _ -> WorkspaceBuildLane.Route.Android(WorkspaceBuildLane.canBuildAndroid(folder)) }
        val desktop = object : WorkspaceBuildLane.Route {}
        val extended = original.register("desktop") { _, _ -> desktop }
        assertSame(WorkspaceBuildLane.Route.General, original.resolve("desktop", root))
        assertSame(desktop, extended.resolve("desktop", root))
        assertFalse(extended.resolve("desktop", root).targets.apk)
        assertEquals(original.resolve("android-app", root), extended.resolve("android-app", root))
        assertFalse(extended.resolve("future-unknown", root).targets.apk)
        assertTrue(runCatching { extended.register("android-app") { _, _ -> desktop } }.isFailure)
    }

    @Test fun browserGameKeepsItsOwnPreviewWithoutTreatingWebAssetsAsApk() {
        val root = temporary.newFolder()
        File(root, "index.html").writeText("<html>play</html>")
        assertEquals(WorkspaceBuildLane.Targets(apk = false, godot = false, browser = true),
            WorkspaceBuildLane.targets(ProjectType.GAME, root, true, null))
        assertEquals(WorkspaceBuildLane.Targets(apk = false, godot = false, browser = false),
            WorkspaceBuildLane.targets(ProjectType.GENERAL, root, true, null))
    }
}
