package com.orqen.harness.runtime

import com.orqen.harness.model.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedWebsiteEndToEndTest {
    @get:Rule val folder = TemporaryFolder()

    private val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "selected-model")
    private val route = ManagedDshRoute.from(profile)!!

    private fun call(index: Int, name: String, vararg fields: Pair<String, String>) = JSONObject()
        .put("id", "tool-$index").put("type", "function").put("function",
            JSONObject().put("name", name).put("arguments", JSONObject(fields.toMap()).toString()))

    private fun reply(vararg calls: JSONObject, text: String = "") = JSONObject().put("choices", JSONArray()
        .put(JSONObject().put("message", JSONObject().put("role", "assistant").put("content", text)
            .put("tool_calls", JSONArray(calls.toList())))))

    @Test fun runCreatesRealWebsiteOneSessionAndApprovalWaitsForOwner() = runBlocking {
        val root = folder.newFolder("site")
        var series = 0
        val requests = mutableListOf<ToolRequest>()
        val events = mutableListOf<RuntimeEvent>()
        lateinit var agent: ManagedDshSession
        agent = ManagedDshSession({ _, chosen, _, messages, _, session ->
            assertEquals("selected-model", chosen.model)
            assertEquals("site-session", session)
            when (series++) {
                0 -> reply(call(0, "write_file", "path" to "index.html", "content" to "<h1>Café</h1>"),
                    call(1, "write_file", "path" to "style.css", "content" to "h1{color:green}"))
                1 -> {
                    assertEquals("tool-1", messages.getJSONObject(messages.length() - 1).getString("tool_call_id"))
                    assertTrue(root.resolve("index.html").isFile)
                    reply(call(2, "delete_file", "path" to "style.css", "reason" to "Already inlined"))
                }
                2 -> {
                    assertTrue(messages.getJSONObject(messages.length() - 1).getString("content").contains("did not approve"))
                    reply(call(3, "read_file", "path" to "index.html"))
                }
                else -> {
                    assertEquals("<h1>Café</h1>", messages.getJSONObject(messages.length() - 1).getString("content"))
                    reply(text = "สร้างหน้าแรกแล้ว")
                }
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> fail("Should not remember this request") })
        agent.run("project", "site-session", root.toPath(), profile, route, PermissionMode.FULL_ACCESS,
            "placeholder", ManagedWebsiteBrief.instructions, { false }, { _, _ -> error("Not required") }) { event ->
            events += event
            if (event is RuntimeEvent.ToolRequested) {
                requests += event.request
                assertTrue(root.resolve("style.css").exists())
                agent.respond(event.request.copy(sessionId = "other-session"), true)
                agent.respond(event.request, false)
            }
        }
        assertEquals(4, series)
        assertEquals(listOf("delete_file"), requests.map { it.toolName })
        assertTrue(root.resolve("style.css").exists())
        assertEquals("สร้างหน้าแรกแล้ว", events.filterIsInstance<RuntimeEvent.AssistantDelta>().single().text)
    }

    @Test fun managedDeleteOnlyRunsAfterTheExactOneTimeApproval() = runBlocking {
        val root = folder.newFolder("approval")
        val target = root.resolve("obsolete.txt").apply { writeText("fixture") }
        val keep = root.resolve("keep.txt").apply { writeText("keep me") }
        var turn = 0
        val events = mutableListOf<RuntimeEvent>()
        val agent = ManagedDshSession({ _, _, _, _, _, _ ->
            if (turn++ == 0) reply(call(0, "delete_file", "path" to target.name, "reason" to "Obsolete fixture"))
            else reply(text = "Done")
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> fail("Deletion cannot be remembered") })
        agent.run("project", "site", root.toPath(), profile, route, PermissionMode.FULL_ACCESS, "fixture",
            "Remove obsolete test data", { false }, { _, _ -> "" }) { event ->
            events += event
            if (event is RuntimeEvent.ToolRequested) {
                assertTrue(target.isFile)
                assertFalse(agent.respond(event.request.copy(affectedPaths = listOf(keep.name)), true))
                assertTrue(agent.respond(event.request, true, remember = true))
                assertFalse(agent.respond(event.request, true))
            }
        }
        assertFalse(target.exists())
        assertTrue(keep.isFile)
        assertTrue(events.any { it is RuntimeEvent.ToolApproved })
    }

    @Test fun managedRuntimeInstallationObeysModeAndRejectsArbitraryComponents() = runBlocking {
        for ((mode, explicit, expectedPrompts) in listOf(
            Triple(PermissionMode.CONFIRM_RISKY, true, 1),
            Triple(PermissionMode.FULL_ACCESS, false, 1),
            Triple(PermissionMode.FULL_ACCESS, true, 0),
        )) {
            val root = folder.newFolder("${mode.id}-$explicit")
            var exchanges = 0
            var prompts = 0
            var installs = 0
            lateinit var agent: ManagedDshSession
            agent = ManagedDshSession({ _, _, _, messages, tools, _ ->
                assertTrue(tools.toString().contains("install_runtime_tool"))
                if (exchanges++ == 0) reply(
                    call(0, "install_runtime_tool", "component" to "untrusted-url", "reason" to "test"),
                    call(1, "install_runtime_tool", "component" to "python", "reason" to "Parse a Python file"),
                    call(2, "install_runtime_tool", "component" to "python", "reason" to "Duplicate request"))
                else {
                    assertTrue(messages.toString().contains("already attempted"))
                    reply(text = "Finished")
                }
            }, { selected, _ -> PermissionPolicy(selected) }, { _, _, _ -> fail("Installation approval is not remembered") },
                maximumStillAllowed = { explicit }, liveFilePermission = if (explicit) ({ mode }) else null)
            agent.run("project", "install-session", root.toPath(), profile, route, mode,
                "placeholder", "Verify Python", { false }, { _, _ -> "" },
                installPython = { installs++; "Installed" }) { event ->
                if (event is RuntimeEvent.ToolRequested) {
                    prompts++
                    assertEquals(0, installs)
                    agent.respond(event.request, true, remember = true)
                }
            }
            assertEquals(expectedPrompts, prompts)
            assertEquals(1, installs)
        }
    }
}
