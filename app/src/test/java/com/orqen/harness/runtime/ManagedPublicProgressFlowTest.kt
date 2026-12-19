package com.orqen.harness.runtime

import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.RuntimeEvent
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedPublicProgressFlowTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun publicTextBeforeToolIsNotTheFinalAnswerOrPrivateReasoning() = runBlocking {
        val root = folder.newFolder().toPath()
        val events = mutableListOf<RuntimeEvent>()
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        var round = 0
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            val message = JSONObject()
            if (round++ == 0) {
                val call = JSONObject().put("id", "write-once").put("function", JSONObject()
                    .put("name", "write_file").put("arguments", JSONObject()
                        .put("path", "page.txt").put("content", "hello").toString()))
                message.put("content", "Saving the requested page.").put("tool_calls", JSONArray().put(call))
                    .put("reasoning_content", "NEVER_SHOW_THIS_PRIVATE_TEST_TEXT")
            } else message.put("content", "Page saved.")
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        session.run("project", "run", root, profile, checkNotNull(ManagedDshRoute.from(profile)),
            PermissionMode.FULL_AUTO, "fixture", "Save a page", { false }, { _, _ -> "" }) { events += it }
        val update = events.filterIsInstance<RuntimeEvent.RuntimeLog>()
            .single { it.title == ManagedPublicProgress.EVENT_TITLE }
        assertEquals("Saving the requested page.", update.detail)
        assertTrue(events.indexOf(update) < events.indexOfFirst { it is RuntimeEvent.ToolStarted })
        assertEquals("Page saved.", events.filterIsInstance<RuntimeEvent.AssistantDelta>().single().text)
        assertFalse(events.toString().contains("NEVER_SHOW_THIS_PRIVATE_TEST_TEXT"))
        assertEquals("hello", root.resolve("page.txt").toFile().readText())
    }
}
