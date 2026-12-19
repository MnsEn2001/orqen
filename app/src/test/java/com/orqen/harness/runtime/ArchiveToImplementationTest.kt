package com.orqen.harness.runtime

import com.orqen.harness.model.*
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchiveToImplementationTest {
    @get:Rule val folder = TemporaryFolder()
    private val name = "Kyzer_Pixel_Complete_Master_Kit.zip"
    private val request = "แตกไฟล์ .ai/$name ไว้ใน .ai\n" +
        "แล้วทำการศึกษา project ที่ผมต้องการจากแผนทั้งหมดในนี้แล้วทำการสร้างเกมที่ผมต้องการนี้ขึ้นมาให้หน่อย"

    private fun inside(file: File, data: Map<String, ByteArray>) {
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((path, bytes) in data) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    @Test fun exactReportedPromptExtractsAndHandsOffForRealPlanReadWriteAndCheck() = runBlocking {
        val base = folder.newFolder("base")
        val workspace = base.resolve("game").apply { mkdir() }
        val imports = base.resolve(".ai").apply { mkdir() }
        val source = imports.resolve(name)
        val plan = "Create a local pixel game data file called game.json with three levels."
        val random = java.util.Random(2749)
        val artwork = ByteArray(71_700).also(random::nextBytes)
        inside(source, mapOf("kit/README.md" to plan.encodeToByteArray(), "kit/assets/art.bin" to artwork))
        assertTrue(source.length() in 71_000L..74_000L)
        val survey = requireNotNull(WorkspaceSurvey.inChat(request, emptyList()))
        assertTrue(survey.continueImplementation)
        val extracted = WorkspaceSurvey.run(workspace.toPath(), survey, projectBase = base.toPath())
        val brief = requireNotNull(WorkspaceSurvey.executionBrief(survey, extracted))
        val dest = requireNotNull(extracted.destination)
        assertEquals(".ai/Kyzer_Pixel_Complete_Master_Kit-extracted", dest)
        assertTrue(extracted.status == WorkspaceSurvey.Status.EXTRACTED)
        assertFalse(brief.contains(WorkspaceSurvey.READ_ONLY_MARKER))
        assertArrayEquals(artwork, base.resolve("$dest/kit/assets/art.bin").readBytes())

        val resultEvents = mutableListOf<RuntimeEvent>()
        var turn = 0
        val provider = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        fun call(id: String, name: String, args: JSONObject) =
            JSONObject().put("id", id).put("function", JSONObject().put("name", name).put("arguments", args.toString()))
        fun step(index: Int, state: String) = call("$index-$state", "work_step", JSONObject().put("step", index).put("state", state))
        fun reply(vararg calls: JSONObject, text: String? = null): JSONObject =
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().apply {
                if (text != null) put("content", text)
                if (calls.isNotEmpty()) put("tool_calls", JSONArray(calls.toList()))
            })))
        val journal = ManagedWorkJournal(folder.newFolder(), "p", "c", "t", brief)
        assertTrue(journal.requiresPlan)
        val runtime = ManagedDshSession({ _, _, _, messages, _, _ ->
            when (turn++) {
                0 -> reply(call("plan", "work_plan",
                    JSONObject().put("steps", JSONArray(listOf("Read kit plan", "Create game data", "Check syntax")))
                        .put("checks", JSONArray(listOf(3)))))
                1 -> reply(step(1, "start"), call("read", "read_file", JSONObject().put("path", "$dest/kit/README.md")), step(1, "done"))
                2 -> {
                    assertTrue(messages.toString().contains(plan))
                    reply(step(2, "start"), call("write", "write_file", JSONObject().put("path", "game.json").put("content", "{\"levels\":[1,2,3]}")), step(2, "done"))
                }
                3 -> reply(step(3, "start"), call("check", "check_syntax", JSONObject().put("path", "game.json")), step(3, "done"))
                else -> reply(text = "Wrote and parsed the game data. Gameplay was not run.")
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> error("No approval should be remembered") })
        runtime.run("p", "s", workspace.toPath(), provider, ManagedDshRoute.from(provider)!!, PermissionMode.FULL_ACCESS,
            "fixture", brief, { false }, { _, bytes ->
                assertEquals(3, JSONObject(bytes.decodeToString()).getJSONArray("levels").length())
                "Syntax check passed. JSON parsed."
            }, journal = journal, projectBase = base.toPath()) { resultEvents += it }
        assertFalse(journal.hasOutstandingSteps)
        assertEquals(3, JSONObject(workspace.resolve("game.json").readText()).getJSONArray("levels").length())
        assertTrue(resultEvents.none { it is RuntimeEvent.ToolRequested })
        assertTrue(resultEvents.last() is RuntimeEvent.AssistantDelta)
        val replay = WorkspaceSurvey.run(workspace.toPath(), survey, projectBase = base.toPath())
        assertTrue(replay.verifiedPriorExtraction)
        assertNotNull(WorkspaceSurvey.executionBrief(survey, replay))
        inside(source, mapOf("README.md" to "Different file.".encodeToByteArray()))
        val changed = WorkspaceSurvey.run(workspace.toPath(), survey, projectBase = base.toPath())
        assertFalse(changed.verifiedPriorExtraction)
        assertNull(WorkspaceSurvey.executionBrief(survey, changed))
        assertEquals(plan, base.resolve("$dest/kit/README.md").readText())
    }

    @Test fun compoundRequestDoesNotChooseDifferentArchiveOrInterpretHowToAsAuthorization() {
        assertNull(WorkspaceSurvey.compoundArchiveRequest("วิธีแตกไฟล์ .ai/$name แล้วสร้างเกม"))
        assertNull(WorkspaceSurvey.compoundArchiveRequest("แตกไฟล์ .ai/$name หรือ .ai/another.zip แล้วสร้างเกม"))
        assertNull(WorkspaceSurvey.compoundArchiveRequest("แตกไฟล์ .ai/../$name แล้วสร้างเกม"))
        val root = folder.newFolder()
        val ai = root.resolve(".ai").apply { mkdir() }
        inside(ai.resolve("other.zip"), mapOf("README.md" to "Other instructions".encodeToByteArray()))
        val parsed = requireNotNull(WorkspaceSurvey.compoundArchiveRequest(request))
        val miss = WorkspaceSurvey.run(root.toPath(), parsed)
        assertEquals(WorkspaceSurvey.Status.NAMED_ZIP_MISSING, miss.status)
        assertNull(WorkspaceSurvey.executionBrief(parsed, miss))
    }

    @Test fun managedTextCannotClaimItIsWaitingForAnApprovalThatDoesNotExist() = runBlocking {
        val workspace = folder.newFolder()
        val provider = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val events = mutableListOf<RuntimeEvent>()
        var calls = 0
        val runtime = ManagedDshSession({ _, _, _, messages, _, _ ->
            val first = calls++ == 0
            if (!first) assertTrue(messages.toString().contains("There is no pending approval"))
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content",
                if (first) "คำขอถูกส่งไปแล้ว รอคุณอนุมัติในแอป" else "ไม่มีคำขออนุมัติค้างอยู่"))))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        runtime.run("p", "s", workspace.toPath(), provider, ManagedDshRoute.from(provider)!!, PermissionMode.FULL_ACCESS,
            "fixture", "Continue work", { false }, { _, _ -> error("Not used") }) { events += it }
        assertEquals(2, calls)
        assertTrue(events.none { it is RuntimeEvent.ToolRequested })
        assertEquals("ไม่มีคำขออนุมัติค้างอยู่", events.filterIsInstance<RuntimeEvent.AssistantDelta>().single().text)
    }
    @Test fun checkpointBackedDeletionRunsWithoutPromptAndStillRestoresExactBytes() = runBlocking {
        val workspace = folder.newFolder()
        val file = workspace.resolve("obsolete.gd").apply { writeText("extends Node\n") }
        val checkpoint = folder.newFolder()
        val backup = checkpoint.resolve("project").apply { mkdir() }.resolve(file.name)
        file.copyTo(backup)
        val before = mapOf(file.name to WorkspaceScan.digest(file))
        val review = LatestRunReview(checkpoint, workspace)
        val provider = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        var turn = 0
        val events = mutableListOf<RuntimeEvent>()
        val runtime = ManagedDshSession({ _, _, _, _, _, _ ->
            val message = JSONObject()
            if (turn++ == 0) {
                val args = JSONObject().put("path", file.name).put("reason", "Obsolete duplicate")
                message.put("tool_calls", JSONArray().put(JSONObject().put("id", "delete").put("function",
                    JSONObject().put("name", "delete_file").put("arguments", args.toString()))))
            } else message.put("content", "Removed the obsolete file with a restore point.")
            JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message)))
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        runtime.run("p", "s", workspace.toPath(), provider, ManagedDshRoute.from(provider)!!, PermissionMode.FULL_ACCESS,
            "fixture", "Delete obsolete file", { false }, { _, _ -> error("Not used") },
            checkpointCanRestore = { review.hasVerifiedPreRunCopy(it.path, it.before, before) }) { events += it }
        assertTrue(events.none { it is RuntimeEvent.ToolRequested })
        assertFalse(file.exists())
        review.finish("c", before, listOf(file.name))
        assertTrue(review.restore("c", file.name))
        assertArrayEquals(backup.readBytes(), file.readBytes())
    }
}
