package com.orqen.harness.voice

import java.nio.file.Path
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class FullEvidenceAccessTest {
    private val project = AssistantExecutionScope(AssistantScope.PROJECT_ASSISTANT, "call",
        VoiceChatOwner("shop", "work"), "selected-service-and-model",
        AssistantWorkspaceBinding(Path.of("shop"), "root"))
    private val global = AssistantExecutionScope(AssistantScope.GLOBAL_ASSISTANT, "turn",
        GLOBAL_TEXT, "selected-global-service-and-model", null)
    private val search = requireNotNull(AssistantCatalog.find("project_search_code"))
    private fun searchArgs(id: String = "shop") =
        JSONObject().put("project_id", id).put("path", "src").put("query", "checkout")

    @Test fun exactProjectSearchIsCoveredWithoutApprovingEveryResult() {
        val args = searchArgs()
        for (scope in listOf(project, global, global.copy(owner = GLOBAL_CALL))) {
            assertEquals("shop" to null, fullEvidenceTarget(scope, true, search, args))
            assertFalse(assistantToolNeedsApproval(VoiceAgentAccess.FULL, search, args, true, scope,
                fullEvidenceGrant = true))
            assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, search, args, false, scope))
            assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.ASK, search, args, false, scope,
                fullEvidenceGrant = true))
        }
    }

    @Test fun noNewGrantForLowerModeRecipientMismatchMissingScopeOrForgedArgs() {
        val args = searchArgs()
        assertNull(fullEvidenceTarget(project, false, search, args))
        assertNull(fullEvidenceTarget(project.copy(providerIdentity = ""), true, search, args))
        assertNull(fullEvidenceTarget(project.copy(workspace = null), true, search, args))
        assertNull(fullEvidenceTarget(global.copy(owner = project.owner), true, search, args))
        assertNull(fullEvidenceTarget(project, true, search, searchArgs("another")))
        assertNull(fullEvidenceTarget(global, true, search, args.put("recipient", "unselected-provider")))
    }

    @Test fun scopedHistoryKeepsItsExactChatAndEvidenceCannotApproveLaterMutations() {
        val history = requireNotNull(AssistantCatalog.find("project_read_history"))
        val args = JSONObject().put("project_id", "shop").put("chat_id", "work")
        assertEquals("shop" to "work", fullEvidenceTarget(project, true, history, args))
        assertNull(fullEvidenceTarget(project, true, history, args.put("chat_id", "private-chat")))
        val start = requireNotNull(AssistantCatalog.find("project_start_task"))
        val task = args.put("chat_id", "work").put("instruction", "Make a project edit")
        assertNull(fullEvidenceTarget(project, true, start, task))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.FULL, start, task, true, project))
        val browser = requireNotNull(AssistantCatalog.find("browser_diagnostics"))
        assertNull(fullEvidenceTarget(global, true, browser, JSONObject().put("project_id", "shop")))
    }
}
