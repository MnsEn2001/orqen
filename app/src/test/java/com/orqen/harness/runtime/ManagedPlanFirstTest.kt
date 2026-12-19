package com.orqen.harness.runtime

import org.junit.Assert.*
import org.junit.Test

class ManagedPlanFirstTest {
    @Test fun fullWorkflowRequiresVisiblePlanBeforeEveryLocalMutationKind() {
        val gate = ManagedPlanFirst(true)
        for (tool in listOf("write_file", "edit_file", "copy_file", "delete_file", "extract_zip")) {
            assertTrue(gate.beforeTool(tool, planDisplayed = false, hasJournal = true, workingStep = false)!!.contains("work_plan"))
            assertTrue(gate.waitingToAdmitMutation)
        }
    }

    @Test fun aSavedButNotStartedPlanIsInsufficient() {
        val gate = ManagedPlanFirst(true)
        assertTrue(gate.beforeTool("edit_file", true, true, false)!!.contains("work_step"))
        assertTrue(gate.waitingToAdmitMutation)
        assertNull(gate.beforeTool("edit_file", true, true, true))
        assertFalse(gate.waitingToAdmitMutation)
    }

    @Test fun anOpeningInspectionOrFinalReportCannotStandInForAnImplementationStep() {
        val gate = ManagedPlanFirst(true)
        assertTrue(gate.beforeTool("write_file", true, true, true, observationOnlyStep = true)!!.contains("not an edit"))
        assertNull(gate.beforeTool("read_file", true, true, true, observationOnlyStep = true))
        assertTrue(gate.waitingToAdmitMutation)
        assertNull(gate.beforeTool("write_file", true, true, true))
    }

    @Test fun onlyAVisibleFallbackPlanIsRequiredWhenNoDurableJournalIsAvailable() {
        val gate = ManagedPlanFirst(true)
        assertNotNull(gate.beforeTool("write_file", false, false, false))
        assertNull(gate.beforeTool("write_file", true, false, false))
        assertFalse(gate.waitingToAdmitMutation)
    }

    @Test fun focusedReadsAndChecksRemainAvailableAndCannotClearEarlierRejection() {
        val gate = ManagedPlanFirst(true)
        assertNotNull(gate.beforeTool("edit_file", false, true, false))
        for (tool in listOf("list_files", "read_file", "inspect_project", "read_zip", "check_syntax")) {
            assertNull(gate.beforeTool(tool, false, true, false))
            assertTrue(gate.waitingToAdmitMutation)
        }
        gate.userChangedPlan()
        assertFalse(gate.waitingToAdmitMutation)
    }
}
