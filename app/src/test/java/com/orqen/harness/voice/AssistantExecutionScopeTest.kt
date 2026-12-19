package com.orqen.harness.voice

import com.orqen.harness.runtime.SCOPED_FILE_TOOLS
import java.io.File
import java.nio.file.Files
import java.time.ZonedDateTime
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AssistantExecutionScopeTest {
    @get:Rule val temp = TemporaryFolder()
    private val owner = VoiceChatOwner("project-one", "chat-one")
    private val boundary = AssistantExecutionScope(AssistantScope.PROJECT_ASSISTANT, "session", owner, "provider", null)

    @Test fun fullPermissionCannotAddGlobalToolsOrDispatchToAnotherOwner() {
        val schema = AssistantCatalog.schema(VoiceAgentAccess.FULL, boundary).toString()
        listOf("settings_update", "calendar_draft_event", "device_get_status", "project_list\"", "mcp_configure",
            "skills_install", "project_resume_task").forEach { assertFalse("Unexpected $it", schema.contains(it)) }
        assertTrue(schema.contains("project_start_task"))
        assertTrue(schema.contains("project_search_code"))
        assertFalse(boundary.authorizes("settings_update", JSONObject()))
        assertFalse(boundary.authorizes("project_read_source", JSONObject().put("project_id", "project-two")))
        assertFalse(boundary.authorizes("project_start_task", JSONObject().put("project_id", owner.projectId).put("chat_id", "other")))
        assertFalse(boundary.authorizes("project_watch_task", JSONObject().put("project_id", 1)))
        assertTrue(boundary.authorizes("project_start_task", JSONObject().put("project_id", owner.projectId).put("chat_id", owner.chatId)))
    }

    @Test fun strictRuntimeDoesNotExposeArbitraryExecutionOrOtherBridges() {
        val tools = SCOPED_FILE_TOOLS
        assertTrue(tools.containsAll(listOf("read_file", "edit_file", "search_code", "check_syntax")))
        assertTrue(tools.intersect(setOf("Bash", "shell", "verify_godot", "browser_open", "mcp_call", "terminal_exec", "execute_skill", "build_apk", "install_runtime_tool")).isEmpty())
    }

    @Test fun workspaceBindingRejectsEscapesIncludingRedirectedSubfolders() {
        val parent = temp.newFolder()
        val owned = File(parent, owner.projectId).apply { mkdir() }
        val actual = File(owned, "src").apply { mkdir() }
        val other = temp.newFolder()
        Files.createSymbolicLink(File(owned, "redirect").toPath(), other.toPath())
        assertEquals(actual.toPath(), AssistantWorkspaceBinding.capture(parent, owner.projectId, "src")?.root)
        assertNull(AssistantWorkspaceBinding.capture(parent, owner.projectId, "redirect"))
        assertNull(AssistantWorkspaceBinding.capture(parent, owner.projectId, "../outside"))
        assertNull(AssistantWorkspaceBinding.capture(parent, "../escape", ""))
    }

    @Test fun globalCalendarDraftRequiresExplicitOffsetsAndUserReview() {
        val now = ZonedDateTime.parse("2026-12-16T08:15:00+07:00[Asia/Bangkok]")
        assertEquals("Asia/Bangkok", DeviceCapabilityTools.dateTime(now).getString("timezone"))
        val args = JSONObject().put("title", "นัดทดสอบ").put("start", "2026-12-16T09:00:00+07:00")
            .put("end", "2026-12-16T10:30:00+07:00")
        val valid = requireNotNull(DeviceCapabilityTools.draft(args))
        assertEquals(90 * 60_000L, valid.endMillis - valid.startMillis)
        assertNull(DeviceCapabilityTools.draft(args.put("start", "2026-12-16T09:00:00")))
        assertTrue(AssistantCatalog.needsApproval(VoiceAgentAccess.FULL,
            requireNotNull(AssistantCatalog.find("calendar_draft_event")).risk))
    }

    @Test fun adaptiveEnvelopeGrowsButRemainsBounded() {
        val short = AssistantExecutionBudget.choose(45, 0, 32000, true)
        val long = AssistantExecutionBudget.choose(1800, 12, 500000, true)
        assertTrue(short.exchanges < long.exchanges)
        assertTrue(long.processedTokenCeiling <= 260000L)
        assertEquals(1, AssistantExecutionBudget.choose(1800, 12, 500000, false).exchanges)
    }
}
