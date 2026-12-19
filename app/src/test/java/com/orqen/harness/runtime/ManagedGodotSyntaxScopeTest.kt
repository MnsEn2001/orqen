package com.orqen.harness.runtime

import com.orqen.harness.data.CentralMemoryPolicy
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ManagedGodotSyntaxScopeTest {
    @get:Rule val temp = TemporaryFolder()
    private val title = "ปรับกล้อง การเดิน และการเข้าตีให้เหมาะกับแผนที่ใหญ่ขึ้น"
    private val proof = "local:" + "a".repeat(64)
    private val script = "game/scripts/battle.gd"

    private class Fixture(val workspace: File, val root: File, val data: File) {
        fun open() = ManagedWorkJournal(data, "p", "c", "t", "ขยายแผนที่")
        fun scope() = ManagedGodotSyntaxScope(workspace.toPath(), root.toPath())
    }

    private fun fixture(): Fixture {
        val workspace = temp.newFolder().canonicalFile
        val root = workspace.resolve("game").apply { mkdir() }
        root.resolve("project.godot").writeText("fixture")
        workspace.resolve(script).apply { parentFile.mkdirs(); writeText("extends Node") }
        return Fixture(workspace, root, temp.newFolder())
    }

    @Test fun legacyFourthStepDoesNotTreatUnsupportedGodotCheckAsParseFailure() {
        val f = fixture()
        val journal = f.open()
        assertTrue(journal.recordPlan(listOf("Inspect A", "Inspect B", "Inspect C", title, "ตรวจสอบโปรเจกต์ Godot"), setOf(4)))
        for (i in 1..3) {
            assertTrue(journal.update(i, "start", ""))
            journal.observe("read_file", script, true, false, "read")
            assertTrue(journal.update(i, "done", ""))
        }
        assertTrue(journal.update(4, "start", ""))
        journal.observe("edit_file", script, true, true, "edited")
        assertTrue(journal.update(4, "blocked", "Syntax not verified: battle.gd"))
        val file = f.data.walkTopDown().first { it.isFile && it.extension == "json" }
        val saved = JSONObject(file.readText())
        saved.getJSONArray("steps").getJSONObject(3).apply {
            remove("godotSyntaxRoot")
            remove("otherSyntaxWork")
            put("unresolvedSyntaxChecks", JSONArray(listOf(CentralMemoryPolicy.hash(script))))
        }
        file.writeText(saved.toString())

        val resumed = f.open()
        resumed.bindGodotSyntaxScope(f.scope())
        assertTrue(resumed.needsCurrentGodotSmoke())
        assertFalse(resumed.finishVerifiedGodotStep())
        assertTrue(resumed.observeGodotSmoke(proof))
        assertTrue(resumed.finishVerifiedGodotStep())
        assertTrue(f.open().checklist().contains("✓ 4. $title"))
        assertTrue(resumed.needsCurrentGodotSmoke()) // Step 5 still needs valid evidence.
    }

    @Test fun reportRequiresFreshHeadlessRatherThanUnsupportedCheckOrToolCompletion() {
        val f = fixture()
        val journal = f.open()
        journal.bindGodotSyntaxScope(f.scope())
        assertTrue(journal.recordPlan(listOf(title, "Read notes"), setOf(1)))
        assertTrue(journal.update(1, "start", ""))
        journal.observe("edit_file", script, true, true, "edited")
        journal.observe("check_syntax", script, false, false, ManagedSyntaxPlan.GODOT_UNAVAILABLE)
        assertTrue(journal.stepRejection(1, "done").contains("verified_godot_headless_required"))
        assertFalse(journal.observeGodotSmoke("completed"))
        assertTrue(journal.observeGodotSmoke(proof))
        journal.observe("edit_file", script, true, true, "edited again")
        assertFalse(journal.finishVerifiedGodotStep())
        assertTrue(journal.observeGodotSmoke(proof))
        journal.invalidateGodotSmoke()
        assertFalse(journal.finishVerifiedGodotStep())
    }

    @Test fun neverSubstituteGodotForPythonSyntaxOrGameplayOrSiblingProject() {
        val f = fixture()
        fun start(label: String, id: String) = ManagedWorkJournal(f.data, "p", "c", id, "ขยายแผนที่").apply {
            bindGodotSyntaxScope(f.scope())
            assertTrue(recordPlan(listOf(label, "Read notes"), setOf(1)))
            assertTrue(update(1, "start", ""))
        }
        val mixed = start(title, "mixed")
        mixed.observe("edit_file", script, true, true, "edited")
        mixed.observe("edit_file", "script.py", true, true, "edited")
        mixed.observe("check_syntax", "script.py", false, false, "Syntax check failed: SyntaxError")
        assertTrue(mixed.observeGodotSmoke(proof))
        assertFalse(mixed.update(1, "done", ""))
        mixed.observe("check_syntax", "script.py", true, false, "Syntax check passed.")
        assertTrue(mixed.update(1, "done", ""))

        val pythonFirst = start(title, "mixed-syntax-first")
        pythonFirst.observe("edit_file", script, true, true, "edited")
        pythonFirst.observe("check_syntax", "script.py", true, false, "Syntax check passed.")
        assertFalse(pythonFirst.update(1, "done", ""))
        assertTrue(pythonFirst.observeGodotSmoke(proof))
        assertTrue(pythonFirst.update(1, "done", ""))

        for ((name, path) in listOf("ทดสอบ gameplay Godot" to script, title to "other/battle.gd", title to "game/sub/battle.gd")) {
            f.root.resolve("sub").apply { mkdirs() }.resolve("project.godot").writeText("nested Godot")
            val journal = start(name, path)
            journal.observe("edit_file", path, true, true, "edited")
            assertFalse(journal.observeGodotSmoke(proof))
        }
    }

    @Test fun blockedVerifierOnlyStepResumesFromActualHeadlessInsteadOfWaitingForGenericParser() {
        val f = fixture()
        val verify = "รัน verify_godot เพื่อยืนยันว่าโปรเจกต์ยังสมบูรณ์"
        val journal = f.open()
        assertTrue(journal.recordPlan(listOf("Inspect monster data", verify, "Summarize the results"), setOf(2)))
        assertTrue(journal.update(1, "start", ""))
        journal.observe("read_file", script, true, false, "read")
        assertTrue(journal.update(1, "done", ""))
        assertTrue(journal.update(2, "start", ""))
        // A previous runtime or incidental edit can latch the generic syntax-work flag.
        journal.observe("edit_file", "WORKLOG.md", true, true, "edited")
        assertTrue(journal.update(2, "blocked", "Step requires syntax_check_passed"))
        val resumed = f.open()
        resumed.bindGodotSyntaxScope(f.scope())
        assertTrue(resumed.needsCurrentGodotSmoke())
        assertFalse(resumed.observeGodotSmoke("Completed successfully"))
        assertFalse(resumed.finishVerifiedGodotStep())
        assertTrue(resumed.observeGodotSmoke(proof))
        assertFalse(resumed.stepRejection(2, "done").contains("syntax_check_passed"))
        assertTrue(resumed.finishVerifiedGodotStep())
        assertTrue(resumed.hasOutstandingSteps)
        assertTrue(f.open().checklist().contains("✓ 2. $verify"))
    }

    @Test fun explicitVerifierDoesNotWaiveOtherRealParserFailuresOrGameplay() {
        val f = fixture()
        val journal = f.open()
        journal.bindGodotSyntaxScope(f.scope())
        assertTrue(journal.recordPlan(listOf("Run verify_godot", "Summarize the results"), setOf(1)))
        assertTrue(journal.update(1, "start", ""))
        journal.observe("check_syntax", "script.py", false, false, "Syntax check failed: SyntaxError")
        assertTrue(journal.observeGodotSmoke(proof))
        assertFalse(journal.finishVerifiedGodotStep())
        assertTrue(journal.stepRejection(1, "done").contains("unresolved_syntax_checks"))
        val gameplay = ManagedWorkJournal(f.data, "p", "c", "other", "Test actual gameplay")
        gameplay.bindGodotSyntaxScope(f.scope())
        assertTrue(gameplay.recordPlan(listOf("Run verify_godot and test gameplay", "Summarize the results"), setOf(1)))
        assertTrue(gameplay.update(1, "start", ""))
        assertFalse(gameplay.observeGodotSmoke(proof))
    }

    @Test fun combinedVerificationAndNamedReportStepWaitsForBothWritesAndCurrentProof() {
        val f = fixture()
        fun newProof(): String = "local:" + "b".repeat(64)
        val journal = f.open()
        journal.bindGodotSyntaxScope(f.scope())
        assertTrue(journal.recordPlan(listOf("รัน verify_godot แล้วอัปเดต WORKLOG/ROADMAP ตามหลักฐานจริง", "Summarize the results"), setOf(1)))
        assertTrue(journal.update(1, "start", ""))
        assertTrue(journal.observeGodotSmoke(proof))
        assertFalse(journal.finishVerifiedGodotStep())
        val rejection = journal.stepRejection(1, "done")
        assertTrue(rejection.contains("update_report_worklog.md"))
        assertTrue(rejection.contains("update_report_roadmap.md"))
        journal.observe("edit_file", "WORKLOG.md", true, true, "edited")
        val resumed = f.open()
        resumed.bindGodotSyntaxScope(f.scope())
        resumed.observe("write_file", "ROADMAP.md", true, false, "no change")
        assertTrue(resumed.stepRejection(1, "done").contains("update_report_roadmap.md"))
        resumed.observe("edit_file", "ROADMAP.md", true, true, "edited")
        assertFalse(resumed.finishVerifiedGodotStep())
        assertTrue(resumed.observeGodotSmoke(newProof()))
        assertTrue(resumed.finishVerifiedGodotStep())
    }
}
