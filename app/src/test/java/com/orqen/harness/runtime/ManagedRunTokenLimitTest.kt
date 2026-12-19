package com.orqen.harness.runtime

import com.orqen.harness.intelligence.*
import com.orqen.harness.model.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedRunTokenLimitTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun chatChoicePersistsWithoutChangingContextOrAnotherChat() {
        val original = ContextSettingsSnapshot(global = ContextLimitSettings(preset = "32k", autoCompact = false))
        val changed = original.withScope(ContextSettingsScope.CHAT, "p/a",
            ContextLimitSettings(managedRunTokenLimit = 16_000_000L))
        val restored = ContextSettingsSnapshot.fromJson(changed.toJson().toString())
        val a = ContextLimitResolver.resolve("fixture", restored, chatKey = "p/a")
        val b = ContextLimitResolver.resolve("fixture", restored, chatKey = "p/b")
        assertEquals(16_000_000L, a.managedRunTokenLimit)
        assertEquals(8_000_000L, b.managedRunTokenLimit)
        assertEquals(b.effectiveWindowTokens, a.effectiveWindowTokens)
        assertFalse(a.autoCompact)
        assertEquals(0L, ContextLimitSettings.fromJson(JSONObject().put("managedRunTokenLimit", Long.MAX_VALUE)).managedRunTokenLimit)
    }

    @Test fun compactionWatermarkIsRecurringWithoutOverflowOrAHardStop() {
        val budget = ManagedWorkloadBudget { 0L }
        budget.recordUsage(7_999_999L)
        assertFalse(budget.takeCompactionOpportunity(8_000_000L))
        budget.recordUsage(1L)
        assertTrue(budget.takeCompactionOpportunity(8_000_000L))
        assertFalse(budget.takeCompactionOpportunity(8_000_000L))
        budget.recordUsage(16_000_001L)
        assertTrue(budget.takeCompactionOpportunity(16_000_000L))
        budget.recordUsage(Long.MAX_VALUE)
        budget.recordUsage(Long.MAX_VALUE)
        assertTrue(budget.takeCompactionOpportunity(2_000_000L))
        assertFalse(budget.takeCompactionOpportunity(2_000_000L))
    }

    @Test fun changingToHigherWatermarkKeepsOriginalToolResult() = runBlocking { runTask(lower = false) }

    @Test fun changingToLowerWatermarkDoesNotStopTheSameTask() = runBlocking { runTask(lower = true) }

    private suspend fun runTask(lower: Boolean) {
        val root = temp.newFolder()
        root.resolve("notes.md").writeText("Original saved working evidence.")
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val initial = ContextLimitResolver.resolve(profile.model, ContextSettingsSnapshot.DEFAULT)
        val updated = initial.copy(managedRunTokenLimit = if (lower) 2_000_000L else 16_000_000L,
            effectiveWindowTokens = initial.effectiveWindowTokens / 2)
        var selected = initial
        var calls = 0
        var reads = 0
        val agent = ManagedDshSession({ _, route, _, history, _, session ->
            assertEquals("same-task", session)
            calls++
            val msg = if (calls == 1) {
                assertEquals(initial, route.contextLimits)
                val tool = JSONObject().put("name", "read_file").put("arguments", "{\"path\":\"notes.md\"}")
                JSONObject().put("tool_calls", JSONArray().put(JSONObject().put("id", "read-1").put("function", tool)))
            } else {
                assertEquals(updated, route.contextLimits)
                assertTrue(history.toString().contains("Original saved working evidence."))
                JSONObject().put("content", "Done with the existing files.")
            }
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", msg)))
                .put(ManagedWorkloadBudget.REPLY_USAGE, if (calls == 1) 7_900_000L else 2_100_000L)
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val route = requireNotNull(ManagedDshRoute.from(profile)).copy(contextLimits = initial)
        val failure = runCatching {
            agent.run("p", "same-task", root.toPath(), profile, route, PermissionMode.FULL_ACCESS, "fixture",
                "Inspect notes.", { false }, { _, _ -> "" }, contextLimitsNow = { selected }) {
                if (it is RuntimeEvent.ToolCompleted && it.toolName == "read_file") {
                    reads++
                    selected = updated
                }
            }
        }.exceptionOrNull()
        assertEquals(1, reads)
        assertNull(failure?.stackTraceToString(), failure)
        assertEquals(2, calls)
    }
}
