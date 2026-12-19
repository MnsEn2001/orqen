package com.orqen.harness.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectSafetyDefaultsTest {
    @Test fun noPickerNeededForRoutineWorkAndNoAutoApprovalForDeletion() {
        val project = "fixture"
        assertEquals(PermissionDecision.Allow, ProjectSafetyDefaults.decide(PermissionRequest(PermissionCategory.FILE_READ, project)))
        assertEquals(PermissionDecision.Allow, ProjectSafetyDefaults.decide(PermissionRequest(PermissionCategory.FILE_WRITE, project)))
        assertTrue(ProjectSafetyDefaults.decide(PermissionRequest(PermissionCategory.FILE_DELETE, project))
            is PermissionDecision.Ask)
        assertTrue(ProjectSafetyDefaults.decide(PermissionRequest(PermissionCategory.BROWSER_ACTION, project))
            is PermissionDecision.Ask)
        assertTrue(ProjectSafetyDefaults.decide(PermissionRequest(PermissionCategory.TERMINAL_COMMAND,
            project, command = "rm important.txt")) is PermissionDecision.Ask)
        assertTrue(ProjectSafetyDefaults.decide(PermissionRequest(PermissionCategory.TERMINAL_COMMAND,
            project, command = "run-opaque-script")) is PermissionDecision.Ask)
    }
    @org.junit.Test fun selectedLevelsChangeRoutinePromptsButNeverRemoveHardGates() {
        val read = PermissionRequest(PermissionCategory.FILE_READ, "project")
        val edit = PermissionRequest(PermissionCategory.FILE_WRITE, "project")
        val install = PermissionRequest(PermissionCategory.PACKAGE_INSTALL, "project", vettedPrivateInstall = true)
        assertTrue(ProjectSafetyDefaults.decide(read, PermissionMode.CONFIRM_ALL) is PermissionDecision.Ask)
        assertEquals(PermissionDecision.Allow, ProjectSafetyDefaults.decide(read, PermissionMode.CONFIRM_RISKY))
        assertTrue(ProjectSafetyDefaults.decide(edit, PermissionMode.CONFIRM_RISKY) is PermissionDecision.Ask)
        assertEquals(PermissionDecision.Allow, ProjectSafetyDefaults.decide(edit, PermissionMode.FULL_AUTO))
        assertTrue(ProjectSafetyDefaults.decide(install, PermissionMode.FULL_AUTO) is PermissionDecision.Ask)
        assertEquals(PermissionDecision.Allow, ProjectSafetyDefaults.decide(install, PermissionMode.FULL_ACCESS))
        for (mode in PermissionMode.entries) {
            for (category in listOf(PermissionCategory.FILE_DELETE, PermissionCategory.BROWSER_ACTION, PermissionCategory.MCP_TOOL_CALL)) {
                assertTrue(ProjectSafetyDefaults.decide(PermissionRequest(category, "project"), mode) is PermissionDecision.Ask)
            }
        }
    }
}
