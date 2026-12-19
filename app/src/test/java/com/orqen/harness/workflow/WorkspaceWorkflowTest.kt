package com.orqen.harness.workflow

import com.orqen.harness.model.Project
import com.orqen.harness.model.ProjectType
import com.orqen.harness.runtime.AndroidAction
import com.orqen.harness.runtime.WorkspaceBuildLane
import com.orqen.harness.ui.ProjectTopBarAction
import com.orqen.harness.ui.topBarAction
import com.orqen.harness.workflow.android.ApkWorkflowAction
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceWorkflowTest {
    @get:Rule val folder = TemporaryFolder()

    private fun mixed(root: File) {
        root.resolve("settings.gradle.kts").writeText("include(\":app\")")
        root.resolve("app").mkdirs()
        root.resolve("app/build.gradle.kts").writeText("plugins { id(\"com.android.application\") }")
        root.resolve("index.html").writeText("<html></html>")
    }

    private fun workflow(type: ProjectType, root: File, gameApk: String? = null) =
        WorkspaceWorkflow.resolve(type, root, true, gameApk)

    @Test fun sameFolderContentsNeverGiveAnExplicitWebsiteOrGodotAnAndroidOperation() {
        val root = folder.newFolder()
        mixed(root)
        root.resolve("project.godot").writeText("config_version=5")
        val android = workflow(ProjectType.ANDROID, root)
        val game = workflow(ProjectType.GAME, root, "example.game")
        val web = workflow(ProjectType.WEBSITE, root)
        assertTrue(android.mayAutoBuildAndroid)
        assertFalse(android.mayVerifyGodot)
        assertFalse(android.mayPreviewInBrowser)
        assertTrue(game.mayVerifyGodot)
        assertFalse(game.mayPreviewInBrowser)
        assertTrue(web.mayPreviewInBrowser)
        assertFalse(web.mayVerifyGodot)
        for (candidate in listOf(web, game, workflow(ProjectType.GENERAL, root))) {
            assertFalse(candidate.mayAutoBuildAndroid)
            for (action in AndroidAction.entries) {
                assertEquals(ApkWorkflowAction.Unavailable, ApkWorkflowAction.plan(candidate, action, !candidate.mayVerifyGodot))
            }
        }
    }

    @Test fun gameApkExportUsesThePackagingBackendButDoesNotBecomeAndroidAutomation() {
        val root = folder.newFolder()
        mixed(root)
        val game = workflow(ProjectType.GAME, root, "example.game")
        assertEquals(WorkspaceWorkflow.ApkPurpose.GAME_EXPORT, game.apkPurpose)
        assertFalse(game.mayAutoBuildAndroid)
        assertEquals(ApkWorkflowAction.Cloud(WorkspaceWorkflow.ApkPurpose.GAME_EXPORT),
            ApkWorkflowAction.plan(game, AndroidAction.BUILD, true))
        assertEquals(ApkWorkflowAction.Gradle("assembleDebug", reuseArtifact = true, launchAfter = true),
            ApkWorkflowAction.plan(game, AndroidAction.BUILD_AND_RUN, false))
        assertEquals(ProjectTopBarAction.APK_GAME, game.topBarAction())
    }

    @Test fun websiteLookingFilesInAnUncategorizedGameShowGameNotWebsite() {
        val root = folder.newFolder()
        root.resolve("orqen-game.json").writeText("{}")
        root.resolve("index.html").writeText("<html></html>")
        val inferred = WorkspaceWorkflow.resolve(ProjectType.GENERAL, root, false, null)
        assertEquals(WorkspaceBuildLane.GAME, inferred.lane)
        assertEquals(ProjectTopBarAction.WEB_GAME, inferred.topBarAction())
        assertEquals(ProjectTopBarAction.WEBSITE, workflow(ProjectType.WEBSITE, root).topBarAction())
    }

    @Test fun reacquiringCapabilitiesDoesNotChangeThePinnedLane() {
        val root = folder.newFolder()
        val pinned = WorkspaceWorkflow.forLane(WorkspaceBuildLane.ANDROID, root)
        assertFalse(pinned.mayAutoBuildAndroid)
        mixed(root)
        root.resolve("project.godot").writeText("config_version=5")
        assertTrue(WorkspaceWorkflow.forLane(pinned.lane, root).mayAutoBuildAndroid)
        assertFalse(WorkspaceWorkflow.forLane(WorkspaceBuildLane.GAME, root).mayAutoBuildAndroid)
    }

    @Test fun scopeRejectsAnotherProjectOrChangedRootTypeAndExportButNotRenaming() {
        val project = Project(id = "a", name = "Game", description = "", language = "", type = ProjectType.GAME,
            rootPath = "selected", typeExplicitlySelected = true, gameApkApplicationId = "example.game")
        val binding = WorkspaceWorkflowBinding(project)
        assertTrue(binding.matches(project.copy(name = "Renamed", updatedAtMillis = 1L)))
        assertFalse(binding.matches(project.copy(id = "b")))
        assertFalse(binding.matches(project.copy(rootPath = "another")))
        assertFalse(binding.matches(project.copy(type = ProjectType.ANDROID)))
        assertFalse(binding.matches(project.copy(typeExplicitlySelected = false)))
        assertFalse(binding.matches(project.copy(gameApkApplicationId = "example.other")))
        assertFalse(binding.matches(null))
    }

    @Test fun futureModuleKeepsItsCapabilitiesWithoutInheritingAnApkOwner() {
        val root = folder.newFolder()
        mixed(root)
        val newWorkflow = object : WorkspaceBuildLane.Route {
            override val targets = WorkspaceBuildLane.Targets(apk = false, godot = false, browser = true)
        }
        val registry = WorkspaceBuildLane.Registry().register("desktop") { _, _ -> newWorkflow }
        assertSame(newWorkflow, registry.resolve("desktop", root))
        assertSame(WorkspaceBuildLane.Route.General, registry.resolve("unknown", root))
        assertFalse(WorkspaceWorkflow(WorkspaceBuildLane.GENERAL, newWorkflow).mayAutoBuildAndroid)
    }
}
