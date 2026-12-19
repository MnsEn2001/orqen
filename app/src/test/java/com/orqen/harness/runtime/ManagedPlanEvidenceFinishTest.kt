package com.orqen.harness.runtime

import com.orqen.harness.model.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagedPlanEvidenceFinishTest {
    @get:Rule val temp = TemporaryFolder()
    private val inspection = "ตรวจไฟล์และสถานะล่าสุดของโปรเจกต์"
    private val check = "รัน verify_godot และแก้ข้อผิดพลาดจนผ่าน"
    private val report = "สรุปสิ่งที่ทำและสิ่งที่ยังทดสอบไม่ได้"
    private val caveat = "Headless ผ่าน แต่เครื่องมือฝั่งนี้ยืนยัน gameplay จริง/หน้าจอ Android ไม่ได้"
    private val summary = "ผล Godot Headless ผ่านแล้ว ยังไม่ได้ทดสอบการเล่นหรือภาพบน Android"
    private val proof = "local:" + "1".repeat(64)

    private fun seed(vararg rest: String): ManagedWorkJournal {
        return ManagedWorkJournal(temp.newFolder(), "p", "c", "task", "Test work").apply {
            assertTrue(recordPlan(listOf(inspection) + rest, emptySet()))
            assertTrue(update(1, "start", ""))
            observe("read_file", "project.godot", true, false, "fixture")
            assertTrue(update(1, "done", ""))
            assertTrue(update(2, "start", ""))
        }
    }

    @Test fun exactThaiRunStepIgnoresOnlyOutOfScopeClaimAfterNativePass() {
        val journal = seed(check, report)
        assertTrue(journal.observeGodotSmoke(proof))
        assertTrue(journal.update(2, "blocked", caveat))
        assertTrue(journal.isCompleted(2))
        assertFalse(journal.hasBlocker)
        assertTrue(journal.finishFinalReport(summary))
        assertFalse(journal.hasOutstandingSteps)
    }

    @Test fun providerProseCannotPassWithoutProofAndDeviceRequirementRemains() {
        val missing = seed(check, report)
        assertTrue(missing.update(2, "blocked", caveat))
        assertTrue(missing.hasBlocker)
        assertFalse(missing.finishFinalReport(summary))
        assertTrue(missing.observeGodotSmoke(proof))
        assertTrue(missing.finishVerifiedGodotStep())

        val device = seed("รัน verify_godot และทดสอบการแสดงผลจริงบน Android", report)
        assertFalse(device.observeGodotSmoke(proof))
        assertTrue(device.update(2, "blocked", caveat))
        assertTrue(device.hasOutstandingSteps)
        assertFalse(device.finishFinalReport(summary))
    }

    @Test fun onlyLastPureReportUsesProseInsteadOfFileTools() {
        val other = seed("Summarize results and test Android UI")
        assertFalse(other.finishFinalReport(summary))
        val reportOnly = seed(report)
        assertFalse(reportOnly.finishFinalReport("Done"))
        assertFalse(reportOnly.update(2, "done", ""))
        assertTrue(reportOnly.finishFinalReport("Summary: the requested project files were inspected."))
    }

    @Test fun openingAuditAdvancesOnActualDistinctReadsEvenAfterResume() {
        val saved = temp.newFolder()
        fun load() = ManagedWorkJournal(saved, "p", "c", "task", "Continue monster animation work")
        val title = "ตรวจファイルระบบแสดงมอนสเตอร์ สกิล และ VFX ที่ใช้งานจริง"
        fun read(journal: ManagedWorkJournal, path: String) =
            journal.observe("read_file", path, true, false, "extends Node2D")
        load().apply {
            assertTrue(recordPlan(listOf(title, "ปรับ VFX", check), setOf(3)))
            assertEquals("read", suggestedToolGroup())
            assertTrue(update(1, "start", ""))
            read(this, "scripts/game_world.gd")
            read(this, "scripts/game_world.gd")
            observe("read_file", "scripts/game_monster.gd", true, false,
                JSONObject().put("path", "scripts/game_monster.gd").put("size_bytes", 200000).put("kind", "large").toString())
            observe("read_file", "scripts/game_monster.gd", false, false, "Missing")
            assertFalse(finishObservedOpeningInspection())
        }
        load().apply {
            read(this, "scripts/game_monster.gd")
            assertTrue(finishObservedOpeningInspection())
            assertTrue(isCompleted(1))
            assertFalse(finishObservedOpeningInspection())
            assertTrue(hasOutstandingSteps)
            assertFalse(observeGodotSmoke(proof))
            assertTrue(unfinishedEvidenceDetail().contains("2. ปรับ VFX"))
            assertTrue(update(2, "start", ""))
            assertFalse(update(2, "done", ""))
        }
        assertTrue(load().isCompleted(1))
    }

    @Test fun noAutomaticCompletionForChecksOrCombinedSourceWork() {
        fun tryStep(title: String, checks: Set<Int> = emptySet()) {
            val journal = ManagedWorkJournal(temp.newFolder(), "p", "c", "task", "Test work")
            assertTrue(journal.recordPlan(listOf(title, report), checks))
            assertTrue(journal.update(1, "start", ""))
            journal.observe("read_file", "world.gd", true, false, "extends Node")
            journal.observe("read_file", "monster.gd", true, false, "extends Node2D")
            assertFalse(journal.finishObservedOpeningInspection())
            assertTrue(journal.hasOutstandingSteps)
        }
        tryStep("ตรวจระบบมอนสเตอร์และทดสอบบนมือถือ")
        tryStep("ตรวจและแก้โค้ดมอนสเตอร์")
        tryStep("Inspect source files", setOf(1))
        tryStep("Inspect source code and verify the result")
        tryStep("ตรวจโค้ดโดยกดปุ่มบนเบราว์เซอร์")
    }

    @Test fun managedResumeClosesOmittedAuditThenRunsPendingGodotCheck() = runBlocking {
        val saved = temp.newFolder()
        fun load() = ManagedWorkJournal(saved, "p", "c", "task", "Continue the monster task")
        load().apply {
            assertTrue(recordPlan(listOf("ตรวจระบบมอนสเตอร์ที่ใช้งานจริง", check, report), setOf(2)))
            assertTrue(update(1, "start", ""))
            observe("read_file", "world.gd", true, false, "extends Node")
        }
        val journal = load()
        val root = temp.newFolder().canonicalFile
        root.resolve("project.godot").writeText("[application]\nrun/main_scene=\"res://main.tscn\"\n")
        root.resolve("main.tscn").writeText("[gd_scene format=3]\n")
        root.resolve("monster.gd").writeText("extends Node2D\n")
        val profile = ProviderProfile(ProviderKind.DEEPSEEK)
        val completed = mutableListOf<String>()
        var exchanges = 0
        var checks = 0
        val agent = ManagedDshSession({ _, _, _, request, _, _ ->
            val response = when (exchanges++) {
                0 -> JSONObject().put("tool_calls", JSONArray().put(JSONObject()
                    .put("id", "read").put("function", JSONObject().put("name", "read_file")
                        .put("arguments", """{"path":"monster.gd","start_line":1,"end_line":1}"""))))
                1 -> JSONObject().put("content", "Inspected the monster source.")
                2 -> {
                    assertTrue(request.toString().contains("recorded completion of the opening source inspection"))
                    assertTrue(journal.isCompleted(1))
                    JSONObject().put("content", summary)
                }
                3 -> JSONObject().put("content", summary)
                else -> error("Unexpected exchange")
            }
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", response)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> },
            mayRememberGodot = { true }, trustsGodot = { _, _ -> true })
        agent.run("p", "session", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_ACCESS, "fixture", "Continue monster work", { false }, { _, _ -> "" },
            journal = journal, verifyGodot = {
                checks++
                GodotVerificationResult("Headless passed in fixture.", structureValid = true,
                    runtime = GodotRuntimeEvidence.RUNTIME_TEST_PASSED, localEvidence = "local:" + LocalGodotRunner.snapshot(root))
            }) {
            if (it is RuntimeEvent.AssistantDelta) completed += it.text
        }
        assertEquals(listOf(summary), completed)
        assertEquals(1, checks)
        assertFalse(journal.hasOutstandingSteps)
        assertEquals("extends Node2D\n", root.resolve("monster.gd").readText())
    }

    @Test fun managedSessionUsesTypedResultAndFinishesWithoutUserSteering() = runBlocking {
        val journal = seed(check, report)
        val root = temp.newFolder().canonicalFile
        root.resolve("project.godot").writeText("[application]\nrun/main_scene=\"res://main.tscn\"\n")
        root.resolve("main.tscn").writeText("[gd_scene format=3]\n")
        val profile = ProviderProfile(ProviderKind.DEEPSEEK)
        val messages = mutableListOf<String>()
        var exchanges = 0
        var checks = 0
        fun tool(id: String, name: String, args: Map<String, Any>) = JSONObject().put("tool_calls",
            JSONArray().put(JSONObject().put("id", id).put("function",
                JSONObject().put("name", name).put("arguments", JSONObject(args).toString()))))
        val agent = ManagedDshSession({ _, _, _, _, _, _ ->
            val response = when (exchanges++) {
                0 -> tool("verify", "verify_godot", mapOf("path" to "."))
                1 -> tool("wrong-blocker", "work_step", mapOf("step" to 2, "state" to "blocked", "reason" to caveat))
                2 -> JSONObject().put("content", summary)
                else -> error("Unexpected retry")
            }
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", response)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> },
            mayRememberGodot = { true }, trustsGodot = { _, _ -> true })
        agent.run("p", "session", root.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_ACCESS, "fixture", "Verify and report", { false }, { _, _ -> "" },
            journal = journal, verifyGodot = {
                checks++
                GodotVerificationResult("Verified fixture Headless only.", structureValid = true,
                    runtime = GodotRuntimeEvidence.RUNTIME_TEST_PASSED, localEvidence = "local:" + LocalGodotRunner.snapshot(root))
            }) {
            if (it is RuntimeEvent.AssistantDelta) messages += it.text
        }
        assertEquals(1, checks)
        assertEquals(3, exchanges)
        assertEquals(listOf(summary), messages)
        assertFalse(journal.hasOutstandingSteps)
    }
}
