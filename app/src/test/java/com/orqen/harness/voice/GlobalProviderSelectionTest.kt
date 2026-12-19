package com.orqen.harness.voice

import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.antigravityProjectProfile
import com.orqen.harness.runtime.GlobalAccountConversation
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = com.orqen.harness.OrqenApplication::class)
class GlobalProviderSelectionTest {
    @Test fun chatAndCallReadTheSamePreferenceAndLeaveLegacyValuesInPlace() {
        val expected = listOf("orqen-assistant/shared-model", GLOBAL_TEXT.key, GLOBAL_CALL.key)
        assertEquals(expected, assistantModelSelectionScopes(GLOBAL_TEXT.projectId, GLOBAL_TEXT.chatId))
        assertEquals(expected, assistantModelSelectionScopes(GLOBAL_CALL.projectId, GLOBAL_CALL.chatId))
        assertEquals(listOf("game/main"), assistantModelSelectionScopes("game", "main"))
    }

    @Test fun accountTargetsNeverQualifyForManagedTools() {
        val agy = antigravityProjectProfile("gemini-test")
        assertTrue(globalProviderRouteAvailable(agy, AgentKind.ANTIGRAVITY))
        assertFalse(globalManagedProviderReady(agy, AgentKind.ANTIGRAVITY))
        assertFalse(globalProviderRouteAvailable(agy, AgentKind.DEEPSEEK_HARNESS))
        val claude = ProviderProfile(ProviderKind.CLAUDE, hasSecret = true)
        assertTrue(globalAccountRoute(claude, AgentKind.CLAUDE_CODE))
        assertFalse(globalManagedProviderReady(claude, AgentKind.CLAUDE_CODE))
        val api = ProviderProfile(ProviderKind.DEEPSEEK, hasSecret = true)
        assertTrue(globalManagedProviderReady(api, AgentKind.DEEPSEEK_HARNESS))
        assertFalse(globalAccountRoute(api, AgentKind.DEEPSEEK_HARNESS))
    }

    @Test fun accountIdentityPinsModelWhileProjectScopeIsEnforcedSeparately() {
        fun target(owner: VoiceChatOwner, model: String) =
            VoiceChatTarget(owner, antigravityProjectProfile(model), AgentKind.ANTIGRAVITY, "Orqen", "")
        val one = assistantProviderIdentity(target(GLOBAL_CALL, "gemini-a"))
        assertNotNull(one)
        assertEquals(one, assistantProviderIdentity(target(GLOBAL_TEXT, "gemini-a")))
        assertNotEquals(one, assistantProviderIdentity(target(GLOBAL_CALL, "gemini-b")))
        assertEquals(one, assistantProviderIdentity(target(VoiceChatOwner("game", "main"), "gemini-a")))
    }

    @Test fun nativeCommandsExplicitlyTakeAwayToolsAndDoNotResumeAnExistingAgent() {
        val name = "orqen-dialog-" + "a".repeat(32)
        val config = GlobalAccountConversation.antigravityAgent(name)
        listOf("tools: []", "excludeDefaultComponents: true", "subagent: false", "inheritMcp: false",
            "inheritCustomizations: false", "commandExecutionPolicy: \"off\"").forEach { assertTrue(config.contains(it)) }
        val agy = GlobalAccountConversation.antigravityCommand(name, "gemini-3.8-flash-medium")
        assertEquals(name, agy[agy.indexOf("--agent") + 1])
        assertEquals("gemini-3.8-flash-medium", agy[agy.indexOf("--model") + 1])
        assertTrue("--disable-slash-commands" in agy)
        assertFalse("--conversation" in agy)
        assertFalse("--dangerously-skip-permissions" in agy)
        val claude = GlobalAccountConversation.claudeCommand("claude", "sonnet")
        assertEquals("", claude[claude.indexOf("--tools") + 1])
        assertTrue("--strict-mcp-config" in claude && "--no-session-persistence" in claude)
    }

    @Test fun antigravityOnlyAcceptsTerminalAnswerAndRejectsToolActivity() {
        val reply = """{"event":"result","result":{"status":"SUCCESS","response":"สวัสดี"}}"""
        val step = """{"event":"step_update","step_update":{"step_type":"tool","tool_name":"run_command"}}"""
        assertEquals("สวัสดี", GlobalAccountConversation.antigravityResult(reply))
        assertNull(GlobalAccountConversation.antigravityResult(step + "\n" + reply))
        assertNull(GlobalAccountConversation.antigravityResult("""{"event":"result","result":{"status":"ERROR"}}"""))
    }
}
