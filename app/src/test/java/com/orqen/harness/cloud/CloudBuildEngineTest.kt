package com.orqen.harness.cloud

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CloudBuildEngineTest {
    @get:Rule
    val temporary = TemporaryFolder()

    // --- fixtures ------------------------------------------------------------

    private fun validApk(): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
            zip.write(byteArrayOf(0x03, 0x00, 0x08, 0x00, 0x00, 0x00))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("classes.dex"))
            zip.write(ByteArray(64))
            zip.closeEntry()
        }
        return output.toByteArray()
    }

    private fun artifactZip(apk: ByteArray, sha: String? = ArtifactExtractor.sha256(apk)): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("orqen-artifacts/app-debug.apk"))
            zip.write(apk)
            zip.closeEntry()
            if (sha != null) {
                zip.putNextEntry(ZipEntry("orqen-artifacts/build-metadata.json"))
                zip.write(JSONObject().put("sha256", sha).put("runNumber", 5).toString().toByteArray())
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private class FakeGit(initialFiles: List<String>) : GitRunner {
        val files = initialFiles.toMutableSet()
        val committed = mutableSetOf<String>()
        private val staged = linkedSetOf<String>()
        var initialized = false
        var commits = 0
        var pushes = 0
        var remote: String? = null
        var head = "0".repeat(39) + "1"

        fun simulateChange(path: String) {
            files += path
            committed.remove(path)
        }

        override fun run(
            root: File,
            guestPath: String,
            arguments: List<String>,
            environment: Map<String, String>,
        ): GitCommandResult {
            return when {
                "init" in arguments -> {
                    initialized = true
                    File(root, ".git").mkdirs()
                    ok()
                }
                "symbolic-ref" in arguments -> ok("main\n")
                "config" in arguments && "--name-only" in arguments -> ok("core.repositoryformatversion\u0000remote.origin.url\u0000")
                "remote" in arguments && "get-url" in arguments ->
                    remote?.let { GitCommandResult(0, "$it\n") }
                        ?: GitCommandResult(2, "error: no such remote")
                "remote" in arguments && "add" in arguments -> {
                    remote = arguments.last()
                    ok()
                }
                "status" in arguments -> ok((files - committed).joinToString("") { "?? $it\u0000" })
                "add" in arguments -> {
                    staged.addAll(files - committed)
                    ok()
                }
                "diff" in arguments -> {
                    val text = staged.joinToString("\u0000")
                    ok(if (text.isEmpty()) "" else "$text\u0000")
                }
                "reset" in arguments -> {
                    staged.remove(arguments.last())
                    ok()
                }
                "commit" in arguments -> {
                    commits++
                    committed.addAll(staged)
                    staged.clear()
                    head = commits.toString().padStart(40, '0')
                    ok()
                }
                "push" in arguments -> {
                    pushes++
                    ok()
                }
                "rev-parse" in arguments -> ok("$head\n")
                else -> ok()
            }
        }

        private fun ok(output: String = "") = GitCommandResult(0, output)
    }

    private open class FakeApi(
        private val runsBySha: Map<String, GitHubWorkflowRun>,
        private val jobsByRun: Map<Long, List<GitHubWorkflowJob>> = emptyMap(),
        private val logsByJob: Map<Long, String> = emptyMap(),
        private val artifactsByRun: Map<Long, List<GitHubArtifact>> = emptyMap(),
        private val artifactBytes: ByteArray = ByteArray(0),
    ) : GitHubApi {
        var downloads = 0
        private var artifactRun: GitHubWorkflowRun? = null
        private var artifactRepo = ""
        var tokenSeen: String? = null

        override fun account(token: String): String = "owner"

        override fun createRepository(
            token: String,
            name: String,
            private: Boolean,
            description: String,
        ): GitHubRepositoryInfo = GitHubRepositoryInfo(
            fullName = "owner/$name",
            htmlUrl = "https://github.com/owner/$name",
            cloneUrl = "https://github.com/owner/$name.git",
            defaultBranch = "main",
            private = private,
            ownerLogin = "owner",
        )

        override fun repository(token: String, fullName: String): GitHubRepositoryInfo =
            GitHubRepositoryInfo(fullName, "https://github.com/$fullName", "https://github.com/$fullName.git", "main", true, "owner")

        override fun workflowId(token: String, fullName: String, workflowPath: String): Long = WORKFLOW_ID

        override fun workflowRuns(
            token: String,
            fullName: String,
            workflowId: Long?,
            headSha: String,
        ): List<GitHubWorkflowRun> {
            tokenSeen = token
            return runsBySha[headSha]?.let { listOf(it) }.orEmpty()
        }

        override fun workflowRun(token: String, fullName: String, runId: Long): GitHubWorkflowRun =
            runsBySha.values.first { it.id == runId }

        override fun jobs(token: String, fullName: String, runId: Long): List<GitHubWorkflowJob> =
            jobsByRun[runId].orEmpty()

        override fun jobLog(token: String, fullName: String, jobId: Long): String = logsByJob[jobId].orEmpty()

        override fun artifacts(token: String, fullName: String, runId: Long): List<GitHubArtifact> {
            artifactRepo = fullName
            artifactRun = runsBySha.values.find { it.id == runId }
            return artifactsByRun[runId].orEmpty()
        }

        override fun downloadArtifact(token: String, downloadUrl: String): ByteArray {
            downloads++
            return verifiedArtifactFixture(artifactBytes, artifactRepo, requireNotNull(artifactRun))
        }
    }

    private fun run(
        id: Long,
        sha: String,
        status: String = "completed",
        conclusion: String? = null,
        runNumber: Int = 5,
    ) = GitHubWorkflowRun(
        id = id,
        workflowId = WORKFLOW_ID,
        runNumber = runNumber,
        headSha = sha,
        status = status,
        conclusion = conclusion,
        htmlUrl = "https://github.com/owner/demo/actions/runs/$id",
    )

    private fun repo(projectId: String = "project-1") = ProjectRepository(
        projectId = projectId,
        fullName = "owner/demo",
        htmlUrl = "https://github.com/owner/demo",
        cloneUrl = "https://github.com/owner/demo.git",
        defaultBranch = "main",
        private = true,
        createdAtMillis = 1L,
    )

    private fun plan() = AndroidBuildPlan(
        modulePath = "app",
        variant = "debug",
        buildTask = ":app:assembleDebug",
        unitTestTask = ":app:testDebugUnitTest",
        apkOutputDir = "app/build/outputs/apk/debug",
        gradleWrapper = true,
    )

    private fun engine(
        api: GitHubApi,
        git: FakeGit,
        store: CloudBuildStore,
        projectId: String = "project-1",
        signingBootstrap: ProjectSigningBootstrap? = null,
        onProgress: (CloudBuildProgress) -> Unit = {},
    ): CloudBuildEngine {
        var now = 1_000L
        return CloudBuildEngine(
            api = api,
            apkIdentityVerifier = testApkIdentityVerifier,
            tokenProvider = object : GitHubTokenProvider {
                override fun token(): String = "test-token"
            },
            store = store,
            publisherFactory = { root, guestPath -> ProjectPublisher(root, guestPath, git) },
            config = CloudBuildConfig(initialPollMs = 1L, maxPollMs = 2L),
            clock = { now += 1_000L; now },
            sleeper = { },
            onProgress = onProgress,
            signingBootstrap = signingBootstrap,
        )
    }

    private fun workspace(): File {
        val root = temporary.newFolder("workspace")
        File(root, "app/src/main/AndroidManifest.xml").apply {
            parentFile?.mkdirs()
            writeText("<manifest />")
        }
        return root
    }

    @Test
    fun cleanRebuildWaitsForNewAttemptBeforeAcceptingSuccessfulArtifact() = runBlocking {
        val root = workspace()
        File(root, ".git").mkdir()
        File(root, ".git/config").writeText("[core]\nrepositoryformatversion = 0\n")
        val git = FakeGit(emptyList()).apply { remote = repo().cloneUrl }
        val previous = run(11, git.head, conclusion = "success").copy(headBranch = "main")
        val current = previous.copy(runAttempt = 2)
        val apk = validApk()
        val fixture = artifactZip(apk)
        var retries = 0
        var polls = 0
        val api = object : FakeApi(mapOf(git.head to previous)) {
            override fun branchHead(token: String, fullName: String, branch: String) = git.head
            override fun rerunWorkflow(token: String, fullName: String, runId: Long) {
                assertEquals(previous.id, runId)
                retries++
            }
            override fun workflowRun(token: String, fullName: String, runId: Long) =
                if (++polls == 1) previous else current
            override fun artifacts(token: String, fullName: String, runId: Long) =
                listOf(GitHubArtifact(7L, "orqen-apk-5", fixture.size.toLong(), "https://api.github.com/blob"))
            override fun downloadArtifact(token: String, downloadUrl: String): ByteArray {
                assertTrue(polls >= 2)
                return verifiedArtifactFixture(fixture, repo().fullName, current)
            }
        }
        val result = engine(api, git, CloudBuildStore(InMemoryStorage())).run(
            "project-1", "Demo", repo(), root, "/workspace/demo", plan(), "Rebuild", rebuild = true,
        )
        assertTrue(result.toString(), result is CloudBuildOutcome.Success)
        assertEquals(2, (result as CloudBuildOutcome.Success).record.apkProof?.runAttempt)
        assertEquals(1, retries)
        assertEquals(0, git.pushes)
        assertEquals(0, git.commits)
    }

    @Test
    fun observedPushDoesNotRepairWhenDefaultBranchAdvanced() = runBlocking {
        val root = workspace()
        File(root, ".git").mkdir()
        File(root, ".git/config").writeText("[core]\nrepositoryformatversion = 0\n")
        val git = FakeGit(emptyList()).apply { remote = repo().cloneUrl }
        val api = object : FakeApi(emptyMap()) {
            override fun branchHead(token: String, fullName: String, branch: String) = "2".repeat(40)
        }
        val result = engine(api, git, CloudBuildStore(InMemoryStorage())).run(
            "project-1", "Demo", repo(), root, "/workspace/demo", plan(), "No extra push",
            observedPushSha = git.head,
        ) { _, _, _ -> error("Old commits must not be repaired.") }
        assertTrue(result is CloudBuildOutcome.Failure)
        assertEquals(0, git.pushes)
        assertEquals(0, git.commits)
    }

    // --- tests ---------------------------------------------------------------

    @Test
    fun observedFilesPushRepairsOnlyAfterVerifiedFailureAndPublishesOneNewCommit() = runBlocking {
        val root = workspace()
        File(root, ".git").mkdir()
        File(root, ".git/config").writeText("[core]\nrepositoryformatversion = 0\n")
        val firstSha = "9".repeat(40)
        val nextSha = "0".repeat(39) + "1"
        val git = FakeGit(listOf("app/src/main/Main.kt")).apply {
            remote = repo().cloneUrl
            head = firstSha
            committed.addAll(files)
        }
        val failed = run(11, firstSha, conclusion = "failure").copy(headBranch = "main", event = "push")
        val passed = run(12, nextSha, conclusion = "success").copy(headBranch = "main", event = "push")
        val apk = validApk()
        val api = object : FakeApi(
            mapOf(firstSha to failed, nextSha to passed),
            jobsByRun = mapOf(11L to listOf(GitHubWorkflowJob(51L, "Build APK", "completed", "failure"))),
            logsByJob = mapOf(51L to "e: file:///workspace/demo/app/src/main/Main.kt:12:5 Unresolved reference: example"),
            artifactsByRun = mapOf(12L to listOf(GitHubArtifact(7L, "orqen-apk-5", apk.size.toLong(), "https://api.github.com/blob"))),
            artifactBytes = artifactZip(apk),
        ) {
            override fun branchHead(token: String, fullName: String, branch: String) = git.head
        }
        val result = engine(api, git, CloudBuildStore(InMemoryStorage())).run(
            "project-1", "Demo", repo(), root, "/workspace/demo", plan(), "Do not push again", observedPushSha = firstSha,
        ) { diagnostics, _, attempt ->
            assertEquals(1, attempt)
            assertEquals(0, git.pushes)
            assertTrue(diagnostics.any { it.message.contains("Unresolved reference") })
            git.simulateChange("app/src/main/Main.kt")
            true
        }
        assertTrue(result.toString(), result is CloudBuildOutcome.Success)
        assertEquals(1, git.pushes)
        assertEquals(1, git.commits)
        assertEquals(nextSha, (result as CloudBuildOutcome.Success).record.headSha)
    }

    @Test
    fun automaticRepairRejectsWorkflowSigningAndTraversalPaths() {
        assertTrue(AndroidRebuildEvidence.repairMayPublish("app/src/main/java/Main.kt"))
        assertTrue(AndroidRebuildEvidence.repairMayPublish("gradle/libs.versions.toml"))
        assertFalse(AndroidRebuildEvidence.repairMayPublish(".github/workflows/android-build.yml"))
        assertFalse(AndroidRebuildEvidence.repairMayPublish(".signing/src/original.properties"))
        assertFalse(AndroidRebuildEvidence.repairMayPublish("app/src/../main/secret.kt"))
        assertFalse(AndroidRebuildEvidence.repairMayPublish("app/src/main/app.jks"))
    }

    @Test
    fun firstSigningFailureRetriesOnlySignerAndKeepsTestEvidence() = verifyFirstSigningRetry(logReadable = true)

    @Test
    fun firstSigningRetryCanUseTrustedStepStatusWhenGitHubLogsAreUnavailable() =
        verifyFirstSigningRetry(logReadable = false)

    private fun verifyFirstSigningRetry(logReadable: Boolean) = runBlocking {
        val sha = "0".repeat(39) + "1"
        val failed = run(301L, sha, conclusion = "failure", runNumber = 1)
        val signed = failed.copy(conclusion = "success", runAttempt = 2)
        val apk = validApk()
        val build = GitHubWorkflowJob(510L, "Build APK", "completed", "success", steps = listOf(
            GitHubJobStep("Run unit tests", "completed", "success"),
        ))
        val signer = GitHubWorkflowJob(511L, "Sign APK with the original project key", "completed", "failure", steps = listOf(
            GitHubJobStep(AndroidWorkflowTemplate.VERIFY_SIGNING_STEP, "completed", "failure"),
            GitHubJobStep("Upload APK artifact", "completed", "skipped"),
        ))
        var retries = 0
        var prepared = 0
        val api = object : FakeApi(
            runsBySha = mapOf(sha to failed),
            jobsByRun = mapOf(failed.id to listOf(build, signer)),
            logsByJob = if (logReadable) mapOf(signer.id to
                "::error::ORQEN_APK_SIGNING_BLOCKED: Set Actions variables PROJECT_APK_SIGNER_SHA256 and PROJECT_APK_PACKAGE from the installed APK.")
                else emptyMap(),
            artifactsByRun = mapOf(failed.id to listOf(GitHubArtifact(808L, "orqen-apk", 1000L, "https://api.github.com/blob"))),
        ) {
            override fun workflowRun(token: String, fullName: String, runId: Long) = if (retries == 0) failed else signed
            override fun jobsForAttempt(token: String, fullName: String, runId: Long, attempt: Int) =
                if (attempt == 1) listOf(build, signer) else listOf(signer.copy(conclusion = "success"))
            override fun rerunSigningJob(token: String, fullName: String, jobId: Long) {
                assertEquals(signer.id, jobId)
                ++retries
            }
            override fun downloadArtifact(token: String, downloadUrl: String) =
                verifiedArtifactFixture(artifactZip(apk), "owner/demo", signed)
        }
        val store = CloudBuildStore(InMemoryStorage())
        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val result = engine(api, git, store, signingBootstrap = ProjectSigningBootstrap { _, _, _, attempt, _ ->
            assertEquals(failed.id, attempt.id)
            ++prepared
            SigningBootstrapResult.Ready(signer.id, "a".repeat(64))
        }).run("project-1", "Demo", repo(), workspace(), "/work", plan(), "first build")
        assertTrue(result is CloudBuildOutcome.Success)
        assertTrue((result as CloudBuildOutcome.Success).record.testsPassed)
        assertEquals(2, result.apk.proof?.runAttempt)
        assertEquals(1, prepared)
        assertEquals(1, retries)
        assertEquals(1, git.pushes)
    }

    @Test
    fun successfulRunDownloadsVerifiesAndPersistsTheApk() = runBlocking {
        val apk = validApk()
        val sha = "0".repeat(39) + "1"
        val api = FakeApi(
            runsBySha = mapOf(sha to run(100L, sha, conclusion = "success")),
            artifactsByRun = mapOf(
                100L to listOf(GitHubArtifact(7L, "orqen-apk-5", apk.size.toLong(), "https://api.github.com/blob")),
            ),
            artifactBytes = artifactZip(apk),
        )
        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val store = CloudBuildStore(InMemoryStorage())
        val outcome = engine(api, git, store).run(
            projectId = "project-1",
            projectName = "Demo",
            repository = repo(),
            root = workspace(),
            guestPath = "/workspace/demo",
            plan = plan(),
            commitMessage = "feat: initial app",
        )
        assertTrue(outcome is CloudBuildOutcome.Success)
        val success = outcome as CloudBuildOutcome.Success
        assertTrue(success.apk.file.isFile)
        assertEquals(ArtifactExtractor.sha256(apk), success.apk.sha256)
        assertEquals(100L, success.record.runId)
        assertEquals(CloudBuildStatus.SUCCEEDED, store.loadRecord("project-1")?.status)
        assertEquals(success.apk.file.absolutePath, store.loadRecord("project-1")?.apkPath)
        assertEquals(1, api.downloads)
        assertEquals("test-token", api.tokenSeen)
        assertTrue(success.apk.file.absolutePath.contains(".orqen/artifacts/apk"))
        assertTrue(File(success.apk.file.parentFile, "build-metadata.json").isFile)
        assertTrue(File(success.apk.file.absolutePath + ".sha256").isFile)
        assertEquals("https://github.com/owner/demo.git", git.remote)
        assertTrue(git.pushes >= 1)
    }

    @Test
    fun failedRunIsRepairedAndTheNewCommitIsBuilt() = runBlocking {
        val apk = validApk()
        val firstSha = "0".repeat(39) + "1"
        val secondSha = "0".repeat(39) + "2"
        val failureLog = "e: file:///github/workspace/app/src/main/Main.kt:12:4 Unresolved reference: nope"
        val api = FakeApi(
            runsBySha = mapOf(
                firstSha to run(100L, firstSha, conclusion = "failure"),
                secondSha to run(200L, secondSha, conclusion = "success", runNumber = 6),
            ),
            jobsByRun = mapOf(
                100L to listOf(GitHubWorkflowJob(1001L, "Build APK", "completed", "failure")),
            ),
            logsByJob = mapOf(1001L to failureLog),
            artifactsByRun = mapOf(
                200L to listOf(GitHubArtifact(7L, "orqen-apk-6", apk.size.toLong(), "https://api.github.com/blob")),
            ),
            artifactBytes = artifactZip(apk),
        )
        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val store = CloudBuildStore(InMemoryStorage())
        var fixerCalls = 0
        val outcome = engine(api, git, store).run(
            projectId = "project-1",
            projectName = "Demo",
            repository = repo(),
            root = workspace(),
            guestPath = "/workspace/demo",
            plan = plan(),
            commitMessage = "feat: initial app",
            fixer = { diagnostics, prompt, attempt ->
                fixerCalls++
                assertTrue(diagnostics.any { it.file == "app/src/main/Main.kt" && it.line == 12 })
                assertTrue(prompt.contains("automated repair attempt 1"))
                git.simulateChange("app/src/main/Main.kt.fixed")
                true
            },
        )
        assertTrue(outcome is CloudBuildOutcome.Success)
        assertEquals(1, fixerCalls)
        assertEquals(2, git.pushes)
        val record = requireNotNull(store.loadRecord("project-1"))
        assertEquals(1, record.repairAttempts.size)
        assertEquals("Unresolved reference: nope", record.repairAttempts.first().diagnostics.first().message)
        assertEquals(200L, record.runId)
    }

    @Test
    fun actionsArchiveSettingsFailureThenKotlinFailureRepairsSameTaskThroughVerifiedApk() = runBlocking {
        val apk = validApk()
        val first = "0".repeat(39) + "1"
        val second = "0".repeat(39) + "2"
        val third = "0".repeat(39) + "3"
        val diagnostics1 = "\uFEFF2026-12-13T11:49:47.6760573Z e: file:///home/runner/work/demo/demo/settings.gradle.kts:9:5: Unresolved reference: it"
        val diagnostics2 = "2026-12-13T11:50:00.0000000Z \u001b[31me: file:///home/runner/work/demo/demo/app/GameData.kt:126:29: Argument type mismatch\u001b[0m"
        val api = object : FakeApi(
            runsBySha = mapOf(first to run(100, first, conclusion = "failure"),
                second to run(200, second, conclusion = "failure"), third to run(300, third, conclusion = "success")),
            jobsByRun = mapOf(100L to listOf(GitHubWorkflowJob(1001, "Build APK", "completed", "failure", steps =
                listOf(GitHubJobStep("Unit tests", "completed", "failure", 7)))) ,
                200L to listOf(GitHubWorkflowJob(2001, "Build APK", "completed", "failure"))),
            logsByJob = mapOf(1001L to "Process completed with exit code 1.", 2001L to diagnostics2),
            artifactsByRun = mapOf(300L to listOf(GitHubArtifact(7, "orqen-apk-7", apk.size.toLong(), "https://api.github.com/blob"))),
            artifactBytes = artifactZip(apk),
        ) {
            override fun downloadRunAttemptLogs(token: String, fullName: String, runId: Long, attempt: Int, target: File): Boolean {
                assertEquals(100L, runId)
                ZipOutputStream(target.outputStream()).use { zip ->
                    zip.putNextEntry(ZipEntry("Build APK/7_Unit tests.txt"))
                    zip.write(diagnostics1.toByteArray())
                    zip.closeEntry()
                }
                return true
            }
        }
        val git = FakeGit(listOf("app/GameData.kt"))
        val store = CloudBuildStore(InMemoryStorage())
        val seen = mutableListOf<String>()
        val result = engine(api, git, store).run("project-1", "Demo", repo(), workspace(), "/workspace/demo",
            plan(), "build", taskId = "same-task", chatId = "original-chat", fixer = { diagnoses, prompt, attempt ->
                val exact = diagnoses.single()
                seen += exact.file.orEmpty()
                assertEquals(if (attempt == 1) 9 else 126, exact.line)
                assertTrue(prompt.contains("Do not run the chat syntax checker on Kotlin"))
                assertFalse(prompt.contains("Process completed with exit code"))
                git.simulateChange(exact.file.orEmpty())
                true
            })
        assertTrue((result as? CloudBuildOutcome.Failure)?.message, result is CloudBuildOutcome.Success)
        assertEquals(listOf("settings.gradle.kts", "app/GameData.kt"), seen)
        val record = requireNotNull(store.loadRecord("project-1"))
        assertEquals("same-task", record.taskId)
        assertEquals("original-chat", record.chatId)
        assertEquals(third, record.headSha)
        assertEquals(3, git.pushes)
        assertEquals(1, api.downloads)
    }

    @Test
    fun failedStampakTestsUseLateStepDiagnosticsAndNeverTreatSkippedSignerAsFailure() = runBlocking {
        val sha1 = "0".repeat(39) + "1"
        val sha2 = "0".repeat(39) + "2"
        val apk = validApk()
        val failedJob = GitHubWorkflowJob(1100, "Build APK", "completed", "failure",
            steps = listOf(GitHubJobStep("Run unit tests", "completed", "failure", 9)))
        val skippedSigner = GitHubWorkflowJob(1101, "Sign APK with the original project key",
            "completed", "skipped")
        var logReads = 0
        var repairs = 0
        val path = "app/src/main/java/dev/orqen/stampak/MainActivity.kt"
        val api = object : FakeApi(
            runsBySha = mapOf(sha1 to run(100, sha1, conclusion = "failure", runNumber = 14),
                sha2 to run(200, sha2, conclusion = "success", runNumber = 15)),
            jobsByRun = mapOf(100L to listOf(failedJob, skippedSigner)),
            logsByJob = mapOf(1100L to """
                checking keystore
                Could not resolve all files for configuration ':app:debugRuntimeClasspath'.
                Process completed with exit code 1.
            """.trimIndent()),
            artifactsByRun = mapOf(200L to listOf(GitHubArtifact(8L, "orqen-apk", apk.size.toLong(),
                "https://api.github.com/blob"))),
            artifactBytes = artifactZip(apk),
        ) {
            override fun downloadRunAttemptLogs(token: String, fullName: String, runId: Long, attempt: Int, target: File): Boolean =
                false

            override fun failedStepLog(token: String, fullName: String, jobId: Long, stepNumber: Int): String? {
                assertEquals(1100L, jobId)
                assertEquals(9, stepNumber)
                if (++logReads == 1) return null
                return "2026-12-19T07:29:00.000Z e: /home/runner/work/stampak/stampak/$path: (120, 9): Cannot infer a type for this parameter"
            }
        }
        val git = FakeGit(listOf(path))
        val store = CloudBuildStore(InMemoryStorage())
        val result = engine(api, git, store, signingBootstrap = ProjectSigningBootstrap { _, _, _, _, _ ->
            error("A skipped signer must never trigger key setup")
        }).run("project-1", "Stampak", repo(), workspace(), "/workspace/demo", plan(), "build",
            fixer = { diagnostics, prompt, _ ->
                repairs++
                assertEquals(path, diagnostics.single().file)
                assertEquals(120, diagnostics.single().line)
                assertFalse(prompt.contains("keystore"))
                git.simulateChange(path)
                true
            })
        assertTrue((result as? CloudBuildOutcome.Failure)?.message, result is CloudBuildOutcome.Success)
        assertEquals(2, logReads)
        assertEquals(1, repairs)
        assertEquals(2, git.pushes)
        assertEquals(200L, store.loadRecord("project-1")?.runId)
    }

    @Test
    fun missingFailureLogsReportFailedStepWithoutGuessingSigning() = runBlocking {
        val sha = "0".repeat(39) + "1"
        val api = FakeApi(
            runsBySha = mapOf(sha to run(100, sha, conclusion = "failure")),
            jobsByRun = mapOf(100L to listOf(
                GitHubWorkflowJob(1100, "Build APK", "completed", "failure", steps =
                    listOf(GitHubJobStep("Run unit tests", "completed", "failure", 9))),
                GitHubWorkflowJob(1101, "Sign APK with the original project key", "completed", "skipped"),
            )),
            logsByJob = mapOf(1100L to "Could not resolve all files for configuration ':app:runtimeClasspath'."),
        )
        val git = FakeGit(listOf("app/Main.kt"))
        val stop = engine(api, git, CloudBuildStore(InMemoryStorage()))
            .run("project-1", "Stampak", repo(), workspace(), "/workspace/demo", plan(), "build",
                fixer = { _, _, _ -> error("Cannot repair without a source diagnostic") })
            as CloudBuildOutcome.Failure
        assertEquals(UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE, stop.reason)
        assertTrue(stop.message.contains("Run unit tests"))
        assertEquals(1, git.pushes)
    }

    @Test
    fun repairNeverPushesAfterTheOriginalGitHubRepositoryHasChanged() = runBlocking {
        val sha1 = "0".repeat(39) + "1"
        val api = FakeApi(
            runsBySha = mapOf(sha1 to run(100L, sha1, conclusion = "failure")),
            jobsByRun = mapOf(100L to listOf(GitHubWorkflowJob(1100L, "Build APK", "completed", "failure"))),
            logsByJob = mapOf(1100L to "e: file:///github/workspace/app/Main.kt:3:1 Unresolved reference: x"),
        )
        val git = FakeGit(listOf("app/Main.kt"))
        val result = engine(api, git, CloudBuildStore(InMemoryStorage()))
            .run("project-1", "Demo", repo(), workspace(), "/workspace/demo", plan(), "build",
                fixer = { _, _, _ ->
                    git.simulateChange("app/Main.kt")
                    git.remote = "https://github.com/another/project.git"
                    true
                }) as CloudBuildOutcome.Failure
        assertEquals(UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE, result.reason)
        assertTrue(result.message.contains("Local edits were not pushed"))
        assertEquals(1, git.pushes)
    }

    @Test
    fun infrastructureFailuresStopInsteadOfTriggeringRepairs() = runBlocking {
        val sha = "0".repeat(39) + "1"
        val api = FakeApi(
            runsBySha = mapOf(sha to run(100L, sha, conclusion = "failure")),
            jobsByRun = mapOf(100L to listOf(GitHubWorkflowJob(1001L, "Build APK", "completed", "failure"))),
            logsByJob = mapOf(1001L to "API rate limit exceeded for user ID 1."),
        )
        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val store = CloudBuildStore(InMemoryStorage())
        var fixerCalls = 0
        val outcome = engine(api, git, store).run(
            projectId = "project-1",
            projectName = "Demo",
            repository = repo(),
            root = workspace(),
            guestPath = "/workspace/demo",
            plan = plan(),
            commitMessage = "feat: initial app",
            fixer = { _, _, _ -> fixerCalls++; true },
        )
        assertTrue(outcome is CloudBuildOutcome.Failure)
        assertEquals(UnrecoverableBuildReason.EXHAUSTED_QUOTA, (outcome as CloudBuildOutcome.Failure).reason)
        assertEquals(0, fixerCalls)
        assertEquals(CloudBuildStatus.BLOCKED, store.loadRecord("project-1")?.status)
    }

    @Test
    fun repeatedIdenticalFailuresStopTheRepairLoop() = runBlocking {
        val firstSha = "0".repeat(39) + "1"
        val secondSha = "0".repeat(39) + "2"
        val log = "e: file:///github/workspace/app/src/main/Main.kt:5:1 Unresolved reference: same"
        val api = FakeApi(
            runsBySha = mapOf(
                firstSha to run(100L, firstSha, conclusion = "failure"),
                secondSha to run(200L, secondSha, conclusion = "failure", runNumber = 6),
            ),
            jobsByRun = mapOf(
                100L to listOf(GitHubWorkflowJob(1001L, "Build APK", "completed", "failure")),
                200L to listOf(GitHubWorkflowJob(2001L, "Build APK", "completed", "failure")),
            ),
            logsByJob = mapOf(1001L to log, 2001L to log),
        )
        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val store = CloudBuildStore(InMemoryStorage())
        var fixerCalls = 0
        val outcome = engine(api, git, store).run(
            projectId = "project-1",
            projectName = "Demo",
            repository = repo(),
            root = workspace(),
            guestPath = "/workspace/demo",
            plan = plan(),
            commitMessage = "feat: initial app",
            fixer = { _, _, _ ->
                fixerCalls++
                git.simulateChange("Fix$fixerCalls.kt")
                true
            },
        )
        assertTrue(outcome is CloudBuildOutcome.Failure)
        assertEquals(UnrecoverableBuildReason.REPEATED_FAILURE, (outcome as CloudBuildOutcome.Failure).reason)
        assertEquals(1, fixerCalls)
    }

    @Test
    fun artifactVerificationRejectsMismatchedMetadataAndDownloadsTheArtifactOnlyOnce() = runBlocking {
        val apk = validApk()
        val sha = "0".repeat(39) + "1"
        val api = FakeApi(
            runsBySha = mapOf(sha to run(100L, sha, conclusion = "success")),
            artifactsByRun = mapOf(
                100L to listOf(GitHubArtifact(7L, "orqen-apk-5", apk.size.toLong(), "https://api.github.com/blob")),
            ),
            artifactBytes = artifactZip(apk, sha = "0000"),
        )
        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val store = CloudBuildStore(InMemoryStorage())
        val engine = engine(api, git, store)
        val root = workspace()
        val first = engine.run("project-1", "Demo", repo(), root, "/workspace/demo", plan(), "feat: initial app")
        assertTrue(first is CloudBuildOutcome.Failure)

        // A second build with a valid artifact reuses the persisted APK instead of
        // downloading it again.
        val validApi = FakeApi(
            runsBySha = mapOf(sha to run(100L, sha, conclusion = "success")),
            artifactsByRun = mapOf(
                100L to listOf(GitHubArtifact(7L, "orqen-apk-5", apk.size.toLong(), "https://api.github.com/blob")),
            ),
            artifactBytes = artifactZip(apk),
        )
        val second = engine(validApi, git, store).run("project-1", "Demo", repo(), root, "/workspace/demo", plan(), "feat: initial app")
        assertTrue(second is CloudBuildOutcome.Success)
        val third = engine(validApi, git, store).run("project-1", "Demo", repo(), root, "/workspace/demo", plan(), "feat: initial app")
        assertTrue(third is CloudBuildOutcome.Success)
        assertEquals(1, validApi.downloads)
    }

    @Test
    fun repositoryCreationStoresMetadataForTheRightProject() = runBlocking {
        val api = FakeApi(runsBySha = emptyMap())
        val store = CloudBuildStore(InMemoryStorage())
        val engine = engine(api, FakeGit(emptyList()), store, projectId = "project-9")
        val creation = engine.createRepository("project-9", "Demo App", "Demo App", private = true)
        assertTrue(creation is RepositoryCreation.Created)
        assertEquals("owner/Demo-App", (creation as RepositoryCreation.Created).repository.fullName)
        assertEquals("owner/Demo-App", store.loadRepository("project-9")?.fullName)
        assertEquals(null, store.loadRepository("project-8"))
        assertTrue(store.loadRepository("project-9")?.private == true)
    }

    @Test
    fun progressReportsEveryPersistedStage() = runBlocking {
        val apk = validApk()
        val sha = "0".repeat(39) + "1"
        val api = FakeApi(
            runsBySha = mapOf(sha to run(100L, sha, conclusion = "success")),
            artifactsByRun = mapOf(
                100L to listOf(GitHubArtifact(7L, "orqen-apk-5", apk.size.toLong(), "https://api.github.com/blob")),
            ),
            artifactBytes = artifactZip(apk),
        )
        val staged = mutableListOf<CloudBuildStatus>()
        val outcome = engine(api, FakeGit(listOf("app/src/main/Main.kt")), CloudBuildStore(InMemoryStorage())) { progress ->
            staged += progress.status
        }.run("project-1", "Demo", repo(), workspace(), "/workspace/demo", plan(), "feat: initial app")
        assertTrue(outcome is CloudBuildOutcome.Success)
        assertTrue(CloudBuildStatus.PREPARING_REPOSITORY in staged)
        assertTrue(CloudBuildStatus.PUSHING_CHANGES in staged)
        assertTrue(CloudBuildStatus.WAITING_FOR_ACTIONS in staged)
        assertTrue(CloudBuildStatus.BUILDING_APK in staged)
        assertTrue(CloudBuildStatus.DOWNLOADING_APK in staged)
        assertTrue(CloudBuildStatus.SUCCEEDED in staged)
    }

    private class InMemoryStorage : CloudBuildStorage {
        private val values = linkedMapOf<String, String>()
        override fun get(key: String): String? = values[key]
        override fun put(key: String, value: String) {
            values[key] = value
        }

        override fun remove(key: String) {
            values.remove(key)
        }

        override fun keys(): Set<String> = values.keys.toSet()
    }

    companion object {
        private const val WORKFLOW_ID = 10L
    }

    @Test
    fun startsTheWorkflowItselfWhenAPushQueuesNoRun() = runBlocking {
        val apk = validApk()
        val sha = "0".repeat(39) + "1"
        // The workflow only runs on demand, so nothing is queued by the push.
        val runs = mutableMapOf<String, GitHubWorkflowRun>()
        var dispatches = 0
        val api = object : FakeApi(
            runsBySha = runs,
            artifactsByRun = mapOf(
                100L to listOf(GitHubArtifact(7L, "orqen-apk-5", apk.size.toLong(), "https://api.github.com/blob")),
            ),
            artifactBytes = artifactZip(apk),
        ) {
            override fun dispatchWorkflow(token: String, fullName: String, workflowId: Long, ref: String) {
                dispatches++
                runs[sha] = run(100L, sha, conclusion = "success")
            }
        }
        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val store = CloudBuildStore(InMemoryStorage())

        val outcome = engine(api, git, store).run(
            projectId = "project-1",
            projectName = "Demo",
            repository = repo(),
            root = workspace(),
            guestPath = "/workspace/demo",
            plan = plan(),
            commitMessage = "feat: initial app",
        )

        assertTrue(outcome is CloudBuildOutcome.Success)
        assertEquals("The workflow must be dispatched once", 1, dispatches)
    }

    @Test
    fun reportsAMissingWorkflowDispatchTriggerInsteadOfHanging() = runBlocking {
        val sha = "0".repeat(39) + "1"
        val api = object : FakeApi(runsBySha = emptyMap()) {
            override fun dispatchWorkflow(token: String, fullName: String, workflowId: Long, ref: String) {
                throw GitHubApiException(404, "Not Found")
            }
        }
        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val store = CloudBuildStore(InMemoryStorage())

        val outcome = engine(api, git, store).run(
            projectId = "project-1",
            projectName = "Demo",
            repository = repo(),
            root = workspace(),
            guestPath = "/workspace/demo",
            plan = plan(),
            commitMessage = "feat: initial app",
        )

        assertTrue(outcome is CloudBuildOutcome.Failure)
        val failure = outcome as CloudBuildOutcome.Failure
        assertTrue(
            "Expected an explanation about workflow_dispatch, got: ${failure.message}",
            failure.message.contains("workflow_dispatch"),
        )
    }

    @Test
    fun aTransientDispatchFailureStaysEligibleForTheNextAttempt() = runBlocking {
        // Regression: the idempotency marker used to be written BEFORE the dispatch request, so a
        // transient rejection left the commit permanently marked as "already dispatched". Every
        // later retry then polled for a run that was never queued and timed out instead of asking
        // GitHub again.
        val sha = "0".repeat(39) + "1"
        val apk = validApk()
        val runs = mutableMapOf<String, GitHubWorkflowRun>()
        var dispatches = 0
        val api = object : FakeApi(
            runsBySha = runs,
            artifactsByRun = mapOf(
                100L to listOf(GitHubArtifact(7L, "orqen-apk-5", apk.size.toLong(), "https://api.github.com/blob")),
            ),
            artifactBytes = artifactZip(apk),
        ) {
            override fun dispatchWorkflow(token: String, fullName: String, workflowId: Long, ref: String) {
                dispatches++
                if (dispatches == 1) throw GitHubApiException(503, "Service Unavailable")
                runs[sha] = run(100L, sha, conclusion = "success")
            }
        }
        val git = FakeGit(listOf("app/src/main/Main.kt"))
        val store = CloudBuildStore(InMemoryStorage())
        // The same worktree for both attempts: the second one re-reads the workflow file the first
        // attempt installed, which is what makes the manual dispatch fallback eligible.
        val root = workspace()

        val first = engine(api, git, store).run(
            projectId = "project-1",
            projectName = "Demo",
            repository = repo(),
            root = root,
            guestPath = "/workspace/demo",
            plan = plan(),
            commitMessage = "feat: initial app",
        )
        assertTrue("The first attempt must report the dispatch failure", first is CloudBuildOutcome.Failure)
        assertFalse(
            "A dispatch GitHub rejected must not be remembered as already dispatched",
            store.hasDispatched("project-1", git.head),
        )

        val second = engine(api, git, store).run(
            projectId = "project-1",
            projectName = "Demo",
            repository = repo(),
            root = root,
            guestPath = "/workspace/demo",
            plan = plan(),
            commitMessage = "feat: initial app",
        )
        assertTrue("The retry must be able to start the workflow again", second is CloudBuildOutcome.Success)
        assertEquals("The workflow must be dispatched once per attempt", 2, dispatches)
    }
}
