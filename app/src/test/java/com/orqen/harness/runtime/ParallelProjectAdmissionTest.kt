package com.orqen.harness.runtime

import android.app.Application
import com.orqen.harness.model.Project
import com.orqen.harness.model.ProjectChat
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, manifest = Config.NONE, sdk = [34])
class ParallelProjectAdmissionTest {
    @Test fun reservationsArePerProjectAndConsentOnlyCoversTheIdentifiedRuns() {
        val app = RuntimeEnvironment.getApplication()
        val first = Project(name = "Game", description = "", language = "")
        val second = Project(name = "Shop", description = "", language = "")
        val third = Project(name = "Notes", description = "", language = "")
        val chats = listOf(first, second, third).associate { it.id to ProjectChat() }
        val primary = File(app.filesDir, "workspaces/primary").apply { mkdirs() }
        val api = ProviderProfile(ProviderKind.DEEPSEEK, model = "first-model")
        val sameAccount = api.copy(model = "different-model")
        val otherApi = ProviderProfile(ProviderKind.LLM_ROUTER, model = "other-model")
        fun start(project: Project, profile: ProviderProfile, consent: Set<String> = emptySet()) =
            ParallelProjectWork.start(app, project, chats.getValue(project.id),
                File(app.filesDir, "workspaces/${project.id}").apply { mkdirs() },
                primary, profile, "test-key", "Make a local change.", confirmedParallelRuns = consent)
        fun id(project: Project) = requireNotNull(ParallelProjectWork.forProject(project.id)).id
        try {
            assertTrue(start(first, api))
            val firstId = id(first)
            assertFalse(start(first, otherApi))
            assertFalse(start(second, sameAccount))
            assertFalse(start(second, sameAccount, setOf("stale-run")))
            assertTrue(start(second, sameAccount, setOf(firstId)))
            val secondId = id(second)
            assertNotEquals(firstId, secondId)
            assertTrue(ParallelProjectWork.full())
            assertFalse(start(third, otherApi))
            ParallelProjectWork.stop(firstId)
            assertFalse(ParallelProjectWork.owns(first.id))
            assertTrue(ParallelProjectWork.owns(second.id))
            assertTrue(start(third, otherApi))
            assertEquals(secondId, id(second))
            assertEquals("other-model", ParallelProjectWork.forProject(third.id)?.model)
        } finally {
            listOf(first, second, third).forEach {
                ParallelProjectWork.forProject(it.id)?.let { run -> ParallelProjectWork.stop(run.id) }
                ParallelProjectWork.forget(it.id)
            }
        }
    }
}
