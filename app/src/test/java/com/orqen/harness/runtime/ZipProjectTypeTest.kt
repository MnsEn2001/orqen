package com.orqen.harness.runtime

import com.orqen.harness.model.ProjectType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipProjectTypeTest {
    @get:Rule val temp = TemporaryFolder()

    private fun File.entry(relative: String, text: String = "") {
        resolve(relative).apply {
            parentFile.mkdirs()
            writeText(text)
        }
    }

    @Test fun plainGradleOrNodeDoesNotForceAnAppOrWebsite() {
        val workspace = temp.newFolder()
        workspace.entry("settings.gradle.kts")
        workspace.entry("tool/package.json", """{"dependencies": {"typescript": "latest"}}""")
        assertEquals(emptySet<ProjectType>(), zipProjectTypeCandidates(workspace))
    }

    @Test fun wrappedAndroidHasOneRecommendation() {
        val workspace = temp.newFolder()
        workspace.entry("wrapped/settings.gradle.kts")
        workspace.entry("wrapped/app/src/main/AndroidManifest.xml", "<manifest/>")
        assertEquals(setOf(ProjectType.ANDROID), zipProjectTypeCandidates(workspace))
    }

    @Test fun independentRootsRequireAUserChoiceInsteadOfPriorityGuessing() {
        val workspace = temp.newFolder()
        workspace.entry("mobile/settings.gradle")
        workspace.entry("mobile/app/src/main/AndroidManifest.xml", "<manifest/>")
        workspace.entry("website/index.html")
        workspace.entry("godot/project.godot")
        assertEquals(setOf(ProjectType.ANDROID, ProjectType.WEBSITE, ProjectType.GAME),
            zipProjectTypeCandidates(workspace))
    }
}
