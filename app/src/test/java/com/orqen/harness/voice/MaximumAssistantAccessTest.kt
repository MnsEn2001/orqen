package com.orqen.harness.voice

import java.nio.file.Files
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class MaximumAssistantAccessTest {
    private val global = AssistantExecutionScope(AssistantScope.GLOBAL_ASSISTANT, "turn", GLOBAL_TEXT, "provider", null)
    private fun args(path: String, text: String = "new") = JSONObject().put("project_id", "shop")
        .put("path", path).put("reason", "requested fix").put("content", text)

    @Test fun maximumOnlyExposesDirectToolsAndSkipsRegisteredApprovals() {
        val read = AssistantCatalog.find("project_read_source")!!
        val readArgs = JSONObject().put("project_id", "shop").put("path", "Main.kt").put("from", "1").put("count", "4")
        val write = AssistantCatalog.find("project_write_file")!!
        assertFalse(AssistantCatalog.schema(VoiceAgentAccess.FULL, global).toString().contains(write.name))
        assertTrue(AssistantCatalog.schema(VoiceAgentAccess.FULL, global, explicitMaximum = true).toString().contains(write.name))
        assertFalse(AssistantCatalog.schema(VoiceAgentAccess.ASK, global, explicitMaximum = true).toString().contains(write.name))
        assertFalse(assistantToolNeedsApproval(VoiceAgentAccess.FULL, write, args("Main.kt"), true, global, explicitMaximum = true))
        assertTrue(assistantToolNeedsApproval(VoiceAgentAccess.ASK, write, args("Main.kt"), false, global, explicitMaximum = true))
        assertNull(AssistantCatalog.find("project_delete"))
        assertNull(AssistantCatalog.find("delete_project"))
        assertTrue(read.risk == AssistantRisk.PRIVATE_READ)
    }

    @Test fun projectScopeNeverEditsAnotherProject() {
        val scope = global.copy(scope = AssistantScope.PROJECT_ASSISTANT, owner = VoiceChatOwner("different", "chat"))
        assertFalse(scope.authorizes("project_write_file", args("Main.kt")))
        assertFalse(scope.authorizes("project_post_message", JSONObject().put("project_id", "different").put("chat_id", "other")))
    }

    @Test fun directFilesBackUpAndVerifyAndRejectRootOrStaleGrant() {
        val root = Files.createTempDirectory("direct-edits")
        try {
            val file = root.resolve("Main.kt").toFile().apply { writeText("val a = 1") }
            val edit = JSONObject().put("project_id", "shop").put("path", "Main.kt")
                .put("reason", "requested fix").put("old_text", "val a = 1").put("new_text", "val a = 2")
            val backupDenied = AssistantDirectProjectTools.applyFile(root, "project_edit_file", edit, { false }, { true })
            assertEquals("rejected", backupDenied.status)
            assertEquals("val a = 1", file.readText())
            val recovery = requireNotNull(com.orqen.harness.runtime.ProjectFileRecovery.forProject(root.toFile().resolve("private"), "shop", root))
            val changed = AssistantDirectProjectTools.applyFile(root, "project_edit_file", edit, recovery::capture, { true })
            assertEquals("succeeded", changed.status)
            assertEquals("val a = 2", file.readText())
            assertTrue((changed.payload as JSONObject).getBoolean("undo_available"))
            assertEquals(1, recovery.entries().size)
            assertNotEquals("succeeded", AssistantDirectProjectTools.applyFile(root, "project_write_file", args("."), { true }, { true }).status)
            assertNotEquals("succeeded", AssistantDirectProjectTools.applyFile(root, "project_write_file", args("../outside"), { true }, { true }).status)
            assertEquals("rejected", AssistantDirectProjectTools.applyFile(root, "project_write_file", args("Main.kt"), { true }, { false }).status)
            assertEquals("val a = 2", file.readText())
        } finally { root.toFile().deleteRecursively() }
    }

    @Test fun multipleFilesAndMcpCallsAllowedButExactRepeatRejected() {
        val budget = AssistantTurnBudget(10, 6, maximum = true)
        val write = AssistantCatalog.find("project_write_file")!!
        assertNull(budget.enter(write, args("A.kt")))
        assertNull(budget.enter(write, args("B.kt")))
        assertNull(budget.enter(write, args("A.kt", "different")))
        assertNotNull(budget.enter(write, args("A.kt")))
        assertTrue(McpAutomationGuard.allows("search_issues", "{}"))
        assertFalse(McpAutomationGuard.allows("delete_repository", "{}"))
        assertFalse(McpAutomationGuard.allows("run_command", "{}"))
        assertFalse(McpAutomationGuard.allows("manage", """{"action":"deleteProject"}"""))
    }
}
