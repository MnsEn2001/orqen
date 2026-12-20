package com.orqen.harness.voice

import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.runtime.PermissionMode
import java.nio.file.Files
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FullEvidenceTurnTest {
    @Test fun projectCallGlobalChatAndGlobalCallDeliverFilteredSearchWithoutApproval() {
        listOf(VoiceChatOwner("shop", "work"), GLOBAL_TEXT, GLOBAL_CALL).forEach { runTurn(it, false) }
    }

    @Test fun changedWorkspaceDiscardsSearchResultBeforeItReachesTheModel() {
        runTurn(GLOBAL_TEXT, true)
    }

    @Test fun allCallAndChatScopesDispatchRealUtilityAndReturnObservedResult() {
        listOf(VoiceChatOwner("shop", "work"), GLOBAL_TEXT, GLOBAL_CALL).forEach {
            runTurn(it, false, utility = true)
        }
    }

    @Test fun explicitMaximumDirectEditsUseCurrentAssistantWithoutDispatchOrReview() {
        listOf(VoiceChatOwner("shop", "work"), GLOBAL_TEXT, GLOBAL_CALL).forEach {
            runTurn(it, false, direct = true)
        }
    }

    private fun runTurn(owner: VoiceChatOwner, replaceRoot: Boolean, utility: Boolean = false, direct: Boolean = false) = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        VoiceAgentAccess.save(context, VoiceAgentAccess.FULL)
        val parent = Files.createTempDirectory("assistant-turn").toRealPath().toFile()
        try {
            val root = parent.resolve("shop").apply { mkdir() }
            root.resolve("Checkout.kt").writeText("val checkoutRef = 11")
            root.resolve(".env").writeText("val checkoutPrivate = 12")
            val profile = ProviderProfile(ProviderKind.CUSTOM, baseUrl = "https://example.invalid/v1", model = "fixture")
            val target = VoiceChatTarget(owner, profile, AgentKind.DEEPSEEK_HARNESS, "Shop", "Work")
            var binding = AssistantWorkspaceBinding.capture(parent, "shop", "")
            val host = object : VoiceProjectRoute {
                override fun projects() = listOf(AssistantProject("shop", "Shop", "", "WEB"))
                override fun summary(projectId: String): String? = null
                override fun activate(projectId: String): VoiceChatOwner? = null
                override fun projectPermissionMode(owner: VoiceChatOwner) = PermissionMode.FULL_ACCESS
                override fun workspaceBinding(owner: VoiceChatOwner) = binding
                override fun projectEvidenceBinding(projectId: String, chatId: String?) =
                    binding.takeIf { projectId == "shop" && chatId == null }
                override fun target(owner: VoiceChatOwner, utterance: String) = target
                override fun submit(target: VoiceChatTarget, utterance: String, imageNotes: String?) = VoiceAdmission.Rejected
                override fun stopProjectWork(projectId: String, chatId: String?) = false
                override fun report(owner: VoiceChatOwner, text: String) = false
                override fun watch(owner: VoiceChatOwner, userId: String) = emptyFlow<VoiceWorkStatus>()
                override suspend fun directProjectMutation(scope: AssistantExecutionScope, tool: String, args: JSONObject,
                    binding: AssistantWorkspaceBinding, canContinue: () -> Boolean): AssistantResult {
                    assertNull(AssistantApproval.state.value)
                    assertTrue(canContinue())
                    assertEquals(owner, scope.owner)
                    val recovery = requireNotNull(com.orqen.harness.runtime.ProjectFileRecovery.forProject(parent.resolve("recovery"), "shop", binding.root))
                    return AssistantDirectProjectTools.applyFile(binding.root, tool, args, recovery::capture, canContinue)
                }
                override suspend fun inspectWorkspace(projectId: String, mode: String, path: String,
                    query: String, offset: Int, limit: Int): JSONObject? {
                    assertNull(AssistantApproval.state.value)
                    return AssistantProjectEvidence.inspect(parent, projectId, "", mode, path, query, offset, limit, null)
                        .also { if (replaceRoot) binding = binding?.copy(fingerprint = "new-root") }
                }
            }
            var exchangeCount = 0
            val reply = runAssistantTurn(context, VoiceCallStart("fixture-call", owner, "en-US"),
                target, host, emptyList(), if (utility) "Calculate 2+3*4" else if (direct) "Edit Checkout.kt in Shop directly" else "Search checkout in Shop", modelExchange = { messages, tools ->
                    val message = if (exchangeCount++ == 0) {
                        val name = if (utility) "math_calculate" else if (direct) "project_edit_file" else "project_search_code"
                        assertTrue(tools.toString().contains(name))
                        val args = if (utility) JSONObject().put("expression", "2+3*4")
                            else if (direct) JSONObject().put("project_id", "shop").put("path", "Checkout.kt")
                                .put("reason", "requested change").put("old_text", "val checkoutRef = 11").put("new_text", "val checkoutRef = 12")
                            else JSONObject().put("project_id", "shop").put("path", ".").put("query", "checkout")
                        JSONObject().put("tool_calls", JSONArray().put(JSONObject().put("id", "search-1")
                            .put("function", JSONObject().put("name", name).put("arguments", args.toString()))))
                    } else {
                        val delivered = messages.getJSONObject(messages.length() - 1).getString("content")
                        if (utility) {
                            val wire = JSONObject(delivered)
                            assertEquals("succeeded", wire.getString("status"))
                            assertEquals("14", wire.getJSONObject("data").getString("result"))
                        } else if (direct) {
                            val wire = JSONObject(delivered)
                            assertEquals("succeeded", wire.getString("status"))
                            assertEquals("val checkoutRef = 12", root.resolve("Checkout.kt").readText())
                        } else {
                            assertEquals(!replaceRoot, delivered.contains("checkoutRef"))
                            assertFalse(delivered.contains("checkoutPrivate"))
                            if (replaceRoot) assertTrue(delivered.contains("rejected"))
                        }
                        JSONObject().put("content", "Search finished.")
                    }
                    JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message)))
                })
            assertEquals(2, exchangeCount)
            assertEquals("Search finished.", reply)
            assertNull(AssistantApproval.state.value)
        } finally { parent.deleteRecursively() }
    }
}
