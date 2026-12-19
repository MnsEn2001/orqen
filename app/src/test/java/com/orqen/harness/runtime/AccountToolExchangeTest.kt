package com.orqen.harness.runtime

import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.RuntimeEvent
import com.orqen.harness.model.antigravityProjectProfile
import com.orqen.harness.voice.AssistantCatalog
import com.orqen.harness.voice.VoiceAgentAccess
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AccountToolExchangeTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun accountTransportUsesSelectedModelAndRealManagedWorkspace() = runBlocking {
        val work = folder.newFolder("workspace")
        val src = work.resolve("sample.txt").apply { writeText("old value") }
        val sibling = folder.newFile("other.txt").apply { writeText("outside") }
        val profile = antigravityProjectProfile("gemini-fixture")
        val route = requireNotNull(ManagedDshRoute.from(profile))
        val events = mutableListOf<RuntimeEvent>()
        var exchanges = 0
        var pending = false
        val received = mutableListOf<String>()
        val amendment = "Also create a follow-up note"
        val agent = ManagedDshSession({ selected, pin, key, messages, tools, _ ->
            assertSame(profile, selected)
            assertEquals("gemini-fixture", pin.model)
            assertTrue(pin.accountTransport)
            assertEquals("", pin.baseUrl)
            assertEquals("", key)
            AccountToolExchange.exchange(messages, tools) { prompt ->
                assertFalse(prompt.contains(work.canonicalPath))
                when (exchanges++) {
                    0 -> """{"calls":[{"name":"read_file","arguments":{"path":"sample.txt"}}]}"""
                    1 -> {
                        assertTrue(prompt.contains("old value"))
                        """{"calls":[{"name":"edit_file","arguments":{"path":"sample.txt","old_text":"old value","new_text":"old value plus update","reason":"User request"}}]}"""
                    }
                    2 -> {
                        assertEquals("old value plus update", src.readText())
                        assertTrue(prompt.contains(amendment))
                        """{"calls":[{"name":"write_file","arguments":{"path":"followup.txt","content":"next","reason":"Follow-up request"}}]}"""
                    }
                    else -> {
                        assertEquals("old value plus update", src.readText())
                        assertEquals("next", work.resolve("followup.txt").readText())
                        """{"content":"Updated the fixture."}"""
                    }
                }
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> error("No remembered approvals") })
        agent.run("project", "account-session", work.toPath(), profile, route, PermissionMode.FULL_ACCESS,
            "", "Update sample.txt by appending plus update to the existing value.", { false }, { _, _ -> "" },
            takeSteering = { if (pending) listOf(amendment).also { pending = false } else emptyList() },
            onSteeringRead = { received.addAll(it) }) {
            events += it
            assertFalse(it is RuntimeEvent.ToolRequested)
            if (it is RuntimeEvent.ToolCompleted && it.toolName == "edit_file") pending = true
        }
        assertEquals(4, exchanges)
        assertEquals(listOf(amendment), received)
        assertEquals("outside", sibling.readText())
        assertTrue(events.filterIsInstance<RuntimeEvent.ToolCompleted>().any { it.toolName == "edit_file" })
        assertEquals("Updated the fixture.", events.filterIsInstance<RuntimeEvent.AssistantDelta>().last().text)
    }

    @Test fun unknownToolsMalformedBatchesAndDuplicateOutputNeverBecomeActions() {
        val tools = AssistantCatalog.schema(VoiceAgentAccess.FULL)
        listOf(
            """{"calls":[{"name":"run_command","arguments":{}}]}""",
            """{"calls":[{"name":"project_search_code","arguments":{"project_id":"p","path":".","query":"q","other_provider":"p2"}}]}""",
            """{"calls":[{"name":"project_search_code","arguments":{"project_id":"p","path":"."}}]}""",
            """{"calls":[{"name":"project_search_code","arguments":{}}],"content":"Done"}""",
            """{"content":"One"} {"content":"Two"}""",
        ).forEach { assertNull(AccountToolExchange.parse(it, tools)) }
        assertNull(AccountToolExchange.parse("""{"calls":[{"name":"device_info","arguments":{}}]}""", JSONArray()))
        assertNotNull(AccountToolExchange.parse("""{"calls":[{"name":"device_info","arguments":{}}]}""", tools))
    }

    @Test fun proposalsDoNotTurnOnNativeToolsOrResumeExistingCliConversation() {
        val agent = "orqen-dialog-" + "a".repeat(32)
        val policy = GlobalAccountConversation.antigravityAgent(agent, proposeTools = true)
        assertTrue(policy.contains("tools: []"))
        assertTrue(policy.contains("inheritMcp: false"))
        assertTrue(policy.contains("inheritCustomizations: false"))
        assertTrue(policy.contains("commandExecutionPolicy: \"off\""))
        assertFalse("--dangerously-skip-permissions" in GlobalAccountConversation.antigravityCommand(agent, "fixture"))
        assertFalse("--conversation" in GlobalAccountConversation.antigravityCommand(agent, "fixture"))
        assertFalse(ExternalRuntimeApproval.canExecuteTools(AgentKind.ANTIGRAVITY))
    }
}
