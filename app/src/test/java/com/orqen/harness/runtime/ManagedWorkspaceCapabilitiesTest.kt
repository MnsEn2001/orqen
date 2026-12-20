package com.orqen.harness.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManagedWorkspaceCapabilitiesTest {
    @Test fun restrictedSurveyNeverAdvertisesMutationsOrInstall() {
        val caps = ManagedWorkspaceCapabilities(setOf("read_file", "search_code", "move_path", "install_runtime_tool"),
            readOnly = true, fileOnly = true)
        assertEquals("workspace survey", caps.lane)
        assertEquals(listOf("read_file", "search_code"), caps.enabled)
        assertTrue(caps.instructions().contains("missing capability"))
    }

    @Test fun scopedLaneUsesExactToolIdsNotAnImplicitPermissionGrant() {
        val caps = ManagedWorkspaceCapabilities(setOf("move_path", "write_file", "arbitrary_tool_or_private_alias"),
            readOnly = false, fileOnly = true)
        assertEquals("scoped workspace files", caps.lane)
        assertTrue(caps.note().contains("live project permissions"))
        assertFalse(caps.note().contains("arbitrary_tool_or_private_alias"))
        assertTrue(caps.instructions().contains("written script"))
        assertTrue(caps.instructions().contains("destination exists"))
    }
    @Test fun projectMcpStatusUsesActualSchemasAndDoesNotLeakServerMetadata() {
        val names = setOf("read_file", "project_mcp_list", "mcp_call_tool")
        assertTrue(ManagedWorkspaceCapabilities(names, false, false).note().contains("Project MCP is available"))
        assertTrue(ManagedWorkspaceCapabilities(setOf("read_file"), false, false).note().contains("Project MCP is not enabled"))
        assertFalse(ManagedWorkspaceCapabilities(names, true, true).enabled.contains("mcp_call_tool"))
    }
}
