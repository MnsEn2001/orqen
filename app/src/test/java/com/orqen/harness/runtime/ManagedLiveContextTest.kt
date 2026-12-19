package com.orqen.harness.runtime

import com.orqen.harness.intelligence.ContextLimitResolver
import com.orqen.harness.intelligence.ContextSettingsSnapshot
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

class ManagedLiveContextTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun appliedLimitsReachOnlyTheNextRequestWithoutRestartOrToolReplay() = runBlocking {
        val root = folder.newFolder()
        root.resolve("notes.md").writeText("Observe this fixture.")
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val base = ContextLimitResolver.resolve(profile.model, ContextSettingsSnapshot.DEFAULT, profile.kind.name, "p/c")
        val updated = base.copy(effectiveWindowTokens = base.effectiveWindowTokens / 2)
        var selected = base
        var exchanges = 0
        val events = mutableListOf<RuntimeEvent>()
        val agent = ManagedDshSession({ _, route, _, history, _, session ->
            assertEquals("same-session", session)
            val message = JSONObject()
            if (exchanges++ == 0) {
                assertEquals(base, route.contextLimits)
                selected = updated
                assertEquals(base, route.contextLimits)
                val tool = JSONObject().put("name", "read_file").put("arguments", JSONObject().put("path", "notes.md").toString())
                message.put("tool_calls", JSONArray().put(JSONObject().put("id", "only-read").put("function", tool)))
            } else {
                assertEquals(updated, route.contextLimits)
                assertTrue(history.toString().contains("Observe this fixture."))
                message.put("content", "Reviewed.")
            }
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val route = requireNotNull(ManagedDshRoute.from(profile)).copy(contextLimits = base)
        agent.run("p", "same-session", root.toPath(), profile, route, PermissionMode.FULL_ACCESS, "fixture",
            "Inspect notes.", { false }, { _, _ -> error("unused") }, contextLimitsNow = { selected }) { events += it }
        assertEquals(2, exchanges)
        assertEquals(1, events.filterIsInstance<RuntimeEvent.ToolCompleted>().size)
        assertEquals("Reviewed.", events.filterIsInstance<RuntimeEvent.AssistantDelta>().single().text)
    }
    @Test fun productiveLargeWritesContinueThroughWireAndLocalCompaction() = runBlocking {
        val root = folder.newFolder()
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val limits = ContextLimitResolver.resolve(profile.model, ContextSettingsSnapshot.DEFAULT,
            profile.kind.name, "p/c").copy(effectiveWindowTokens = 32_768)
        var exchanges = 0
        var wireCompacted = false
        var localCompacted = false
        val totalWrites = 32
        val source = "val wide = 42 // stable line\n".repeat(1400)
        val events = mutableListOf<RuntimeEvent>()
        val agent = ManagedDshSession({ _, _, _, messages, tools, _ ->
            if (messages.toString().contains("_orqen_completed_history")) localCompacted = true
            val request = com.orqen.harness.network.ManagedRequestContext.prepare("https://example.test/chat/completions",
                profile.model, com.orqen.harness.model.ProviderProtocol.OPENAI_CHAT, messages, tools, limits)
            assertFalse("An active task exceeded the wire window at exchange $exchanges", request.exceeds(limits))
            assertTrue(request.body.toString().contains("Preserve the original application ID"))
            wireCompacted = wireCompacted || request.compacted
            val n = exchanges++
            val message = if (n >= totalWrites) JSONObject().put("content", "Fixture complete.")
            else JSONObject().put("tool_calls", JSONArray().put(JSONObject().put("id", "write-$n")
                .put("function", JSONObject().put("name", "write_file").put("arguments",
                    JSONObject().put("path", "File$n.kt").put("content", source).toString()))))
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val route = requireNotNull(ManagedDshRoute.from(profile)).copy(contextLimits = limits)
        agent.run("p", "session", root.toPath(), profile, route, PermissionMode.FULL_ACCESS, "fixture",
            "Create test files. Preserve the original application ID.", { false }, { _, _ -> error("unused") }) { events += it }
        assertEquals(totalWrites + 1, exchanges)
        assertTrue(wireCompacted)
        assertTrue(localCompacted)
        assertEquals(totalWrites, events.filterIsInstance<RuntimeEvent.ToolCompleted>().count { it.succeeded == true })
        assertEquals("Fixture complete.", events.filterIsInstance<RuntimeEvent.AssistantDelta>().single().text)
        repeat(totalWrites) { assertEquals(source, root.resolve("File$it.kt").readText()) }
    }

}
