package com.orqen.harness.ui

import android.app.Application
import android.os.Looper
import com.orqen.harness.data.AppPreferences
import com.orqen.harness.model.ChatMessage
import com.orqen.harness.model.ProjectChatMode
import com.orqen.harness.runtime.AgentRunHost
import com.orqen.harness.runtime.LatestRunReview
import com.orqen.harness.runtime.WorkspaceScan
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = com.orqen.harness.OrqenApplication::class)
class ProjectChatActionsTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun waitFor(predicate: () -> Boolean) {
        repeat(800) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(10)
        }
        assertTrue(predicate())
    }

    private fun localZip(projectId: String, fileName: String = "fixture.zip"): File {
        val root = File(app.filesDir, "workspaces/$projectId").apply { mkdirs() }
        val folder = File(root, ".ai").apply { mkdirs() }
        java.util.zip.ZipOutputStream(File(folder, fileName).outputStream()).use {
            it.putNextEntry(java.util.zip.ZipEntry("sprite.png"))
            it.write(byteArrayOf(1, 2, 3))
            it.closeEntry()
        }
        return root
    }

    @Test fun existingChatModeDoesNotBlockLocalToolsOrDuplicateTheMessage() {
        val vm = MainViewModel(app)
        vm.createProject("Old mode chat")
        val project = vm.state.value.activeProject!!
        val chat = vm.state.value.activeChatId!!
        val root = localZip(project.id)
        val prefs = AppPreferences(app)
        prefs.saveProjectChats(project.id, prefs.loadProjectChats(project.id).map {
            if (it.id == chat) it.copy(mode = ProjectChatMode.CHAT) else it
        })
        val restored = MainViewModel(app)
        restored.openProject(project)
        val request = "แตกไฟล์ .ai/fixture.zip"
        assertTrue(restored.sendPrompt(request, null))
        waitFor { File(root, "fixture-extracted/sprite.png").isFile }
        assertEquals(1, restored.state.value.messages.count { it.fromUser && it.text == request })
    }

    @Test fun editedZipRequestReusesItsOriginalBubbleAndKeepsOldAnswer() {
        val initial = MainViewModel(app)
        initial.createProject("Direct revision")
        val project = initial.state.value.activeProject!!
        val chat = initial.state.value.activeChatId!!
        val root = localZip(project.id)
        val oldUser = ChatMessage(id = "old-user", fromUser = true, text = "ขอคำแนะนำ")
        val oldAnswer = ChatMessage(id = "old-ai", fromUser = false, text = "คำตอบก่อนแก้")
        AppPreferences(app).saveMessages(project.id, chat, listOf(oldUser, oldAnswer))
        val vm = MainViewModel(app)
        vm.openProject(project)
        val revision = "แตกไฟล์ .ai/fixture.zip"
        assertTrue(vm.reviseProjectMessage(oldUser.id, revision))
        waitFor { File(root, "fixture-extracted/sprite.png").isFile }
        val messages = vm.state.value.messages
        assertEquals(listOf(oldUser.id), messages.filter { it.fromUser }.map { it.id })
        assertEquals(revision, messages.first { it.id == oldUser.id }.text)
        assertTrue(messages.first { it.id == oldAnswer.id }.superseded)
    }

    @Test fun newGameCategoryCreatesPlayableWebFilesAndPersistsAsGameNotAndroid() {
        val vm = MainViewModel(app)
        vm.createGameProject("Playable arena", godot = false)
        waitFor { vm.state.value.activeProject?.name == "Playable arena" && vm.state.value.websiteProjectDetected }
        val project = vm.state.value.activeProject!!
        val root = File(app.filesDir, "workspaces/${project.id}")
        assertEquals(com.orqen.harness.model.ProjectType.GAME, project.type)
        assertEquals("index.html", com.orqen.harness.browser.DevServerManager.findStaticEntryHtml(root))
        assertFalse(vm.state.value.androidProjectDetected)
        assertEquals(project.type, AppPreferences(app).loadProjects().single { it.id == project.id }.type)
    }

    @Test fun apkGameCreationKeepsOneWebEntryAndProducesAnAndroidBuildPlan() {
        val vm = MainViewModel(app)
        vm.createGameProject("Web and Android arena", com.orqen.harness.model.GameProjectFormat.APK)
        waitFor { vm.state.value.activeProject?.name == "Web and Android arena" &&
            vm.state.value.androidProjectDetected && vm.state.value.websiteProjectDetected }
        val project = vm.state.value.activeProject!!
        val root = File(app.filesDir, "workspaces/${project.id}")
        val plan = com.orqen.harness.cloud.AndroidWorkflowTemplate.detect(root)!!
        assertEquals(com.orqen.harness.model.ProjectType.GAME, project.type)
        assertEquals(project.gameApkApplicationId, plan.applicationId)
        assertFalse(project.gameApkApplicationId.isNullOrBlank())
        assertEquals(":app:assembleDebug", plan.buildTask)
        assertEquals(com.orqen.harness.runtime.GameProjectProfile.ANDROID_WEB,
            com.orqen.harness.runtime.GameProjectMarkers.detect(root))
        assertEquals("game/index.html", com.orqen.harness.runtime.GameProjectMarkers.browserEntry(root))
        assertEquals(project.gameApkApplicationId, AppPreferences(app).loadProjects()
            .single { it.id == project.id }.gameApkApplicationId)
    }

    @Test fun quotedApprovalDoesNotStartANewWorkOrderAfterReopening() {
        val vm = MainViewModel(app)
        vm.createProject("Project chat")
        val project = vm.state.value.activeProject!!
        val chat = vm.state.value.activeChatId!!
        AppPreferences(app).saveMessages(project.id, chat, listOf(
            ChatMessage(fromUser = true, text = "คำว่า «ทำตามนี้เลย» หมายถึงอะไร"),
            ChatMessage(fromUser = false, text = "หมายถึงเริ่มทำตามที่คุยกัน"),
        ))
        val restored = MainViewModel(app)
        restored.openProject(project)
        assertEquals(chat, restored.state.value.activeChatId)
        assertFalse(restored.state.value.isRunning)
        assertNull(AgentRunHost.currentRun())
        restored.sendPrompt("ทำตามนี้เลย", null)
        assertFalse(restored.state.value.isRunning)
        assertNotNull(restored.state.value.toastMessage)
    }

    // Isolate the process-scoped host for this test; Robolectric otherwise reuses its
    // static bridges while providing a new Application and filesDir for the next test.
    @Config(instrumentedPackages = ["com.orqen.harness.direct_session_fixture"])
    @Test fun exactReadAndPlanRequestGoesThroughToolsAndReadsRealProjectFile() {
        val server = java.net.ServerSocket(0, 4, java.net.InetAddress.getByName("127.0.0.1"))
        server.soTimeout = 12_000
        val bodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val requested = "โอเคช่วยวางแผนอ่านทุกไฟล์ให้หน่อยแล้ววางแผนสร้างเกมให้ฉันหน่อย"
        val proof = "GDD says the character is a blue fox."
        val plan = "แผน: ใช้จิ้งจอกสีน้ำเงินตาม GDD"
        kotlin.concurrent.thread(isDaemon = true) {
            runCatching {
                repeat(2) { index ->
                    server.accept().use { socket ->
                        val input = java.io.DataInputStream(socket.getInputStream().buffered())
                        val headers = generateSequence { input.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                        val length = headers.first { it.startsWith("Content-Length:", true) }.substringAfter(':').trim().toInt()
                        bodies += ByteArray(length).also(input::readFully).toString(Charsets.UTF_8)
                        val message = if (index == 0) org.json.JSONObject().put("tool_calls", org.json.JSONArray().put(
                            org.json.JSONObject().put("id", "read-kit").put("type", "function").put("function",
                                org.json.JSONObject().put("name", "read_file").put("arguments",
                                    org.json.JSONObject().put("path", ".ai/kit/README.md").toString()))))
                        else org.json.JSONObject().put("content", plan)
                        val bytes = org.json.JSONObject().put("choices", org.json.JSONArray().put(
                            org.json.JSONObject().put("message", message))).toString().toByteArray()
                        socket.getOutputStream().apply {
                            write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            write(bytes)
                            flush()
                        }
                    }
                }
            }
        }
        var active: MainViewModel? = null
        try {
            val prefs = AppPreferences(app)
            val kind = com.orqen.harness.model.AgentKind.DEEPSEEK_HARNESS
            prefs.agentKind = kind.stableId
            prefs.saveProvider(com.orqen.harness.model.ProviderProfile(com.orqen.harness.model.ProviderKind.CUSTOM,
                "http://127.0.0.1:${server.localPort}", "fixture-model", dshApi = "openai-completions"), kind)
            val testVm = MainViewModel(app)
            active = testVm
            testVm.createProject("Tool first")
            val project = testVm.state.value.activeProject!!
            val readme = File(app.filesDir, "workspaces/${project.id}/.ai/kit/README.md")
                .apply { parentFile!!.mkdirs(); writeText(proof) }
            assertTrue(testVm.sendPrompt(requested, null))
            waitFor { bodies.size == 2 }
            assertTrue(org.json.JSONObject(bodies[0]).has("tools"))
            assertTrue("Tool response was: " + org.json.JSONObject(bodies[1]).optJSONArray("messages")?.let {
                a -> (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optString("role") == "tool" }.joinToString()
            } + "\nLast: " + bodies[1].takeLast(2400), bodies[1].contains(proof))
            waitFor { testVm.state.value.messages.any { !it.fromUser && it.text.contains(plan) } }
            assertEquals(proof, readme.readText())
            assertFalse(File(readme.parentFile, "project.godot").exists())
        } finally {
            active?.let { if (it.state.value.isRunning) it.stopTask() }
            server.close()
            waitFor { !AgentRunHost.isRunning }
        }
    }

    @Config(instrumentedPackages = ["com.orqen.harness.resume_with_instruction_fixture"])
    @Test fun sendingNewInstructionResumesExactBlockedBuildTaskWithoutDuplicatingOriginalMessage() {
        val server = java.net.ServerSocket(0, 4, java.net.InetAddress.getByName("127.0.0.1"))
        server.soTimeout = 12_000
        val bodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        val original = "Implement the original inventory feature"
        val addon = "เพิ่มปุ่มค้นหาด้วย"
        kotlin.concurrent.thread(isDaemon = true) {
            runCatching {
                server.accept().use { socket ->
                    val input = java.io.DataInputStream(socket.getInputStream().buffered())
                    val headers = generateSequence { input.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                    val length = headers.first { it.startsWith("Content-Length:", true) }.substringAfter(':').trim().toInt()
                    bodies += ByteArray(length).also(input::readFully).toString(Charsets.UTF_8)
                    val body = """{"choices":[{"message":{"content":"Received the combined request"}}]}""".toByteArray()
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(body)
                        flush()
                    }
                }
            }
        }
        var active: MainViewModel? = null
        try {
            val prefs = AppPreferences(app)
            val kind = com.orqen.harness.model.AgentKind.DEEPSEEK_HARNESS
            prefs.agentKind = kind.stableId
            prefs.saveProvider(com.orqen.harness.model.ProviderProfile(com.orqen.harness.model.ProviderKind.CUSTOM,
                "http://127.0.0.1:${server.localPort}", "fixture-model", dshApi = "openai-completions"), kind)
            val initial = MainViewModel(app)
            initial.createProject("Resume plus instruction")
            val project = initial.state.value.activeProject!!
            val chat = initial.state.value.activeChatId!!
            prefs.saveMessages(project.id, chat, listOf(ChatMessage(fromUser = true, text = original)))
            val store = com.orqen.harness.data.TaskCheckpointStore.forApp(app.filesDir)
            val task = com.orqen.harness.data.TaskCheckpoint(
                taskId = "blocked-work", projectId = project.id, chatId = chat, providerId = kind.name,
                model = "fixture-model", originalPrompt = original, phase = com.orqen.harness.data.TaskPhase.BLOCKED,
                workflowRunId = 919L, attempts = 1, retryCount = 2, startedAtMillis = 1200L,
                completedSteps = listOf("Kept the existing inventory files"),
            )
            store.save(task)
            val cloud = com.orqen.harness.cloud.CloudBuildStore.create(app)
            cloud.savePendingCompletion(com.orqen.harness.cloud.PendingCloudCompletion(
                projectId = project.id, chatId = chat, messageId = "old-build",
                taskId = task.taskId, summaryText = "Earlier unverified draft",
                buildStatus = com.orqen.harness.cloud.CloudBuildStatus.BLOCKED,
            ))
            val vm = MainViewModel(app)
            active = vm
            vm.openProject(project)
            waitFor { vm.state.value.interruptedTaskAvailable }
            assertTrue(bodies.isEmpty())
            assertTrue(vm.sendPrompt(addon, null))
            waitFor { bodies.isNotEmpty() }
            assertTrue(bodies.single().contains(original))
            assertTrue(bodies.single().contains(addon))
            assertTrue(bodies.single().contains("Kept the existing inventory files"))
            assertEquals(listOf(original, addon), vm.state.value.messages.filter { it.fromUser }.map { it.text })
            val resumed = store.load(task.taskId)!!
            assertEquals(task.startedAtMillis, resumed.startedAtMillis)
            assertEquals(1, store.loadAll().count { it.chatId == chat })
            assertTrue(resumed.resumeAddenda.single().contains(addon))
            assertNull(resumed.workflowRunId)
            assertNull(cloud.loadPendingCompletion(project.id, chat))
        } finally {
            active?.let { if (it.state.value.isRunning) it.stopTask() }
            server.close()
            waitFor { !AgentRunHost.isRunning }
        }
    }

    @Test fun openingAnInterruptedPlanDoesNotResubmitIt() {
        val vm = MainViewModel(app)
        vm.createProject("Interrupted")
        val project = vm.state.value.activeProject!!
        val chat = vm.state.value.activeChatId!!
        val store = com.orqen.harness.data.TaskCheckpointStore.forApp(app.filesDir)
        val task = com.orqen.harness.data.TaskCheckpoint(
            taskId = "saved", projectId = project.id, chatId = chat, providerId = "CLAUDE_CODE",
            model = "test", originalPrompt = "approved plan", phase = com.orqen.harness.data.TaskPhase.AI_RUNNING,
            resumeOnRequest = true, attempts = 1)
        store.save(task)
        val restored = MainViewModel(app)
        restored.openProject(project)
        restored.sendPrompt("ทำตามนี้เลย", null)
        assertFalse(restored.state.value.isRunning)
        assertNull(AgentRunHost.currentRun())
        assertEquals(task, store.load("saved"))
    }

    @Test fun undoButtonProtectsManualEditsAndOtherChats() {
        val vm = MainViewModel(app)
        vm.createProject("Review")
        val project = vm.state.value.activeProject!!
        val chat = vm.state.value.activeChatId!!
        val root = File(app.filesDir, "workspaces/${project.id}")
        val checkpoint = File(app.filesDir, "checkpoints/${project.id}/latest")
        val original = File(checkpoint, "project/readme").apply { parentFile!!.mkdirs(); writeText("before") }
        val file = File(root, "readme").apply { writeText("agent") }
        File(checkpoint, "changes.json").writeText("""["readme"]""")
        LatestRunReview(checkpoint, root).finish(chat, mapOf("readme" to WorkspaceScan.digest(original)), listOf("readme"))
        val blocked = AppStrings.get(app, com.orqen.harness.R.string.undo_review_blocked)
        vm.consumeToast()
        file.writeText("manual")
        vm.undoFileChange("readme")
        waitFor { vm.state.value.toastMessage == blocked }
        assertEquals("manual", file.readText())
        vm.consumeToast()
        file.writeText("agent")
        vm.createChat()
        vm.consumeToast()
        vm.undoFileChange("readme")
        waitFor { vm.state.value.toastMessage == blocked }
        assertEquals("agent", file.readText())
        assertEquals(listOf("readme"), LatestRunReview(checkpoint, root).latestPaths(chat, listOf("readme")))
        assertEquals(listOf("readme"), com.orqen.harness.runtime.WorkspaceCheckpoints(app.filesDir).readChangedPaths(project.id))
        assertFalse(vm.state.value.isRunning)
        vm.switchChat(chat)
        assertEquals(chat, vm.state.value.activeChatId)
        waitFor { vm.state.value.changes.any { it.path == "readme" } }
        val lines = vm.state.value.changes.single().diffLines
        assertTrue(lines.any { it.text == "before" })
        assertTrue(lines.any { it.text == "agent" })
        vm.undoLastChanges()
        waitFor { file.readText() == "before" }
    }
    @Test fun reviseInPlaceArchivesPreviousReplyAndReplyRemainsAnchored() {
        val initial = MainViewModel(app)
        initial.createProject("Message revision")
        val project = initial.state.value.activeProject!!
        val chat = initial.state.value.activeChatId!!
        val preferences = AppPreferences(app)
        val question = ChatMessage(id = "editable-user", fromUser = true, text = "ขอคำแนะนำเรื่องสีแดง")
        val answer = ChatMessage(id = "previous-ai", fromUser = false, text = "คำตอบเดิม")
        preferences.saveMessages(project.id, chat, listOf(question, answer))
        val vm = MainViewModel(app)
        vm.openProject(project)
        assertTrue(vm.reviseProjectMessage(question.id, "ขอคำแนะนำเรื่องสีน้ำเงิน"))
        waitFor { !vm.state.value.isRunning }
        val messages = vm.state.value.messages
        assertEquals(listOf(question.id), messages.filter { it.fromUser }.map { it.id })
        assertEquals("ขอคำแนะนำเรื่องสีน้ำเงิน", messages.first { it.id == question.id }.text)
        assertTrue(messages.first { it.id == answer.id }.superseded)
        assertFalse(vm.sendReplyPrompt(answer.id, "อธิบายเพิ่ม", null))
        assertTrue(vm.sendReplyPrompt(question.id, "อธิบายเพิ่มเติม", null))
        assertTrue(vm.state.value.messages.any {
            it.fromUser && it.text == "อธิบายเพิ่มเติม" && it.replyTo?.messageId == question.id
        })
    }
}
