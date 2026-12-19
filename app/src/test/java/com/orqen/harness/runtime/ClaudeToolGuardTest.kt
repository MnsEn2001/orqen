package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ClaudeToolGuardTest {
    @get:Rule val dir = TemporaryFolder()

    @Test fun guardedSessionCannotDelegateOrWriteOutsideItsProject() {
        val workspace = dir.newFolder()
        assertEquals(PermissionCategory.FILE_WRITE, ClaudeToolGuard.category("Edit", null, listOf("/workspace/demo/Main.kt"), "/workspace/demo", workspace))
        assertNull(ClaudeToolGuard.category("Edit", null, listOf("/workspace/demo/../managed"), "/workspace/demo", workspace))
        assertNull(ClaudeToolGuard.category("Write", null, listOf(".claude/settings.json"), "/workspace/demo", workspace))
        assertNull(ClaudeToolGuard.category("Edit", null, listOf("/root/.claude/settings.json"), "/workspace/demo", workspace))
        assertNull(ClaudeToolGuard.category("Agent", null, emptyList(), "/workspace/demo", workspace))
    }

    @Test fun shellHookDeniesWhenNoSessionChannelExists() {
        val command = ProcessBuilder("/bin/sh", "-c", ClaudeToolGuard.hookScript)
            .apply { environment().remove("ORQEN_PERMISSION_SESSION") }.start()
        assertEquals(2, command.waitFor())
        assertFalse(command.inputStream.bufferedReader().readText().contains("allow"))
    }

    @Test fun blankingANonEmptyFileRequiresDestructiveActionApproval() {
        val workspace = dir.newFolder()
        java.io.File(workspace, "Main.kt").writeText("val important = true")
        assertEquals(PermissionCategory.FILE_DELETE, ClaudeToolGuard.category(
            "Write", null, listOf("/workspace/demo/Main.kt"), "/workspace/demo", workspace, " ",
        ))
        assertEquals(PermissionCategory.FILE_WRITE, ClaudeToolGuard.category(
            "Write", null, listOf("new.txt"), "/workspace/demo", workspace, "",
        ))
    }

    @Test fun rememberedFileEditIsLimitedToItsTargetAndNeverApprovesDestructiveActions() {
        val workspace = dir.newFolder().canonicalFile
        java.io.File(workspace, "One.kt").writeText("val example = true")
        java.io.File(workspace, "Two.kt").writeText("val example = false")
        val first = requireNotNull(ClaudeToolGuard.rememberedWriteScope("Edit", listOf("/workspace/demo/One.kt"), "/workspace/demo", workspace))
        val second = requireNotNull(ClaudeToolGuard.rememberedWriteScope("Edit", listOf("Two.kt"), "/workspace/demo", workspace))
        assertNotEquals(first, second)
        assertNull(ClaudeToolGuard.rememberedWriteScope("Bash", listOf("One.kt"), "/workspace/demo", workspace))
        val remembered = RememberedApproval("p", PermissionCategory.FILE_WRITE, first)
        val policy = PermissionPolicy(PermissionMode.CONFIRM_RISKY, listOf(remembered))
        assertEquals(PermissionDecision.Allow, policy.decide(PermissionRequest(PermissionCategory.FILE_WRITE, "p", first)))
        assertTrue(policy.decide(PermissionRequest(PermissionCategory.FILE_WRITE, "p", second)) is PermissionDecision.Ask)
        assertTrue(policy.decide(PermissionRequest(PermissionCategory.FILE_WRITE, "another-project", first)) is PermissionDecision.Ask)
        assertEquals(PermissionCategory.FILE_DELETE, ClaudeToolGuard.category(
            "Edit", null, listOf("One.kt"), "/workspace/demo", workspace, replaces = "val example", replacement = "",
        ))
        assertEquals(PermissionCategory.FILE_DELETE, ClaudeToolGuard.category(
            "Write", null, listOf("One.kt"), "/workspace/demo", workspace, writeContent = "// overwritten",
        ))
        assertEquals(PermissionDecision.Ask(PermissionReason.MODE_FILE_DELETE),
            PermissionPolicy(PermissionMode.FULL_ACCESS, listOf(remembered))
                .decide(PermissionRequest(PermissionCategory.FILE_DELETE, "p", first)))
    }

    @Test fun targetedSourceReadsAndEditsDoNotOpenCredentialOrSymlinkPaths() {
        val workspace = dir.newFolder()
        val outside = dir.newFile()
        val source = java.io.File(workspace, "Main.kt").apply { writeText("val sample = true") }
        java.nio.file.Files.createSymbolicLink(java.io.File(workspace, "untrusted").toPath(), outside.toPath())
        fun category(tool: String, vararg paths: String) =
            ClaudeToolGuard.category(tool, null, paths.toList(), "/workspace/demo", workspace)
        assertEquals(PermissionCategory.FILE_READ, category("Read", source.name))
        assertEquals(PermissionCategory.FILE_READ, category("Grep", source.name))
        assertEquals(PermissionCategory.FILE_WRITE, category("Edit", source.name))
        assertNull(category("Read", ".env.local"))
        assertNull(category("Read", "src/GitHub-Credentials.json"))
        assertNull(category("Write", "jwt.key"))
        assertNull(category("Read", "untrusted"))
        assertNull(category("Grep", "."))
        assertNull(category("Read"))
        assertNull(ClaudeToolGuard.category("Bash", "ls untrusted", emptyList(), "/workspace/demo", workspace))
    }

    @Test fun settingsBindManagedGateRatherThanSkippingPermissions() {
        val settings = ClaudeToolGuard.settings("/opt/orqen/permission-hook.sh")
        assertTrue(settings.getBoolean("allowManagedHooksOnly"))
        assertTrue(settings.getJSONObject("hooks").has("PreToolUse"))
        assertFalse(settings.getJSONObject("hooks").has("PermissionRequest"))
        assertFalse(settings.getJSONObject("permissions").has("allow"))
        assertEquals("default", settings.getJSONObject("permissions").getString("defaultMode"))
    }
}
