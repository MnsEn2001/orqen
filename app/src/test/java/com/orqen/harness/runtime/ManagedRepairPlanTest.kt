package com.orqen.harness.runtime

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ManagedRepairPlanTest {
    private fun proposal() = JSONObject().put("diagnose", "Read the parser error around app.js.")
        .put("fix", "Correct the incomplete expression in app.js.")
        .put("verify", "Run check_syntax again on app.js.").toString()

    @Test fun realFailureRequiresASeparatePlanBeforeMutationOrRetry() {
        val repair = ManagedRepairPlan(true)
        assertTrue(repair.failed("check_syntax", "src/app.js", "Syntax check failed at line 3"))
        assertEquals("waiting", JSONObject(repair.snapshot()!!).getString("status"))
        assertNotNull(repair.beforeTool("edit_file", "src/app.js"))
        assertNotNull(repair.beforeTool("check_syntax", "./src/app.js"))
        assertNull(repair.beforeTool("read_file", "src/app.js"))
        assertNull(repair.propose(proposal()))
        assertNull(repair.beforeTool("edit_file"))
        assertTrue(repair.success("edit_file", "src/app.js", true))
        assertEquals("verifying", JSONObject(repair.snapshot()!!).getString("status"))
        assertFalse(repair.success("check_syntax", "src/unrelated.js", false))
        assertTrue(repair.unresolved)
        assertTrue(repair.success("check_syntax", "src/app.js", false))
        val final = JSONObject(repair.snapshot()!!)
        assertEquals("resolved", final.getString("status"))
        assertEquals("done", final.getJSONArray("steps").getJSONObject(2).getString("state"))
    }

    @Test fun repeatFailureNeedsNewPlanWithoutInventingAnotherIssue() {
        val repair = ManagedRepairPlan(true)
        assertTrue(repair.failed("verify_godot", "game/project.godot", "Script load failed"))
        val first = JSONObject(repair.snapshot()!!).getString("id")
        assertNull(repair.propose(proposal()))
        assertTrue(repair.failed("verify_godot", "game/project.godot", "Script still fails"))
        assertEquals(first, JSONObject(repair.snapshot()!!).getString("id"))
        assertNotNull(repair.beforeTool("write_file"))
        assertTrue(repair.guidance().contains("Script still fails"))
    }

    @Test fun restoresThePendingGateWithoutDiscardingThePrimaryPlan() {
        var checkpoint = ""
        val original = ManagedRepairPlan(true, persist = { checkpoint = it; true })
        assertTrue(original.failed("edit_file", "app.js", "Old text is no longer present"))
        val resumed = ManagedRepairPlan(true, checkpoint)
        assertTrue(resumed.unresolved)
        assertNotNull(resumed.beforeTool("copy_file"))
        assertNull(resumed.propose(proposal()))
        assertTrue(resumed.success("edit_file", "app.js", true))
        assertFalse(resumed.unresolved)
        assertTrue(resumed.snapshot().orEmpty().contains("not a build or runtime test"))
    }

    @Test fun notEveryReadErrorIsARepairAndDiskFailureCannotApproveAPlan() {
        val repair = ManagedRepairPlan(true, persist = { false })
        assertFalse(repair.failed("read_file", "missing.txt", "Not found"))
        assertNull(repair.snapshot())
        assertTrue(repair.failed("edit_file", "app.js", "The old line changed"))
        assertNotNull(repair.propose(proposal()))
        assertNotNull(repair.beforeTool("write_file"))
        assertFalse(ManagedRepairPlan(false).failed("write_file", "test", "No access"))
    }

    @Test fun legacySqlRecoveryRechecksOnlyOnceAndKeepsItsEvidenceGate() {
        var saved = ""
        val old = ManagedRepairPlan(true) { saved = it; true }
        val path = "packages/database/migrations/0002_catalog.sql"
        val formerMessage = "No verified recovery copy for this workspace file. The original is unchanged."
        assertTrue(old.failed("edit_file", path, formerMessage))
        val nonSqlSaved = JSONObject(saved).put("target", "docs/README.md").toString()
        assertFalse(ManagedRepairPlan(true, nonSqlSaved).reopenLegacySqlRecovery())
        val restored = ManagedRepairPlan(true, saved) { saved = it; true }
        assertTrue(restored.reopenLegacySqlRecovery())
        assertTrue(restored.unresolved)
        assertNull(restored.beforeTool("edit_file", path))
        assertFalse(restored.success("edit_file", "other.sql", false))
        assertTrue(restored.unresolved)
        assertTrue(restored.block())
        val retry = ManagedRepairPlan(true, saved)
        assertFalse(retry.reopenLegacySqlRecovery())
        assertTrue(retry.unresolved)
        assertTrue(restored.propose(proposal()) == null)
        assertTrue(restored.success("edit_file", path, true))
        assertFalse(restored.unresolved)
    }

    @Test fun blocksUnverifiedFinishAndAllowsResumingAfterARunStops() {
        var checkpoint = ""
        val repair = ManagedRepairPlan(true, persist = { checkpoint = it; true })
        assertTrue(repair.failed("check_syntax", "app.js", "Syntax check failed"))
        assertNotNull(repair.propose("""{"diagnose":"x","fix":"x","verify":"x"}"""))
        assertTrue(repair.block())
        assertEquals("blocked", JSONObject(repair.snapshot()!!).getString("status"))
        assertFalse(repair.success("check_syntax", "app.js", false))
        val resumed = ManagedRepairPlan(true, checkpoint)
        assertNull(resumed.propose(proposal()))
        assertTrue(resumed.success("check_syntax", "app.js", false))
    }
}
