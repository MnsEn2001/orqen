package com.orqen.harness.cloud

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class FilesPushModeTest {
    @get:Rule val temp = TemporaryFolder()
    @Test fun pushOnlyNeverObservesOrStartsBuild() {
        assertFalse(FilesPushMode.PUSH_ONLY.observesBuild(true))
        assertFalse(FilesPushMode.PUSH_AND_BUILD.observesBuild(false))
        assertTrue(FilesPushMode.PUSH_AND_BUILD.observesBuild(true))
    }

    @Test fun buildNeedsMatchingVerifiedAndroidPushWorkflow() {
        val workflow = WorkflowTriggerInfo(".github/workflows/android-build.yml", true, true, listOf("main"))
        assertTrue(eligibleFilesPushBuild(true, "main", "main", workflow))
        assertFalse(eligibleFilesPushBuild(false, "main", "main", workflow))
        assertFalse(eligibleFilesPushBuild(true, "feature", "main", workflow))
        assertFalse(eligibleFilesPushBuild(true, "main", "main", workflow.copy(hasPushTrigger = false)))
        assertFalse(eligibleFilesPushBuild(true, "main", "main", workflow.copy(inspectionSucceeded = false)))
    }
    @Test fun exactInspectionDoesNotSubstituteAnotherWorkflow() {
        val root = temp.newFolder()
        val workflows = root.resolve(".github/workflows").apply { mkdirs() }
        val custom = workflows.resolve("custom.yml").apply { writeText("on: workflow_dispatch\n") }
        workflows.resolve("android-build.yml").writeText("on: push\n")
        assertTrue(WorkflowTriggerInspector.inspect(root).hasPushTrigger)
        val exact = WorkflowTriggerInspector.inspectExact(root, ".github/workflows/${custom.name}")
        assertTrue(exact.hasManualDispatch)
        assertFalse(exact.hasPushTrigger)
    }

    @Test fun discoveryAndExactInspectionSkipSymlinkedOrOversizeFiles() {
        val root = temp.newFolder()
        val available = temp.newFile().apply { writeText("on: push\n") }
        val workflows = root.resolve(".github/workflows").apply { mkdirs() }
        Files.createSymbolicLink(workflows.resolve("android-build.yml").toPath(), available.toPath())
        workflows.resolve("gradle-build.yml").writeText("on: push\n" + "#".repeat(262_145))
        assertNull(WorkflowTriggerInspector.findExistingAutoBuildWorkflow(root))
        assertFalse(WorkflowTriggerInspector.inspectExact(root, ".github/workflows/android-build.yml").inspectionSucceeded)
        assertFalse(WorkflowTriggerInspector.inspectExact(root, ".github/workflows/gradle-build.yml").inspectionSucceeded)
    }
}
