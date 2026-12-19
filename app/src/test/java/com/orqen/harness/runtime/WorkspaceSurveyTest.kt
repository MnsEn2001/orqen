package com.orqen.harness.runtime

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkspaceSurveyTest {
    @get:Rule val temp = TemporaryFolder()
    private val original = "แตกไฟล์ ใน .ai แล้วทำการสำรวจทั้งหมดและวางแผนสร้างเกมให้ฉันหน่อย"
    private fun zip(file: File, entries: Map<String, String>) {
        ZipOutputStream(file.outputStream()).use { out ->
            entries.forEach { (key, value) -> out.putNextEntry(ZipEntry(key)); out.write(value.toByteArray()); out.closeEntry() }
        }
    }

    @Test fun cancelledExtractionCleansItsStageWithoutFollowingLinks() {
        val workspace = temp.newFolder("workspace")
        val realProject = temp.newFolder("other-project")
        val important = File(realProject, "important.txt").apply { writeText("keep me") }
        val sources = File(workspace, ".ai").apply { mkdir() }
        zip(File(sources, "fixture.zip"), mapOf("notes.txt" to "fixture"))

        val cancelled = runCatching {
            WorkspaceSurvey.run(
                workspace.toPath(), WorkspaceSurvey.Request("Extract archive", unpack = true),
                checkActive = {
                    val stage = workspace.listFiles()?.singleOrNull { it.name.startsWith(".orqen-zip-") }
                    if (stage != null) {
                        java.nio.file.Files.createSymbolicLink(File(stage, "foreign").toPath(), realProject.toPath())
                        error("cancel fixture")
                    }
                },
            )
        }.exceptionOrNull()
        assertEquals("cancel fixture", cancelled?.message)
        assertEquals("keep me", important.readText())
        assertFalse(workspace.listFiles().orEmpty().any { it.name.startsWith(".orqen-zip-") })
        assertFalse(File(workspace, "fixture-extracted").exists())
    }

    @Test fun reportedThaiRequestAndClarificationLeaveChatOnlyRouting() {
        assertTrue(WorkspaceSurvey.request(original)!!.unpack)
        val followUp = "มันเป็นโฟลเดอร์ที่อยู่ใน project เราไงในโฟลเดอร์นั้นน่ะจะมีไฟล์ zip อยู่อ่ะ"
        assertTrue(WorkspaceSurvey.request(followUp, original)!!.unpack)
        assertNull(WorkspaceSurvey.request(followUp))
        assertNull(WorkspaceSurvey.request("แตกไฟล์ใน .ai แล้วลบโปรเจกต์"))
        assertNull(WorkspaceSurvey.request("ต้องแตกไฟล์ใน .ai ยังไง"))
        assertFalse(WorkspaceSurvey.request("ช่วยสำรวจโปรเจกต์ให้หน่อย")!!.unpack)
    }

    @Test fun actualThaiConversationKeepsTheExactArchiveNameAndThePlanningGoal() {
        val folderExplanation = "มันเป็นโฟลเดอร์ที่อยู่ใน project เราไงในโฟลเดอร์นั้นน่ะจะมีไฟล์ zip อยู่อ่ะ"
        val zipName = "Kyzer_Pixel_Game_Project_Kit _1_.zip"
        val path = ".ai/$zipName"
        val clarification = "$path\n\nไฟล์นี้"
        val history = listOf(
            WorkspaceSurvey.Turn(true, original), WorkspaceSurvey.Turn(false, "ยังเปิด/แตกไฟล์ไม่ได้ตอนนี้"),
            WorkspaceSurvey.Turn(true, folderExplanation), WorkspaceSurvey.Turn(false, "บอกชื่อไฟล์ zip"),
        )
        val selected = WorkspaceSurvey.inChat(clarification, history)!!
        assertEquals(zipName, selected.archiveName)
        assertTrue(selected.wantsPlan)
        assertNull(WorkspaceSurvey.inChat(clarification, emptyList()))
        val inProgress = history + WorkspaceSurvey.Turn(true, clarification) +
            WorkspaceSurvey.Turn(false, "ยังแตกไฟล์ไม่ได้ ให้คุณรัน unzip -l $path")
        assertEquals(zipName, WorkspaceSurvey.inChat("โอเคทีนี้แตกไฟล์ให้ฉันได้ยัง", inProgress)?.archiveName)
        val direct = "ช่วยทำการแตกไฟล์ให้ผมหน่อยครับไฟล์จะอยู่ในโฟลเดอร์นี้นะ $path"
        assertEquals(zipName, WorkspaceSurvey.inChat(direct, emptyList())?.archiveName)
        assertFalse(WorkspaceSurvey.inChat(direct, emptyList())!!.wantsPlan)
        val settled = history + WorkspaceSurvey.Turn(true, clarification) +
            WorkspaceSurvey.Turn(false, "แตก ZIP ลง assets-extracted แล้ว")
        assertNull(WorkspaceSurvey.inChat(clarification, settled))
        assertNull(WorkspaceSurvey.inChat("พรุ่งนี้ฝนจะตกไหม", inProgress))
        assertNull(WorkspaceSurvey.inChat("unzip -l $path", inProgress))
        assertNull(WorkspaceSurvey.inChat("ไม่ต้องแตกไฟล์ .ai/$zipName", inProgress))
        assertNull(WorkspaceSurvey.inChat(clarification, inProgress + WorkspaceSurvey.Turn(true, "ขออธิบาย Git")))
    }

    @Test fun exactSpacedNameIsExtractedAndMissingNamedZipNeverFallsBackToAnother() {
        val workspace = temp.newFolder()
        val folder = File(workspace, ".ai").apply { mkdir() }
        val name = "Kyzer_Pixel_Game_Project_Kit _1_.zip"
        zip(File(folder, "unrelated.zip"), mapOf("wrong.png" to "other"))
        val request = WorkspaceSurvey.request("ช่วยทำการแตกไฟล์ให้ผมหน่อยครับไฟล์จะอยู่ในโฟลเดอร์นี้นะ .ai/$name")!!
        val missing = WorkspaceSurvey.run(workspace.toPath(), request)
        assertEquals(WorkspaceSurvey.Status.NAMED_ZIP_MISSING, missing.status)
        assertEquals(name, missing.requestedArchive)
        assertFalse(File(workspace, "unrelated-extracted").exists())
        zip(File(folder, name), mapOf("assets/title.json" to "{}"))
        val result = WorkspaceSurvey.run(workspace.toPath(), request)
        assertEquals(WorkspaceSurvey.Status.EXTRACTED, result.status)
        assertTrue(File(workspace, "Kyzer_Pixel_Game_Project_Kit _1_-extracted/assets/title.json").isFile)
        assertFalse(File(workspace, "unrelated-extracted").exists())
        assertEquals(WorkspaceSurvey.Status.DESTINATION_EXISTS, WorkspaceSurvey.run(workspace.toPath(), request).status)
    }

    @Test fun exactChatRequestExtractsIntoAiAndSurveysFreshLocalFilesWithoutGit() {
        val workspace = temp.newFolder()
        val ai = File(workspace, ".ai").apply { mkdir() }
        val name = "Kyzer_Pixel_Game_Project_Kit _1_.zip"
        val text = "แตกไฟล์ .ai/$name ไว้ใน .ai แล้วทำการสำรวจโฟลเดอร์ทั้งหมดและวางแผนสร้างเกมให้ฉันหน่อย"
        val request = WorkspaceSurvey.inChat(text, emptyList())!!
        assertTrue(request.unpack)
        assertEquals(name, request.archiveName)
        assertNull(request.directory)
        assertTrue(request.extractIntoAi)
        assertTrue(request.wantsPlan)
        File(workspace, "unrelated.md").writeText("not part of kit")
        zip(File(ai, name), mapOf("kit/project.godot" to "config_version=5"))
        val one = WorkspaceSurvey.run(workspace.toPath(), request)
        val dest = ".ai/Kyzer_Pixel_Game_Project_Kit _1_-extracted"
        assertEquals(WorkspaceSurvey.Status.EXTRACTED, one.status)
        assertEquals(dest, one.destination)
        assertEquals(listOf("$dest/kit/project.godot"), one.engineHints)
        assertEquals(1, one.count)
        File(workspace, "$dest/kit/new manual upload.txt").writeText("updated on device")
        val two = WorkspaceSurvey.run(workspace.toPath(), request)
        assertEquals(WorkspaceSurvey.Status.DESTINATION_EXISTS, two.status)
        assertEquals(dest, two.inspectedDirectory)
        assertTrue(two.sample.contains("$dest/kit/new manual upload.txt"))
        assertFalse(File(workspace, ".git").exists())
    }

    @Test fun manuallyExtractedPathScansOnlyTheRealFolderAndBuildsEngineEvidence() {
        val base = temp.newFolder()
        val selected = File(base, "nested-game").apply { mkdirs() }
        File(selected, "unrelated.md").writeText("ignore")
        val path = ".ai/extracted/Kyzer_Pixel_Game_Project_Kit"
        val assets = File(base, path).apply { mkdirs() }
        File(assets, "project.godot").writeText("stub")
        File(assets, "hero.png").writeText("fixture")
        val turn = "$path\n\nโอเคผมแตกไฟล์ให้ละอ่ะในเมื่อคุณทำไม่ได้ผมก็ทำให้ละอ่ะ"
        val request = WorkspaceSurvey.inChat(turn, emptyList())!!
        assertFalse(request.unpack)
        assertTrue(request.wantsPlan)
        assertEquals(path, request.directory)
        val observed = WorkspaceSurvey.run(selected.toPath(), request, projectBase = base.toPath())
        assertEquals(WorkspaceSurvey.Status.SURVEYED, observed.status)
        assertEquals(2, observed.count)
        assertEquals(listOf("$path/project.godot"), observed.engineHints)
        assertFalse(observed.sample.any { it.contains("unrelated") })
        val missing = WorkspaceSurvey.run(selected.toPath(), request.copy(directory = ".ai/extracted/missing"), projectBase = base.toPath())
        assertEquals(WorkspaceSurvey.Status.FOLDER_NOT_FOUND, missing.status)
        assertNull(WorkspaceSurvey.fromFiles(".git", directory = true))
        assertNull(WorkspaceSurvey.fromFiles("../escape.zip", directory = false))
    }

    @Test fun explicitRetryReusesOnlyOwnerNamedPathAndFileMenuNeedsNoProvider() {
        val path = ".ai/Kyzer_Pixel_Game_Project_Kit _1_.zip"
        val namedByOwner = WorkspaceSurvey.Turn(true, "เอ้าตอนนี้มันก็อยู่ในนั้นแล้วอ่ะโฟลเดอร์นี้ $path")
        val irrelevantReply = WorkspaceSurvey.Turn(false, "ฉันทำไม่ได้ในข้อความนี้")
        val retry = WorkspaceSurvey.inChat("โอเคแตกไฟล์ให้ผมได้ยัง", listOf(namedByOwner, irrelevantReply))!!
        assertEquals(path.substringAfterLast('/'), retry.archiveName)
        assertNull(WorkspaceSurvey.inChat("โอเคแตกไฟล์ให้ผมได้ยัง", listOf(
            WorkspaceSurvey.Turn(false, "ลองแตก $path"), WorkspaceSurvey.Turn(true, "ไม่ต้องแตก"),
        )))
        val workspace = temp.newFolder()
        val folder = File(workspace, "game art").apply { mkdir() }
        zip(File(folder, "bundle a.zip"), mapOf("title.json" to "{}"))
        val result = WorkspaceSurvey.run(workspace.toPath(), WorkspaceSurvey.fromFiles("game art/bundle a.zip", false)!!)
        assertEquals(WorkspaceSurvey.Status.EXTRACTED, result.status)
        assertTrue(File(workspace, "bundle a-extracted/title.json").exists())
    }

    @Test fun directInspectionAndFollowUpDoNotReturnToTextOnlyAfterUserNamesTheFolder() {
        val path = ".ai/extracted/Kyzer_Pixel_Game_Project_Kit"
        val exact = WorkspaceSurvey.inChat("ช่วยตรวจไฟล์ให้หน่อยใน `$path` แล้วสรุปแผน", emptyList())!!
        assertEquals(path, exact.directory)
        assertTrue(exact.wantsPlan)
        val history = listOf(
            WorkspaceSurvey.Turn(true, "สำรวจของจริงแล้ววางแผนสร้างเกม"),
            WorkspaceSurvey.Turn(false, "ผมยังตรวจไฟล์ไม่ได้"),
            WorkspaceSurvey.Turn(true, "$path\nโอเคผมแตกไฟล์ให้ละอ่ะ"),
            WorkspaceSurvey.Turn(false, "เซสชันนี้ไม่มีเครื่องมืออ่านดิสก์"),
        )
        val retry = WorkspaceSurvey.inChat("โอเคช่วยตรวจไฟล์ให้หน่อย", history)!!
        assertEquals(path, retry.directory)
        assertTrue(retry.wantsPlan)
        assertFalse(retry.unpack)
        assertNull(WorkspaceSurvey.inChat("สำรวจทั้งโปรเจกต์", history)!!.directory)
        assertNull(WorkspaceSurvey.inChat("ช่วยตรวจไฟล์แล้วลบ", history))
        assertTrue(WorkspaceSurvey.useLocalPlan("ยังตรวจไฟล์ให้ไม่ได้ครับ — เซสชันนี้ไม่มีเครื่องมืออ่านดิสก์"))
        assertFalse(WorkspaceSurvey.useLocalPlan("พบ project.godot ควรเริ่มจากฉากเดียวและทดสอบการชน"))
    }

    @Test fun extractsOnlyLocalAssetsWithoutOverwritingAndScansCurrentWorkspace() {
        val workspace = temp.newFolder()
        val folder = File(workspace, ".ai").apply { mkdir() }
        File(workspace, "newest.ts").writeText("// not pushed")
        zip(File(folder, "assets.zip"), mapOf("scene/hero.png" to "image", "scene/title.json" to "{}", ".env" to "private", "demo.sh" to "not runnable"))
        val request = WorkspaceSurvey.request(original)!!
        val result = WorkspaceSurvey.run(workspace.toPath(), request)
        assertEquals(WorkspaceSurvey.Status.EXTRACTED, result.status)
        assertEquals("assets-extracted", result.destination)
        assertTrue(result.sample.contains("newest.ts"))
        assertTrue(result.sample.contains("assets-extracted/scene/hero.png"))
        assertFalse(File(workspace, "assets-extracted/.env").exists())
        assertFalse(File(workspace, "assets-extracted/demo.sh").exists())
        assertFalse(File(workspace, ".git").exists())
        File(workspace, "assets-extracted/scene/title.json").writeText("new local work")
        assertEquals(WorkspaceSurvey.Status.DESTINATION_EXISTS, WorkspaceSurvey.run(workspace.toPath(), request).status)
        assertEquals("new local work", File(workspace, "assets-extracted/scene/title.json").readText())
    }

    @Test fun refusesTraversalAndAsksWhenSeveralArchivesExist() {
        val workspace = temp.newFolder()
        val folder = File(workspace, ".ai").apply { mkdir() }
        zip(File(folder, "good.zip"), mapOf("hero.png" to "image"))
        zip(File(folder, "bad.zip"), mapOf("looks-safe.json" to "{}", "../escape.txt" to "blocked"))
        assertEquals(WorkspaceSurvey.Status.CHOOSE_ZIP, WorkspaceSurvey.run(workspace.toPath(), WorkspaceSurvey.request(original)!!).status)
        val named = WorkspaceSurvey.request("แตกไฟล์ .ai/bad.zip แล้วสำรวจ")!!
        assertEquals(WorkspaceSurvey.Status.ZIP_REJECTED, WorkspaceSurvey.run(workspace.toPath(), named).status)
        assertFalse(File(workspace, "bad-extracted").exists())
        assertFalse(File(workspace, "escape.txt").exists())
        assertTrue(workspace.list().orEmpty().none { it.startsWith(".orqen-zip-") })
    }
}
