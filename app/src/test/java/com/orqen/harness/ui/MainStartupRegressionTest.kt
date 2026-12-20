package com.orqen.harness.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.orqen.harness.CrashGuard
import com.orqen.harness.OrqenApplication
import com.orqen.harness.data.AppPreferences
import com.orqen.harness.model.ChatMessage
import com.orqen.harness.model.Project
import com.orqen.harness.runtime.AgentRunHost
import com.orqen.harness.runtime.AndroidAppInstallReceiver
import com.orqen.harness.runtime.AndroidAppInstaller
import java.io.File
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = OrqenApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class MainStartupRegressionTest {
    @Test fun immediateMainStartupKeepsExistingProjectFilesAndChats() {
        val app: Application = RuntimeEnvironment.getApplication()
        AgentRunHost.install(app)
        val prefs = AppPreferences(app)
        val project = Project(name = "Existing project", description = "", language = "Kotlin")
        val chatId = "existing-chat"
        val message = ChatMessage(text = "Already saved", fromUser = true)
        prefs.saveProjects(listOf(project))
        prefs.saveMessages(project.id, chatId, listOf(message))
        val workspace = File(app.filesDir, "workspaces/${project.id}/existing.kt")
        workspace.parentFile!!.mkdirs()
        workspace.writeText("val existing = true")

        // Catch launch{} failures which reach Android's uncaught handler instead of
        // propagating out of the ViewModel factory.
        assertFalse("The reproducer must launch observers inline",
            Dispatchers.Main.immediate.isDispatchNeeded(EmptyCoroutineContext))
        val testThread = Thread.currentThread()
        val oldHandler = testThread.uncaughtExceptionHandler
        val observed = mutableListOf<Throwable>()
        testThread.uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, error -> observed += error }
        val store = ViewModelStore()
        try {
            val vm = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(app))[MainViewModel::class.java]
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(observed.joinToString("\n") { it.stackTraceToString() }, observed.isEmpty())
            assertEquals(listOf(project.id), vm.state.value.projects.map { it.id })
            assertEquals(listOf(message.text), prefs.loadMessages(project.id, chatId).map { it.text })
            assertEquals("val existing = true", workspace.readText())
        } finally {
            store.clear()
            testThread.uncaughtExceptionHandler = oldHandler
        }
    }

    @Test fun savedAndroidReviewUsesBuildContinuationEvenWithoutAiCredentials() {
        val app: Application = RuntimeEnvironment.getApplication()
        val project = Project(name = "Android resume fixture", description = "", language = "Kotlin",
            type = com.orqen.harness.model.ProjectType.ANDROID)
        val chat = "build-chat"
        val task = "build-task"
        val root = File(app.filesDir, "workspaces/${project.id}").apply { mkdirs() }
        File(root, "settings.gradle.kts").writeText("include(\":app\")")
        File(root, "app").mkdirs()
        File(root, "app/build.gradle.kts").writeText("plugins { id(\"com.android.application\") }")
        check(com.orqen.harness.runtime.WorkspaceBuildLane.canBuildAndroid(root))
        val journal = com.orqen.harness.runtime.ManagedWorkJournal(app.filesDir, project.id, chat, task, "Update app")
        check(journal.recordPlan(listOf("Edit Kotlin source",
            "ตรวจสอบความสอดคล้องของไฟล์ที่แก้ทั้งหมดและยืนยันข้อจำกัดเรื่องการ build/ทดสอบบนอุปกรณ์"), emptySet()))
        check(journal.update(1, "start", ""))
        journal.observe("edit_file", "Main.kt", true, true, "Source written")
        check(journal.update(1, "done", ""))
        check(journal.update(2, "start", ""))
        journal.observe("read_file", "Main.kt", true, false, "Reviewed")
        check(journal.update(2, "blocked", "ตรวจไฟล์แล้ว แต่ไม่มี Gradle ในเครื่องมือชุดนี้ ต้องรอ Android build"))
        val store = ViewModelStore()
        try {
            val vm = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(app))[MainViewModel::class.java]
            val checkpoints = com.orqen.harness.data.TaskCheckpointStore.forApp(app.filesDir)
            checkpoints.save(com.orqen.harness.data.TaskCheckpoint(
                task, project.id, chat, "deepseek", "fixture", originalPrompt = "Update app",
                phase = com.orqen.harness.data.TaskPhase.FAILED, projectRootPath = project.rootPath,
            ))
            @Suppress("UNCHECKED_CAST")
            val ui = MainViewModel::class.java.getDeclaredField("_state").apply { isAccessible = true }
                .get(vm) as kotlinx.coroutines.flow.MutableStateFlow<AppUiState>
            ui.value = ui.value.copy(activeProject = project, activeChatId = chat, workspaceVisible = true, githubLogin = null)
            assertTrue(vm.state.value.githubActionsBuildOnly)
            vm.resumeInterruptedTask()
            // The cloud setup is requested directly, not another AI run or a local Gradle command.
            assertTrue(vm.state.value.cloudBuildConnectDialogVisible)
            assertFalse(vm.state.value.isRunning)
            assertTrue(journal.hasOutstandingSteps)
        } finally {
            store.clear()
        }
    }

    @Test fun durableCompletionAfterReconnectClosesOnlyItsOwnTaskWithoutRestart() {
        val app: Application = RuntimeEnvironment.getApplication()
        val project = Project(name = "Reconnect fixture", description = "", language = "HTML")
        val task = "current-task"
        val chat = "resume-chat"
        val store = ViewModelStore()
        val messages = listOf(ChatMessage(text = "Update the preview", fromUser = true))
        AgentRunHost.install(app)
        val ledger = AgentRunHost::class.java.getDeclaredField("eventStore").apply { isAccessible = true }
            .get(AgentRunHost) as com.orqen.harness.runtime.AgentEventStore
        try {
            val vm = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(app))[MainViewModel::class.java]
            val owner = MainViewModel::class.java.getDeclaredField("currentTaskId").apply { isAccessible = true }
            val uiField = MainViewModel::class.java.getDeclaredField("_state").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            val ui = uiField.get(vm) as kotlinx.coroutines.flow.MutableStateFlow<AppUiState>
            owner.set(vm, task)
            ui.value = ui.value.copy(activeProject = project, activeChatId = chat, workspaceVisible = true,
                isRunning = true, activeSessionId = "old-leg", messages = messages)
            ledger.write(com.orqen.harness.runtime.DurableRunKey(project.id, chat, "another-task"),
                "another-leg", "model_completed", answer = "Do not replay this", terminal = "model_completed",
                now = System.currentTimeMillis() - 1000)
            vm.onAppForeground()
            assertTrue(vm.state.value.isRunning)
            assertEquals("old-leg", vm.state.value.activeSessionId)
            ledger.write(com.orqen.harness.runtime.DurableRunKey(project.id, chat, task),
                "reconnected-leg", "model_completed", answer = "Preview updated",
                terminal = "model_completed")
            vm.onAppForeground()
            assertFalse(vm.state.value.isRunning)
            assertNull(vm.state.value.activeSessionId)
            assertNull(owner.get(vm))
            assertTrue(vm.state.value.messages.any { !it.fromUser && it.text == "Preview updated" })
            assertFalse(vm.state.value.messages.any { it.text == "Do not replay this" })
        } finally {
            store.clear()
        }
    }

    @Test fun localGitRepairUsesTheVisibleWorkspaceWithoutGitHub(): Unit = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val active = Project(name = "Other workspace", description = "", language = "HTML")
        val selected = Project(name = "Git repair fixture", description = "", language = "Kotlin", rootPath = "site")
        val raw = "blob 4\u0000work".toByteArray(Charsets.UTF_8)
        val id = java.security.MessageDigest.getInstance("SHA-1").digest(raw).joinToString("") { "%02x".format(it) }
        fun linkedObject(project: Project): java.nio.file.Path {
            val root = File(app.filesDir, "workspaces/${project.id}/${project.rootPath}")
            val git = File(root, ".git").apply { mkdirs() }
            File(git, "config").writeText("[core]\nrepositoryformatversion = 0\n")
            val bucket = File(git, "objects/${id.take(2)}").apply { mkdirs() }
            val old = File(app.filesDir, "previous/${project.id}/.git/objects/${id.take(2)}").toPath()
            val marker = ".l2s.tmp_obj_TeSt010001"
            val backing = "$marker.0001"
            java.util.zip.DeflaterOutputStream(File(bucket, backing).outputStream()).use { it.write(raw) }
            java.nio.file.Files.createSymbolicLink(File(bucket, marker).toPath(), old.resolve(backing))
            return java.nio.file.Files.createSymbolicLink(File(bucket, id.drop(2)).toPath(), old.resolve(marker))
        }
        val activeObject = linkedObject(active)
        val selectedObject = linkedObject(selected)
        val store = ViewModelStore()
        try {
            val vm = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(app))[MainViewModel::class.java]
            @Suppress("UNCHECKED_CAST")
            val ui = MainViewModel::class.java.getDeclaredField("_state").apply { isAccessible = true }
                .get(vm) as kotlinx.coroutines.flow.MutableStateFlow<AppUiState>
            ui.value = ui.value.copy(projects = listOf(active, selected), activeProject = active,
                readOnlyProject = selected, isRunning = true, workspaceVisible = true, githubLogin = null)
            vm.repairLocalWorkspaceGit(active.id)
            assertNull(vm.state.value.filesPushByProject[active.id])
            vm.repairLocalWorkspaceGit(selected.id)
            assertTrue(vm.state.value.filesPushByProject[selected.id]?.busy == true)
            withTimeout(10_000) {
                while (vm.state.value.filesPushByProject[selected.id]?.busy == true) {
                    shadowOf(Looper.getMainLooper()).idle()
                    kotlinx.coroutines.delay(10)
                }
            }
            val result = vm.state.value.filesPushByProject.getValue(selected.id)
            assertEquals(app.getString(com.orqen.harness.R.string.files_git_local_repair_done, 1), result.message)
            assertNull(result.destination)
            assertTrue(java.nio.file.Files.isSymbolicLink(activeObject))
            assertFalse(java.nio.file.Files.isSymbolicLink(selectedObject))
            assertTrue(File(app.filesDir, "git-link-recovery").walkTopDown().any { it.name == id })
        } finally {
            store.clear()
        }
    }

    @Test fun filePickerAndTransferTargetOnlyTheVisibleProjectEvenWhileAnotherIsBusy(): Unit = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val active = Project(name = "Running project", description = "", language = "HTML")
        val selected = Project(name = "Files being browsed", description = "", language = "Kotlin", rootPath = "site")
        val activeRoot = File(app.filesDir, "workspaces/${active.id}").apply { mkdirs() }
        val otherFile = File(activeRoot, "notes.txt").apply { writeText("Other project's notes") }
        val selectedRoot = File(app.filesDir, "workspaces/${selected.id}/site").apply { mkdirs() }
        val source = File(selectedRoot, "drafts/notes.txt").apply {
            parentFile!!.mkdirs()
            writeText("Selected file")
        }
        val config = File(selectedRoot, "drafts/.env").apply { writeText("LOCAL_TEST_VALUE=fixture") }
        File(selectedRoot, "local-secrets").mkdir()
        File(selectedRoot, "drafts/art/logo.svg").apply { parentFile!!.mkdirs(); writeText("art asset") }
        File(selectedRoot, "drafts/audio/track.txt").apply { parentFile!!.mkdirs(); writeText("audio asset") }
        val store = ViewModelStore()
        try {
            val vm = ViewModelProvider(store, ViewModelProvider.AndroidViewModelFactory(app))[MainViewModel::class.java]
            @Suppress("UNCHECKED_CAST")
            val ui = MainViewModel::class.java.getDeclaredField("_state").apply { isAccessible = true }
                .get(vm) as kotlinx.coroutines.flow.MutableStateFlow<AppUiState>
            ui.value = ui.value.copy(projects = listOf(active, selected), activeProject = active,
                readOnlyProject = selected, isRunning = true, workspaceVisible = true)
            assertNull(vm.workspaceTransferFolders(active.id, "", ""))
            assertNull(vm.workspaceTransferFolders(selected.id, "", ""))
            val folders = vm.workspaceTransferFolders(selected.id, "site", "")
            assertEquals(listOf("drafts", "local-secrets"), folders?.map { it.path })
            val mode = com.orqen.harness.runtime.WorkspaceTransfer.Mode.MOVE
            assertFalse(vm.transferWorkspaceEntries(active.id, "", setOf("notes.txt"), "", mode))
            val move = async(start = CoroutineStart.UNDISPATCHED) {
                vm.transferWorkspaceEntries(selected.id, "site", setOf("drafts/notes.txt", "drafts/.env", "drafts/art", "drafts/audio"), "", mode)
            }
            withTimeout(5000) {
                while (!move.isCompleted) {
                    shadowOf(Looper.getMainLooper()).idle()
                    kotlinx.coroutines.delay(10)
                }
            }
            assertTrue(move.await())
            assertFalse(source.exists())
            assertFalse(config.exists())
            assertEquals("LOCAL_TEST_VALUE=fixture", File(selectedRoot, ".env").readText())
            assertEquals("Selected file", File(selectedRoot, "notes.txt").readText())
            assertFalse(File(selectedRoot, "drafts/art").exists())
            assertFalse(File(selectedRoot, "drafts/audio").exists())
            assertEquals("art asset", File(selectedRoot, "art/logo.svg").readText())
            assertEquals("audio asset", File(selectedRoot, "audio/track.txt").readText())
            assertEquals("Other project's notes", otherFile.readText())
            assertEquals(1, vm.state.value.workspaceTransferRevisions[selected.id])
            assertNull(vm.state.value.workspaceTransferRevisions[active.id])
            val uploaded = File(selectedRoot, "upload/art/logo.svg").apply { parentFile!!.mkdirs(); writeText("new art") }
            val existing = File(selectedRoot, "art/logo.svg")
            val kept = File(selectedRoot, "art/keep.txt").apply { writeText("keep") }
            suspend fun <T> onMain(block: suspend () -> T): T {
                val operation = async(start = CoroutineStart.UNDISPATCHED) { block() }
                withTimeout(5000) {
                    while (!operation.isCompleted) {
                        shadowOf(Looper.getMainLooper()).idle()
                        kotlinx.coroutines.delay(10)
                    }
                }
                return operation.await()
            }
            val needsReview = onMain {
                vm.transferWorkspaceWithReview(selected.id, "site", setOf("upload/art"), "", mode, false)
            }
            assertEquals(WorkspaceTransferOutcome.MERGE_REQUIRED, needsReview)
            assertEquals("art asset", existing.readText())
            assertTrue(uploaded.exists())
            val merged = onMain {
                vm.transferWorkspaceWithReview(selected.id, "site", setOf("upload/art"), "", mode, true)
            }
            assertEquals(WorkspaceTransferOutcome.DONE, merged)
            assertEquals("new art", existing.readText())
            assertEquals("keep", kept.readText())
            assertFalse(uploaded.exists())
            assertTrue(onMain { vm.deleteWorkspaceSelection(selected.id, "site", setOf("art", "audio")) })
            assertFalse(existing.exists())
            assertEquals("Other project's notes", otherFile.readText())
            assertEquals(3, vm.state.value.workspaceTransferRevisions[selected.id])
        } finally {
            store.clear()
        }
    }

    @Test fun installerMissingOptionalDataStillEmitsAnOutcome() = runBlocking {
        val app: Application = RuntimeEnvironment.getApplication()
        val receiver = AndroidAppInstallReceiver()
        for (status in listOf(PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_PENDING_USER_ACTION)) {
            val operation = "test-install-$status"
            val result = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeout(3000L) { AndroidAppInstaller.events.first { it.operationId == operation } }
            }
            receiver.onReceive(app, Intent(AndroidAppInstaller.ACTION_INSTALL_RESULT)
                .putExtra(AndroidAppInstaller.EXTRA_OPERATION_ID, operation)
                .putExtra(PackageInstaller.EXTRA_STATUS, status))
            val outcome = result.await()
            assertEquals(status == PackageInstaller.STATUS_SUCCESS, outcome.success)
            assertFalse(outcome.launched)
        }
    }

    @Test fun aNewBuildClearsOnlyPreviousCountersAndRetainsSameBuildRecovery() {
        val app: Application = RuntimeEnvironment.getApplication()
        val now = System.currentTimeMillis()
        val settings = app.getSharedPreferences("crash_guard", Context.MODE_PRIVATE)
        val report = File(app.filesDir, "last_crash.txt").apply { writeText("Previous release diagnostic") }
        val chat = File(app.filesDir, "chats/fixture/chat.json").apply {
            parentFile!!.mkdirs()
            writeText("Preserve existing chat")
        }
        settings.edit().clear()
            .putString("crash_times", "${now - 1},$now")
            .putInt("unhealthy_launches", 8)
            .putLong("first_unhealthy_at", now)
            .commit()
        CrashGuard.onLaunch(app)
        assertFalse(CrashGuard.shouldShowRecovery(app))
        assertEquals("Previous release diagnostic", report.readText())
        assertEquals("Preserve existing chat", chat.readText())
        repeat(3) { CrashGuard.onLaunch(app) }
        assertTrue(CrashGuard.shouldShowRecovery(app))
    }
}
