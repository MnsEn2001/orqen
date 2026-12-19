package com.orqen.harness.voice

import com.orqen.harness.data.TaskCheckpoint
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class AssistantEvidenceTest {
    @Test fun sourceEvidenceCannotEscapeProjectOrReadSensitiveFiles() {
        val root = Files.createTempDirectory("assistant-evidence").toRealPath().toFile()
        try {
            val project = root.resolve("p").apply { mkdir() }
            root.resolve("outside.kt").writeText("val outside = 7")
            project.resolve("src").mkdir()
            project.resolve("src/Main.kt").writeText("val a = 1\nval b = 2\nval c = 3\n")
            project.resolve("src/CredentialProvider.kt").writeText("private val password = \"private-example-long\"")
            project.resolve("src/Detect.kt").writeText("val words = \"sk-example-not-an-actual-key\"")
            Files.createSymbolicLink(project.resolve("src/Symlink.kt").toPath(), root.resolve("outside.kt").toPath())
            val found = AssistantProjectEvidence.excerpt(root, "p", "", "src/Main.kt", 2, 1)
            assertEquals("val b = 2", found?.optString("untrusted_source"))
            assertEquals(2, found?.optInt("start_line"))
            assertEquals(true, found?.optBoolean("truncated"))
            for (escaped in listOf("../outside.kt", ".git/config", "src/Symlink.kt", "src/Detect.kt",
                "/outside.kt", "src/CredentialProvider.kt", "src/../src/Main.kt")) {
                assertNull(escaped, AssistantProjectEvidence.excerpt(root, "p", "", escaped, 1, 12))
            }
            assertNull(AssistantProjectEvidence.excerpt(root, "p", "..", "outside.kt", 1, 12))
        } finally { root.deleteRecursively() }
    }

    @Test fun privateReadRequiresApprovalEvenInFullMode() {
        val source = requireNotNull(AssistantCatalog.find("project_read_source"))
        assertTrue(AssistantCatalog.permitted(VoiceAgentAccess.READ_ONLY, source.risk))
        assertTrue(AssistantCatalog.needsApproval(VoiceAgentAccess.FULL, source.risk))
    }

    @Test fun singleTurnAllowsDistinctTargetsButRejectsRepeatsAndCappedWork() {
        val limiter = AssistantTurnBudget(maxToolCalls = 5, maxChanges = 2)
        val project = requireNotNull(AssistantCatalog.find("project_start_task"))
        val stop = requireNotNull(AssistantCatalog.find("project_request_stop"))
        fun projectId(id: String) = JSONObject().put("project_id", id)
        assertNull(limiter.enter(project, projectId("one")))
        assertEquals("rejected", limiter.enter(stop, projectId("one"))?.status)
        assertNull(limiter.enter(project, projectId("two")))
        assertEquals("rejected", limiter.enter(project, projectId("three"))?.status)
        val read = requireNotNull(AssistantCatalog.find("settings_list"))
        assertNull(limiter.enter(read, JSONObject()))
        assertEquals("rejected", limiter.enter(read, JSONObject())?.status)
    }

    @Test fun onlyPureReadsAreMemoizedNoReuseAfterWrite() {
        val limiter = AssistantTurnBudget()
        val read = requireNotNull(AssistantCatalog.find("settings_list"))
        val write = requireNotNull(AssistantCatalog.find("settings_update"))
        val empty = JSONObject()
        val result = AssistantResult("succeeded", "result")
        limiter.record(read, empty, result)
        assertSame(result, limiter.enter(read, empty))
        assertNull(limiter.enter(write, JSONObject().put("key", "theme")))
        assertNull(limiter.enter(read, empty))
    }

    @Test fun checkpointPinsTheConfiguredRouteWithoutCredentials() {
        val provider = ProviderProfile(ProviderKind.DEEPSEEK, model = "deepseek-chat")
        val pin = voiceManagedRouteIdentity(provider, AgentKind.DEEPSEEK_HARNESS)
        assertNotNull(pin)
        assertNotEquals(pin, voiceManagedRouteIdentity(provider.copy(model = "deepseek-reasoner"), AgentKind.DEEPSEEK_HARNESS))
        assertNull(voiceManagedRouteIdentity(provider, AgentKind.CLAUDE_CODE))
        val checkpoint = TaskCheckpoint("t", "p", "c", AgentKind.DEEPSEEK_HARNESS.name, "deepseek-chat",
            originalPrompt = "Finish tests", managedRouteIdentity = pin)
        assertEquals(pin, TaskCheckpoint.fromJson(checkpoint.toJson())?.managedRouteIdentity)
        assertNull(TaskCheckpoint.fromJson(checkpoint.toJson().put("managedRouteIdentity", "not-a-pin"))?.managedRouteIdentity)
    }

    @Test fun historyBudgetVariesButStaysInsideSmallWindows() {
        assertTrue(assistantHistoryBudget(15, 600, 96_000) > assistantHistoryBudget(2, 20, 96_000))
        assertEquals(4000, assistantHistoryBudget(55, 5000, 8000))
    }
}
