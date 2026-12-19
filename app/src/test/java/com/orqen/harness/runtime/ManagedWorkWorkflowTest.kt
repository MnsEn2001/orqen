package com.orqen.harness.runtime

import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.RuntimeEvent
import com.orqen.harness.data.MemoryNote
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ManagedWorkWorkflowTest {
    @get:Rule val folder = TemporaryFolder()

    private fun call(id: String, name: String, args: JSONObject) = JSONObject()
        .put("id", id).put("function", JSONObject().put("name", name).put("arguments", args.toString()))

    private fun step(id: String, index: Int, phase: String) =
        call(id, "work_step", JSONObject().put("step", index).put("state", phase))

    private fun reply(vararg calls: JSONObject, text: String = "") = JSONObject().put("choices",
        JSONArray().put(JSONObject().put("message", JSONObject().put("content", text)
            .put("tool_calls", JSONArray(calls.toList())))))

    @Test fun stagesUseOnlyTheirToolsAndOnlyRealRepairReachesMemory() = runBlocking {
        val app = folder.newFolder("app")
        val workspace = folder.newFolder("project")
        val journal = ManagedWorkJournal(app, "project", "chat", "task", "Add a useful display")
        val learnings = mutableListOf<MemoryNote>()
        val provider = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val events = mutableListOf<RuntimeEvent>()
        var turn = 0
        val agent = ManagedDshSession({ _, _, _, _, definitions, _ ->
            val names = (0 until definitions.length()).map {
                definitions.getJSONObject(it).getJSONObject("function").getString("name")
            }.toSet()
            assertFalse(names.contains("delete_file"))
            assertFalse(names.contains("install_runtime_tool"))
            when (turn++) {
                0 -> {
                    assertTrue("write_file" in names)
                    assertFalse("check_syntax" in names)
                    reply(call("plan", "work_plan", JSONObject().put("steps",
                        JSONArray(listOf("Create JS display", "Check JS syntax"))).put("checks", JSONArray(listOf(2)))),
                        step("start1", 1, "start"),
                        call("write", "write_file", JSONObject().put("path", "app.js")
                            .put("content", "const counter = ; // example display")),
                        step("done1", 1, "done"))
                }
                1 -> {
                    assertTrue("check_syntax" in names)
                    assertTrue("edit_file" in names)
                    reply(step("start2", 2, "start"),
                        call("bad", "check_syntax", JSONObject().put("path", "app.js")),
                        step("too-early", 2, "done"),
                        call("repair-group", "request_tool_group", JSONObject().put("group", "edit")))
                }
                2 -> {
                    assertTrue(journal.hasOutstandingSteps)
                    assertTrue(learnings.isEmpty())
                    assertTrue("edit_file" in names)
                    assertTrue("check_syntax" in names)
                    reply(call("repair", "edit_file", JSONObject().put("path", "app.js")
                        .put("old_text", "= ;").put("new_text", "= 1;")))
                }
                3 -> {
                    assertTrue("check_syntax" in names)
                    assertTrue("edit_file" in names)
                    reply(call("good", "check_syntax", JSONObject().put("path", "app.js")), step("done2", 2, "done"))
                }
                else -> reply(text = "Created and syntax-checked app.js. Functional behavior was not tested.")
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        agent.run("project", "session", workspace.toPath(), provider, ManagedDshRoute.from(provider)!!,
            PermissionMode.FULL_AUTO, "fixture", "Add a useful display", { false },
            { _, bytes ->
                if (bytes.decodeToString().contains("= ;")) "Syntax check failed (exit 1).\nSyntaxError: Unexpected token"
                else "Syntax check passed. The source was parsed, not executed."
            }, journal = journal, onVerifiedRepair = { learnings += it }) { events += it }
        assertEquals(5, turn)
        assertEquals(1, learnings.size)
        assertTrue(learnings.single().details.contains("runtime behavior was not tested"))
        assertFalse(journal.hasOutstandingSteps)
        val record = File(app, ".orqen/work/journal").listFiles()!!.single()
        assertTrue(record.isFile)
        val saved = record.readText()
        assertTrue(saved.contains("Unexpected token"))
        assertTrue(saved.contains("Repaired after syntax failure"))
        assertFalse(saved.contains("const counter"))
        assertFalse(File(workspace, ".orqen").exists())
        val reopened = ManagedWorkJournal(app, "project", "chat", "task", "Add a useful display")
        assertTrue(reopened.checklist().startsWith("✓"))
        assertFalse(reopened.resumeHint().contains("Create JS display"))
        assertFalse(ManagedWorkJournal(app, "project", "other-chat", "task", "Another goal").hasPlan)
        assertTrue(events.last() is RuntimeEvent.AssistantDelta)
    }

    @Test fun missingShellDoesNotBlockImportedJsonCopyAndCountSurvivesResume() {
        fun reopen() = ManagedWorkJournal(folder.root, "project", "chat", "import-json", "Import data")
        val journal = reopen()
        assertTrue(journal.recordPlan(listOf("สร้างฐานข้อมูลจาก JSON 2 ชุดของคิท", "ตรวจ syntax"), setOf(2)))
        assertTrue(journal.update(1, "start", ""))
        assertTrue(journal.update(1, "blocked", "No shell to copy imported files"))
        val restored = reopen()
        assertTrue(restored.reopenImportedJsonCopyBlocker())
        restored.observe("copy_file", "data/a.json", true, false, "Destination already matches imported data (SHA-256 ${"a".repeat(64)}).")
        assertFalse(restored.update(1, "done", ""))
        val resumed = reopen()
        resumed.observe("copy_file", "data/a.json", true, false, "Destination already matches imported data (SHA-256 ${"a".repeat(64)}).")
        assertFalse(resumed.update(1, "done", ""))
        resumed.observe("copy_file", "data/b.json", true, false, "Destination already matches imported data (SHA-256 ${"b".repeat(64)}).")
        assertTrue(resumed.update(1, "done", ""))
        assertTrue(resumed.update(2, "start", ""))
        assertFalse(resumed.update(2, "done", ""))
    }

    @Test fun doesNotAcceptAnUntestedCompletionOrOvershareResumeContext() {
        val journal = ManagedWorkJournal(folder.root, "project", "chat", "task", "Private goal phrase")
        assertTrue(journal.recordPlan(listOf("Create source", "Check syntax"), setOf(2)))
        assertFalse(journal.update(2, "start", ""))
        assertTrue(journal.update(1, "start", ""))
        assertFalse(journal.update(1, "done", ""))
        journal.observe("read_file", "app.js", true, false, "")
        assertFalse(journal.update(1, "done", ""))
        journal.observe("edit_file", "app.js", true, true, "Edited")
        assertTrue(journal.update(1, "done", ""))
        assertTrue(journal.update(2, "start", ""))
        journal.observe("read_file", "app.js", true, false, "Private entire source content")
        assertFalse(journal.update(2, "done", ""))
        assertTrue(journal.update(2, "blocked", "No syntax checker"))
        val restored = ManagedWorkJournal(folder.root, "project", "chat", "task", "")
        assertTrue(restored.hasBlocker)
        assertTrue(restored.resumeHint().contains("2. Check syntax"))
        assertFalse(restored.resumeHint().contains("Private goal phrase"))
        assertFalse(restored.resumeHint().contains("Private entire source content"))
        assertTrue(restored.resumeHint().length <= 650)
    }
    @Test fun adaptiveRevisionUpdatesOnlyFutureImplementationAndPersistsTheChecklist() {
        val app = folder.root
        fun reopen() = ManagedWorkJournal(app, "project", "chat", "amend", "Improve website")
        val journal = reopen()
        assertTrue(journal.recordPlan(listOf("Read project", "Create JS display", "Check syntax"), setOf(3)))
        assertTrue(journal.update(1, "start", ""))
        journal.observe("read_file", "app.js", true, false, "Existing source")
        assertTrue(journal.update(1, "done", ""))
        assertFalse(journal.revisePending(1, "Forget evidence", false, "No"))
        assertFalse(journal.revisePending(3, "Skip verification", false, "No"))
        val revision = requireNotNull(ManagedWorkPlan.parseRevision(
            """{"step":2,"title":"Edit existing JS display","reason":"The project already has an entry point"}"""))
        assertTrue(journal.revisePending(revision.index, revision.title, revision.requiresCheck, revision.reason))
        assertTrue(reopen().checklist().startsWith("✓ 1. Read project"))
        assertTrue(reopen().resumeHint().contains("2. Edit existing JS display"))
        assertFalse(reopen().resumeHint().contains("Create JS display"))
        assertTrue(journal.update(2, "start", ""))
        assertFalse(journal.revisePending(2, "Rename again", false, "Too late"))
        assertFalse(journal.update(2, "done", ""))
    }

    @Test fun unfinishedKyzerKotlinVerificationCanUseAndroidBuildWithoutReplayingSources() {
        val app = folder.newFolder()
        val workspace = folder.newFolder()
        val source = workspace.resolve("Engine.kt").apply { writeText("class Engine") }
        val journal = ManagedWorkJournal(app, "game", "chat", "kyzer", "Build the game")
        assertTrue(journal.recordPlan(listOf("เขียน game engine", "ตรวจ syntax ไฟล์ Kotlin ทั้งหมดที่เพิ่ม"), setOf(2)))
        assertTrue(journal.update(1, "start", ""))
        journal.observe("write_file", source.name, true, true, "written")
        assertTrue(journal.update(1, "done", ""))
        assertFalse(journal.needsAndroidBuildForKotlin())
        assertTrue(journal.update(2, "start", ""))
        assertFalse(journal.update(2, "done", ""))
        assertTrue(journal.update(2, "blocked", "check_syntax รองรับแค่ .js/.mjs/.cjs/.py/.json ไม่รองรับ Kotlin และไม่มี build/compile tool ในรอบนี้"))
        val recovered = ManagedWorkJournal(app, "game", "chat", "kyzer", "Build the game")
        assertTrue(recovered.needsAndroidBuildForKotlin())
        assertTrue(recovered.hasBlocker)
        assertFalse(ManagedWorkJournal(app, "other", "chat", "kyzer", "").needsAndroidBuildForKotlin())
        assertTrue(recovered.acceptAndroidBuildEvidence())
        assertFalse(recovered.acceptAndroidBuildEvidence())
        assertFalse(ManagedWorkJournal(app, "game", "chat", "kyzer", "").hasOutstandingSteps)
        assertEquals("class Engine", source.readText())
    }

    @Test fun kyzerGenericSyntaxTitleWithExplicitKotlinBlockerDefersToBuild() {
        val app = folder.newFolder()
        fun blocked(task: String, title: String, reason: String) =
            ManagedWorkJournal(app, "game", "chat", task, "สร้างเกม").apply {
                assertTrue(recordPlan(listOf("สร้างเกม", title), setOf(2)))
                assertTrue(update(1, "start", ""))
                observe("edit_file", "app/src/main/java/GameEngine.kt", true, true, "edited")
                assertTrue(update(1, "done", ""))
                assertTrue(update(2, "start", ""))
                assertTrue(update(2, "blocked", reason))
            }
        val title = "ตรวจ syntax ของไฟล์ที่แก้ และสรุปสิ่งที่ตรวจได้/ยังไม่ได้"
        val kotlinReason = "ตรวจเท่าที่ทำได้จริง: JSON ทั้ง 5 ไฟล์ผ่าน check_syntax และโครงไฟล์ครบ (data/game/ui + MainActivity) — แต่ไม่มี Kotlin compiler/สร้าง APK ในเครื่องมือชุดนี้ จึง"
        blocked("kyzer", title, kotlinReason)
        val recovered = ManagedWorkJournal(app, "game", "chat", "kyzer", "สร้างเกม")
        assertTrue(recovered.deferAndroidBuildIfNeeded())
        assertTrue(recovered.hasOutstandingSteps)
        assertTrue(recovered.acceptAndroidBuildEvidence())
        assertFalse(recovered.hasOutstandingSteps)
        assertFalse(blocked("no-kotlin", title, "No compiler").needsAndroidBuildForKotlin())
        assertFalse(blocked("gameplay", "ตรวจ syntax ของไฟล์ที่แก้ และทดสอบ gameplay", kotlinReason).needsAndroidBuildForKotlin())
    }

    @Test fun savedThaiChecklistWithWrittenFilesAndSpacedUnsupportedParserRoutesToGradle() {
        val app = folder.newFolder()
        fun saved(taskId: String, reason: String): ManagedWorkJournal {
            val started = ManagedWorkJournal(app, "game", "chat", taskId, "ทำต่อ")
            assertTrue(started.recordPlan(listOf("เขียนเกม", "ตรวจสอบ syntax ของไฟล์ที่เขียน"), emptySet()))
            assertTrue(started.update(1, "start", ""))
            started.observe("write_file", "app/src/main/java/MainActivity.kt", true, true, "written")
            assertTrue(started.update(1, "done", ""))
            assertTrue(started.update(2, "start", ""))
            repeat(5) { i ->
                started.observe("check_syntax", "data-$i.json", true, false, "Syntax check passed. The source was parsed, not executed.")
            }
            assertFalse("JSON success is not Kotlin evidence", started.update(2, "done", ""))
            assertTrue(started.update(2, "blocked", reason))
            return ManagedWorkJournal(app, "game", "chat", taskId, "ทำต่อ")
        }
        val reason = "ไฟล์ JSON ทั้ง 5 ผ่านการ parse แล้ว แต่เครื่องมือ check_syntax รองรับเฉพาะ .js/.mjs/.cjs/.py/.json ไม่ รองรับ Kotlin จึงตรวจโค้ด Kotlin ไม่ได้"
        val pending = saved("user-report", reason)
        assertTrue(pending.needsAndroidBuildForKotlin())
        assertTrue(pending.hasOutstandingSteps)
        assertFalse("Compiler errors cannot be relabeled as missing capability",
            saved("real-error", "Unresolved reference in MainActivity.kt; $reason").needsAndroidBuildForKotlin())
        assertTrue(pending.acceptAndroidBuildEvidence())
        assertFalse(pending.hasOutstandingSteps)
    }

    @Test fun actualKotlinToolResultDefersAndroidBuildWithoutModelBlockerText() = runBlocking {
        val app = folder.newFolder()
        val project = folder.newFolder()
        project.resolve("settings.gradle.kts").writeText("""include(":app")""")
        project.resolve("app/build.gradle.kts").apply {
            parentFile!!.mkdirs()
            writeText("""plugins { id("com.android.application") }""")
        }
        project.resolve("app/src/main/AndroidManifest.xml").apply {
            parentFile!!.mkdirs()
            writeText("<manifest />")
        }
        project.resolve("Engine.kt").writeText("class Engine")
        val journal = ManagedWorkJournal(app, "p", "chat", "typed-kotlin", "Implement Engine")
        assertTrue(journal.recordPlan(listOf("Write Engine", "Check syntax of the written files"), setOf(2)))
        assertTrue(journal.update(1, "start", ""))
        journal.observe("write_file", "Engine.kt", true, true, "written")
        assertTrue(journal.update(1, "done", ""))
        assertTrue(journal.update(2, "start", ""))
        val provider = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        var calls = 0
        val events = mutableListOf<RuntimeEvent>()
        val session = ManagedDshSession({ _, _, _, _, _, _ ->
            if (++calls == 1) reply(call("kotlin", "check_syntax", JSONObject().put("path", "Engine.kt")))
            else reply(text = "Done")
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val failure = runCatching {
            session.run("p", "s", project.toPath(), provider, ManagedDshRoute.from(provider)!!,
                PermissionMode.FULL_AUTO, "fixture", "Implement Engine", { false },
                { _, _ -> error("The standalone parser cannot compile Kotlin") }, journal = journal, workflowLane = WorkspaceBuildLane.ANDROID) { events += it }
        }.exceptionOrNull()
        assertEquals("ORQEN_MANAGED_PLAN_INCOMPLETE: Android build verification required.", failure?.message)
        assertTrue(events.filterIsInstance<RuntimeEvent.ToolCompleted>().any {
            it.succeeded == false && it.summary.contains("Gradle")
        })
        assertTrue(journal.hasOutstandingSteps)
        assertTrue(journal.needsAndroidBuildForKotlin())
        assertFalse(events.filterIsInstance<RuntimeEvent.AssistantDelta>().any { it.text.contains("Done") })
    }

    @Test fun anUnfixedJsonParseErrorCannotBeSkippedByKotlinBuild() {
        fun journal(task: String, fix: Boolean): ManagedWorkJournal {
            val j = ManagedWorkJournal(folder.root, "p", "c", task, "Implement Engine")
            j.recordPlan(listOf("Write Engine", "Check syntax of the written files"), setOf(2))
            j.update(1, "start", "")
            j.observe("write_file", "Engine.kt", true, true, "written")
            assertTrue(j.update(1, "done", ""))
            j.update(2, "start", "")
            j.observe("check_syntax", "broken.json", false, false, "Syntax check failed: unexpected token")
            j.observe("check_syntax", if (fix) "broken.json" else "other.json", true, false, "Syntax check passed.")
            j.observe("check_syntax", "Engine.kt", false, false, ManagedSyntaxPlan.KOTLIN_UNAVAILABLE)
            return ManagedWorkJournal(folder.root, "p", "c", task, "")
        }
        assertFalse(journal("unfixed", false).deferAndroidBuildIfNeeded())
        assertTrue(journal("fixed", true).deferAndroidBuildIfNeeded())
    }

    @Test fun cannotSubstituteAnAndroidBuildForGameplayOrACompilerError() {
        listOf("ตรวจ Kotlin syntax และทดสอบหน้าจอ" to "ไม่มี compile tool",
            "ตรวจ Kotlin syntax" to "compile error: Expected parameter",
            "Check TypeScript syntax" to "No compiler available").forEachIndexed { n, scenario ->
            val journal = ManagedWorkJournal(folder.root, "game", "c", "task-$n", "")
            journal.recordPlan(listOf("Create game", scenario.first), setOf(2))
            journal.update(1, "start", "")
            journal.observe("write_file", "Engine.kt", true, true, "written")
            journal.update(1, "done", "")
            journal.update(2, "start", "")
            journal.update(2, "blocked", scenario.second)
            assertFalse(journal.needsAndroidBuildForKotlin())
            assertFalse(journal.acceptAndroidBuildEvidence())
        }
    }

    @Test fun prematureFinalAnswersContinueAfterObservedProgressInSameSession() = runBlocking {
        val journal = ManagedWorkJournal(folder.newFolder(), "project", "chat", "continuation", "Implement display")
        val workspace = folder.newFolder()
        val provider = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val events = mutableListOf<RuntimeEvent>()
        var turn = 0
        val agent = ManagedDshSession({ _, _, _, messages, _, session ->
            assertEquals("session", session)
            when (turn++) {
                0 -> reply(call("plan", "work_plan", JSONObject().put("steps", JSONArray(listOf("Create source", "Create styles", "Check syntax"))).put("checks", JSONArray(listOf(3)))))
                1 -> reply(text = "Done too early")
                2 -> reply(step("start1", 1, "start"), call("file1", "write_file", JSONObject().put("path", "app.js").put("content", "const n = 1;")), step("done1", 1, "done"))
                3 -> reply(text = "Done too early again")
                4 -> reply(step("start2", 2, "start"), call("file2", "write_file", JSONObject().put("path", "style.css").put("content", "body { color: red; }")), step("done2", 2, "done"))
                5 -> reply(text = "Not yet checked")
                6 -> reply(step("start3", 3, "start"), call("check", "check_syntax", JSONObject().put("path", "app.js")), step("done3", 3, "done"))
                else -> reply(text = "Created and syntax checked; no runtime test performed.")
            }
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        agent.run("project", "session", workspace.toPath(), provider, ManagedDshRoute.from(provider)!!,
            PermissionMode.FULL_AUTO, "fixture", "Implement display", { false },
            { _, _ -> "Syntax check passed. The source was parsed, not executed." }, journal = journal) { events += it }
        assertEquals(8, turn)
        assertFalse(journal.hasOutstandingSteps)
        assertEquals("const n = 1;", workspace.resolve("app.js").readText())
        assertEquals(1, events.filterIsInstance<RuntimeEvent.AssistantDelta>().size)
    }

    @Test fun repeatedFinalWithoutEvidenceStopsWithinBudget() = runBlocking {
        val journal = ManagedWorkJournal(folder.newFolder(), "p", "c", "no-progress", "Add feature")
        journal.recordPlan(listOf("Create source", "Check syntax"), setOf(2))
        val provider = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        var calls = 0
        val agent = ManagedDshSession({ _, _, _, _, _, _ -> calls++; reply(text = "Done") },
            { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val failure = runCatching {
            agent.run("p", "session", folder.newFolder().toPath(), provider, ManagedDshRoute.from(provider)!!,
                PermissionMode.FULL_AUTO, "fixture", "Add feature", { false }, { _, _ -> error("not called") }, journal = journal) { }
        }.exceptionOrNull()
        assertTrue(failure?.message.orEmpty().startsWith("ORQEN_MANAGED_PLAN_INCOMPLETE:"))
        assertEquals(4, calls)
        assertTrue(journal.hasOutstandingSteps)
    }

    @Test fun aReadyAndroidPlanAsksBuildManagerOnceInsteadOfMakingModelRetryGradle() = runBlocking {
        val workspace = folder.newFolder("android")
        workspace.resolve("settings.gradle.kts").writeText("include(\":app\")")
        workspace.resolve("app").mkdirs()
        workspace.resolve("app/build.gradle.kts").writeText("plugins { id(\"com.android.application\") }")
        // Embedded Godot assets must not override a deliberately selected Android app.
        workspace.resolve("project.godot").writeText("config_version=5")
        val journal = ManagedWorkJournal(folder.newFolder(), "p", "c", "automatic", "Update Android app")
        check(journal.recordPlan(listOf("Update Kotlin source", "Build APK"), emptySet()))
        check(journal.update(1, "start", ""))
        journal.observe("edit_file", "Main.kt", true, true, "Source saved")
        check(journal.update(1, "done", ""))
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        var calls = 0
        val agent = ManagedDshSession({ _, _, _, _, _, _ ->
            calls++
            reply(text = "The edits are saved; APK build is next.")
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        val events = mutableListOf<RuntimeEvent>()
        val failure = runCatching {
            agent.run("p", "session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Update Android app", { false },
                { _, _ -> error("Local Gradle or parser must not be used") }, journal = journal, workflowLane = WorkspaceBuildLane.ANDROID) { events += it }
        }.exceptionOrNull()
        assertEquals(1, calls)
        assertEquals(ManagedWorkPlan.ANDROID_BUILD_HANDOFF, failure?.message)
        assertTrue(journal.needsAndroidBuildForKotlin())
        assertTrue(events.any { it is RuntimeEvent.RuntimeLog && it.title == ManagedWorkPlan.EVENT_TITLE })
        assertFalse(events.any { it is RuntimeEvent.AssistantDelta })
        // Reattach to the already-blocked plan: no provider retry is needed at all.
        val resumed = runCatching {
            agent.run("p", "resumed-session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
                PermissionMode.FULL_AUTO, "fixture", "Update Android app", { false },
                { _, _ -> error("Must not request local verification") }, journal = journal, workflowLane = WorkspaceBuildLane.ANDROID) { }
        }.exceptionOrNull()
        assertEquals(ManagedWorkPlan.ANDROID_BUILD_HANDOFF, resumed?.message)
        assertEquals(1, calls)
    }

    @Test fun aWebsiteCannotEnterGodotEvenIfTheProviderInventsTheToolCall() = runBlocking {
        val workspace = folder.newFolder("mixed-website")
        workspace.resolve("project.godot").writeText("config_version=5")
        val profile = ProviderProfile(ProviderKind.DEEPSEEK, model = "fixture")
        val events = mutableListOf<RuntimeEvent>()
        var calls = 0
        val agent = ManagedDshSession({ _, _, _, _, definitions, _ ->
            assertFalse((0 until definitions.length()).any {
                definitions.getJSONObject(it).getJSONObject("function").getString("name") == "verify_godot"
            })
            if (calls++ == 0) reply(call("wrong-lane", "verify_godot", JSONObject().put("path", ".")))
            else reply(text = "No game check was run.")
        }, { mode, _ -> PermissionPolicy(mode) }, { _, _, _ -> })
        agent.run("p", "web-session", workspace.toPath(), profile, ManagedDshRoute.from(profile)!!,
            PermissionMode.FULL_ACCESS, "fixture", "Review this Website workspace", { false },
            { _, _ -> error("No syntax check requested") }, workflowLane = WorkspaceBuildLane.WEBSITE,
            verifyGodot = { error("Must not enter the game executor") }) { events += it }
        assertTrue(events.filterIsInstance<RuntimeEvent.ToolCompleted>().any {
            it.toolName == "verify_godot" && it.succeeded == false && it.summary.contains("game workflow")
        })
    }

    @Test fun explicitBuildStepNeedsRealBuildEvidenceAndCannotReplaceUiTesting() {
        fun journal(task: String, last: String): ManagedWorkJournal {
            val j = ManagedWorkJournal(folder.root, "p", "c", task, "Change Android application")
            assertTrue(j.recordPlan(listOf("Create source", last), emptySet()))
            assertTrue(j.update(1, "start", ""))
            j.observe("write_file", "Main.kt", true, true, "written")
            assertTrue(j.update(1, "done", ""))
            assertTrue(j.update(2, "start", ""))
            j.observe("read_file", "Main.kt", true, false, "read")
            assertFalse(j.update(2, "done", ""))
            return j
        }
        val build = journal("compile", "Build APK")
        assertTrue(build.stepRejection(2, "done").contains("verified_android_build_required"))
        assertTrue(build.deferAndroidBuildIfNeeded())
        assertTrue(build.hasOutstandingSteps)
        assertTrue(build.needsAndroidBuildForKotlin())
        assertTrue(build.acceptAndroidBuildEvidence())
        assertFalse(build.hasOutstandingSteps)
        val ui = journal("ui", "Test UI and build APK")
        assertFalse(ui.deferAndroidBuildIfNeeded())
        assertFalse(ui.acceptAndroidBuildEvidence())
        assertTrue(ui.hasOutstandingSteps)
    }

}
