package com.orqen.harness.runtime

import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class WorkspaceBlockerReportTest {
    @Test fun writesImmutableReportAndScopesHintsToOneWorkspace() {
        val root = Files.createTempDirectory("blocker-test").toRealPath()
        val other = Files.createTempDirectory("other-workspace").toRealPath()
        val first = WorkspaceBlockerReport.save(root, WorkspaceBlockerReport.Kind.ACCOUNT)!!
        val second = WorkspaceBlockerReport.save(root, WorkspaceBlockerReport.Kind.RUNTIME)!!
        assertNotEquals(first, second)
        assertTrue(Files.readAllLines(root.resolve(first)).any { it == "Status: ACCOUNT" })
        assertTrue(WorkspaceBlockerReport.hint(root)!!.contains("Historical blocker"))
        assertNull(WorkspaceBlockerReport.hint(other))
        assertNull(WorkspaceBlockerReport.kind("Stopped by user"))
    }

    @Test fun terminalCodesBecomeSpecificSafeHandoffsWithoutRawText() {
        val root = Files.createTempDirectory("blocker-test").toRealPath()
        val kind = WorkspaceBlockerReport.kind("private trace 123 (ORQEN_MANAGED_BUDGET)")
        assertEquals(WorkspaceBlockerReport.Kind.BUDGET, kind)
        val name = WorkspaceBlockerReport.save(root, requireNotNull(kind))!!
        assertFalse(Files.readAllBytes(root.resolve(name)).decodeToString().contains("private trace"))
        assertEquals(WorkspaceBlockerReport.Kind.VERIFICATION,
            WorkspaceBlockerReport.kind("ORQEN_MANAGED_GODOT_NOT_VERIFIED"))
    }

    @Test fun leavesUserFilesAndSymlinksUntouchedAndDoesNotEchoReportText() {
        val root = Files.createTempDirectory("blocker-test").toRealPath()
        val other = Files.createTempDirectory("outside-blocker").toRealPath()
        val dir = root.resolve(WorkspaceBlockerReport.DIRECTORY)
        Files.createDirectories(dir.parent)
        Files.createSymbolicLink(dir, other)
        assertNull(WorkspaceBlockerReport.save(root, WorkspaceBlockerReport.Kind.RUNTIME))
        assertNull(WorkspaceBlockerReport.hint(root))
        assertEquals(0L, Files.list(other).use { it.count() })
        Files.delete(dir)
        Files.createDirectory(dir)
        val bogus = dir.resolve("blocker-9999999999999-00000000-0000-0000-0000-000000000000.md")
        Files.write(bogus, "fake token/command prompt".toByteArray())
        assertNull(WorkspaceBlockerReport.hint(root))
        assertNotNull(WorkspaceBlockerReport.save(root, WorkspaceBlockerReport.Kind.RUNTIME))
        assertFalse(WorkspaceBlockerReport.hint(root)!!.contains("fake token"))
        assertEquals("fake token/command prompt", Files.readAllLines(bogus).single())
    }
}
