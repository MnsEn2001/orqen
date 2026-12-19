package com.orqen.harness.ui

import android.app.Application
import com.orqen.harness.data.AppPreferences
import com.orqen.harness.model.Project
import com.orqen.harness.model.ProjectType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [34])
class ProjectTopBarActionTest {
    private fun project(type: ProjectType, explicit: Boolean = true) =
        Project(name = "Imported", description = "", language = "", type = type, typeExplicitlySelected = explicit)

    @Test fun savedAndroidWinsAfterReopenEvenWhenGodotSuppressesTheAndroidScanFlag() {
        val context = RuntimeEnvironment.getApplication()
        AppPreferences(context).saveProjects(listOf(project(ProjectType.ANDROID)))
        val restored = AppPreferences(context).loadProjects().single()
        assertEquals(ProjectTopBarAction.ANDROID_APK, projectTopBarAction(restored, false, true, true))
        assertEquals(ProjectTopBarAction.ANDROID_APK, projectTopBarAction(restored, false, false, false))
    }

    @Test fun legacyAndroidTagDoesNotHideTheGodotRunner() {
        assertEquals(ProjectTopBarAction.GODOT_GAME,
            projectTopBarAction(project(ProjectType.ANDROID, explicit = false), false, true, true))
    }

    @Test fun websiteDoesNotSwitchToBuildOrGameEvenWithBothMarkers() {
        assertEquals(ProjectTopBarAction.WEBSITE, projectTopBarAction(project(ProjectType.WEBSITE), true, true, true))
    }

    @Test fun gamesKeepTheControllerAndUseTheirAvailableRunner() {
        val game = project(ProjectType.GAME)
        assertEquals(ProjectTopBarAction.GODOT_GAME, projectTopBarAction(game, true, true, true))
        assertEquals(ProjectTopBarAction.APK_GAME, projectTopBarAction(game, true, false, true))
        assertEquals(ProjectTopBarAction.WEB_GAME, projectTopBarAction(game, false, false, true))
        assertEquals(ProjectTopBarAction.NO_GAME_TARGET, projectTopBarAction(game, false, false, false))
        assertEquals(ProjectTopBarAction.NO_GAME_TARGET,
            projectTopBarAction(game.copy(gameApkApplicationId = "test.game"), false, false, false))
    }

    @Test fun onlyAnUncategorizedLegacyWorkspaceUsesDetectedCategory() {
        assertNull(projectTopBarAction(project(ProjectType.GENERAL), true, true, true))
        val legacy = project(ProjectType.GENERAL, explicit = false)
        assertEquals(ProjectTopBarAction.GODOT_GAME, projectTopBarAction(legacy, false, true, true))
        assertEquals(ProjectTopBarAction.ANDROID_APK, projectTopBarAction(legacy, true, false, true))
        assertEquals(ProjectTopBarAction.WEBSITE, projectTopBarAction(legacy, false, false, true))
        assertNull(projectTopBarAction(null, true, true, true))
    }
}
