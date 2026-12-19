package com.orqen.harness.cloud

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Regression cover for the Build Manager's GitHub Actions sync.
 *
 * Covers the cases that used to leave the download card wrong or spinning:
 * following another commit's run, reporting SUCCEEDED with no APK on disk,
 * an artifact that is not ready yet, and a GitHub API failure being swallowed.
 */
class CloudBuildSyncTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val pushedSha = "9a0af09a1b2c3d4e5f60718293a4b5c6d7e8f901"
    private val otherSha = "cd01107000000000000000000000000000000000"

    private class MemoryStorage : CloudBuildStorage {
        private val data = linkedMapOf<String, String>()
        override fun get(key: String): String? = data[key]
        override fun put(key: String, value: String) { data[key] = value }
        override fun remove(key: String) { data.remove(key) }
        override fun keys(): Set<String> = data.keys.toSet()
    }

    private fun fakeApkZipBytes(): ByteArray {
        val apkBytes = ByteArrayOutputStream().use { apkOut ->
            ZipOutputStream(apkOut).use { zip ->
                zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zip.write("<manifest/>".toByteArray())
                zip.closeEntry()
            }
            apkOut.toByteArray()
        }
        return ByteArrayOutputStream().use { outer ->
            ZipOutputStream(outer).use { zip ->
                zip.putNextEntry(ZipEntry("app-debug.apk"))
                zip.write(apkBytes)
                zip.closeEntry()
            }
            outer.toByteArray()
        }
    }

    private fun workspace(): File {
        val dir = tempFolder.newFolder()
        File(dir, "settings.gradle.kts").writeText("rootProject.name = \"Demo\"\ninclude(\":app\")\n")
        File(dir, ".github/workflows/android-build.yml").apply {
            parentFile?.mkdirs()
            writeText(
                "name: Build\non:\n  push:\n    branches: [main]\njobs:\n  build:\n    steps:\n      - run: ./gradlew assembleDebug\n",
            )
        }
        return dir
    }

    private fun run(
        id: Long,
        sha: String = pushedSha,
        status: String = "completed",
        conclusion: String? = "success",
    ) = GitHubWorkflowRun(
        id = id,
        workflowId = 77L,
        runNumber = id.toInt(),
        headSha = sha,
        status = status,
        conclusion = conclusion,
        htmlUrl = "https://github.com/demo/app/actions/runs/$id",
    )

    private fun repository() = ProjectRepository(
        projectId = "proj-sync",
        fullName = "demo/app",
        htmlUrl = "https://github.com/demo/app",
        cloneUrl = "https://github.com/demo/app.git",
        defaultBranch = "main",
        lastPushedSha = pushedSha,
    )

    private fun engine(
        store: CloudBuildStore,
        runs: () -> List<GitHubWorkflowRun>,
        artifacts: List<GitHubArtifact> = emptyList(),
        artifactBytes: ByteArray = ByteArray(0),
        downloadOverride: ((String) -> ByteArray)? = null,
    ): CloudBuildEngine {
        var observedRun: GitHubWorkflowRun? = null
        var observedRepository = ""
        val api = object : GitHubApi {
            override fun account(token: String) = "tester"
            override fun createRepository(token: String, name: String, private: Boolean, description: String) =
                error("unused")
            override fun repository(token: String, fullName: String) = null
            override fun workflowId(token: String, fullName: String, workflowPath: String) = 77L
            override fun workflowRuns(token: String, fullName: String, workflowId: Long?, headSha: String) =
                emptyList<GitHubWorkflowRun>()
            override fun latestWorkflowRuns(token: String, fullName: String, workflowId: Long?, branch: String?) =
                runs()
            override fun workflowRun(token: String, fullName: String, runId: Long) = error("unused")
            override fun jobs(token: String, fullName: String, runId: Long) = emptyList<GitHubWorkflowJob>()
            override fun jobLog(token: String, fullName: String, jobId: Long) = ""
            override fun artifacts(token: String, fullName: String, runId: Long): List<GitHubArtifact> {
                observedRepository = fullName
                observedRun = runs().firstOrNull { it.id == runId }
                return artifacts
            }
            override fun downloadArtifact(token: String, downloadUrl: String) =
                downloadOverride?.invoke(downloadUrl)
                    ?: verifiedArtifactFixture(artifactBytes, observedRepository, requireNotNull(observedRun))
        }
        return CloudBuildEngine(
            api = api,
            apkIdentityVerifier = testApkIdentityVerifier,
            tokenProvider = object : GitHubTokenProvider { override fun token() = "tok" },
            store = store,
            publisherFactory = { r, g -> ProjectPublisher(r, g, GitRunner { _, _, _, _ -> GitCommandResult(0, "") }) },
        )
    }

    @Test
    fun passiveFilesPushFollowsOnlyMatchingBranchAndShaWithoutWritingStore() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        val repo = repository()
        val initial = FilesPushBuildTracking.begin(repo, null)
        store.saveRecord(initial)
        var runs = listOf(
            run(id = 600, sha = otherSha, status = "in_progress", conclusion = null).copy(headBranch = "main"),
            run(id = 601, status = "in_progress", conclusion = null).copy(headBranch = "feature"),
        )
        val engine = engine(store, runs = { runs })
        val root = workspace()
        val waiting = engine.syncLatestRun("proj-sync", repo, root, persist = false)
        assertEquals(CloudBuildStatus.WAITING_FOR_ACTIONS, waiting?.status)
        assertNull(waiting?.runId)
        runs = runs + run(id = 602, status = "in_progress", conclusion = null).copy(headBranch = "main")
        assertEquals(CloudBuildStatus.BUILDING_APK, engine.syncLatestRun("proj-sync", repo, root, persist = false)?.status)
        runs = listOf(run(id = 602, status = "completed", conclusion = "failure").copy(headBranch = "main"))
        val failed = engine.syncLatestRun("proj-sync", repo, root, persist = false)
        assertEquals(CloudBuildStatus.FAILED, failed?.status)
        assertEquals(602L, failed?.runId)
        assertEquals(initial, store.loadRecord("proj-sync"))
    }

    @Test
    fun passiveFilesPushKeepsExistingApkAndVerifiesNewArtifact() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        val repo = repository()
        val initial = FilesPushBuildTracking.begin(repo, null)
        store.saveRecord(initial)
        val root = workspace()
        val oldApk = File(root, "apk/app-debug.apk").apply {
            requireNotNull(parentFile).mkdirs()
            writeText("existing build")
        }
        val apkZip = fakeApkZipBytes()
        val engine = engine(
            store,
            runs = { listOf(run(id = 640).copy(headBranch = "main")) },
            artifacts = listOf(GitHubArtifact(7L, "orqen-apk-640", apkZip.size.toLong(), "https://example.invalid/a")),
            artifactBytes = apkZip,
        )
        val verified = engine.syncLatestRun("proj-sync", repo, root, persist = false)
        assertEquals(CloudBuildStatus.SUCCEEDED, verified?.status)
        assertEquals("existing build", oldApk.readText())
        assertTrue(requireNotNull(verified).apkFileExists)
        assertNotNull(verified.apkProof)
        assertEquals(initial, store.loadRecord("proj-sync"))
    }

    @Test
    fun workflowPermissionBlockIsNotReplacedByAnOlderSuccessfulRun() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        val exception = WorkflowWritePermissionException()
        val previous = CloudBuildRecord(
            projectId = "proj-sync",
            status = CloudBuildStatus.BLOCKED,
            message = exception.message,
            lastError = exception.message,
            messageKey = CloudMessageKey.PUSHING_TO_REPOSITORY,
        )
        store.saveRecord(previous)
        val engine = engine(store, runs = { error("A blocked push has no run to refresh") })
        val record = engine.syncLatestRun("proj-sync", repository(), workspace())
        assertTrue(record?.isWorkflowPermissionBlocked == true)
        assertNull(record?.runId)
        assertEquals(CloudBuildStatus.BLOCKED, record?.status)
    }

    @Test
    fun `a branch fallback never misattributes another commit`() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        val engine = engine(
            store = store,
            runs = {
                listOf(
                    run(id = 500, sha = otherSha, status = "in_progress", conclusion = null),
                    run(id = 490, sha = otherSha, conclusion = "success"),
                )
            },
        )

        val synced = engine.syncLatestRun("proj-sync", repository(), workspace())

        assertNotNull(synced)
        assertEquals(CloudBuildStatus.WAITING_FOR_ACTIONS, synced!!.status)
        assertEquals(pushedSha, synced.headSha)
        assertNull(synced.runId)
    }

    @Test
    fun `a failed build for this commit reports the failure and not an older success`() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        val apkZip = fakeApkZipBytes()
        val engine = engine(
            store = store,
            runs = {
                listOf(
                    run(id = 600, sha = otherSha, conclusion = "success"),
                    run(id = 590, conclusion = "failure"),
                )
            },
            artifacts = listOf(
                GitHubArtifact(99L, "orqen-debug-apk", apkZip.size.toLong(), "https://example.invalid/a"),
            ),
            artifactBytes = apkZip,
        )

        val synced = engine.syncLatestRun("proj-sync", repository(), workspace())

        assertEquals(CloudBuildStatus.FAILED, synced!!.status)
        assertEquals(590L, synced.runId)
        assertNull("A failed build must not expose an APK", synced.apkPath)
    }

    @Test
    fun `success is only claimed once the apk is really on disk`() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        val apkZip = fakeApkZipBytes()
        val engine = engine(
            store = store,
            runs = { listOf(run(id = 700)) },
            artifacts = listOf(
                GitHubArtifact(99L, "orqen-debug-apk", apkZip.size.toLong(), "https://example.invalid/a"),
            ),
            artifactBytes = apkZip,
        )

        val synced = engine.syncLatestRun("proj-sync", repository(), workspace())

        assertEquals(CloudBuildStatus.SUCCEEDED, synced!!.status)
        assertNotNull(synced.apkPath)
        assertTrue(File(synced.apkPath!!).isFile)
        assertTrue(synced.apkFileExists)
    }

    @Test
    fun `a successful build whose artifact is not ready stays in the download step`() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        // GitHub reports success but publishes no artifact yet.
        val engine = engine(store, runs = { listOf(run(id = 800)) }, artifacts = emptyList())

        val synced = engine.syncLatestRun("proj-sync", repository(), workspace())

        assertEquals(CloudBuildStatus.DOWNLOADING_APK, synced!!.status)
        assertTrue("The card must stay actionable while the artifact is missing", synced.status.isActive)
        assertNull(synced.apkPath)
        assertNotNull(synced.lastError)
        assertEquals(800L, synced.runId)
    }

    @Test
    fun `rerun selects current verified artifact despite higher ranked stale artifact`() = runBlocking {
        val apk = fakeApkZipBytes()
        val currentAttempt = run(id = 851).copy(runAttempt = 2)
        val old = GitHubArtifact(99L, "orqen-debug-apk", apk.size.toLong() + 1, "https://example.invalid/old")
        val current = GitHubArtifact(98L, "custom-apk-legacy-name", apk.size.toLong(), "https://example.invalid/current")
        val downloads = mutableListOf<String>()
        val engine = engine(CloudBuildStore(MemoryStorage()), runs = { listOf(currentAttempt) },
            artifacts = listOf(old, current), downloadOverride = { url ->
                downloads += url
                val attempt = if (url == old.archiveDownloadUrl) currentAttempt.copy(runAttempt = 1) else currentAttempt
                verifiedArtifactFixture(apk, "demo/app", attempt)
            })
        val synced = engine.syncLatestRun("proj-sync", repository(), workspace())!!
        assertEquals(listOf(old.archiveDownloadUrl, current.archiveDownloadUrl), downloads)
        assertEquals(CloudBuildStatus.SUCCEEDED, synced.status)
        assertEquals(2, synced.apkProof?.runAttempt)
        assertEquals(current.id, synced.apkProof?.artifactId)
    }

    @Test
    fun `a forbidden artifact download is a permission error not a missing file`() = runBlocking {
        val target = GitHubArtifact(99L, "orqen-apk", 100, "https://example.invalid/a")
        val engine = engine(CloudBuildStore(MemoryStorage()), runs = { listOf(run(852)) },
            artifacts = listOf(target), downloadOverride = {
                throw GitHubApiException(403, "Resource not accessible by integration")
            })
        val synced = engine.syncLatestRun("proj-sync", repository(), workspace())!!
        assertEquals(CloudBuildStatus.BLOCKED, synced.status)
        assertTrue(synced.syncError.orEmpty().contains("403"))
        assertNull(synced.apkProof)
        assertNull(synced.apkPath)
    }

    @Test
    fun `the download step retries the same run instead of rebuilding`() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        val apkZip = fakeApkZipBytes()
        var ready = false
        val api = object : GitHubApi {
            override fun account(token: String) = "tester"
            override fun createRepository(token: String, name: String, private: Boolean, description: String) =
                error("unused")
            override fun repository(token: String, fullName: String) = null
            override fun workflowId(token: String, fullName: String, workflowPath: String) = 77L
            override fun workflowRuns(token: String, fullName: String, workflowId: Long?, headSha: String) =
                emptyList<GitHubWorkflowRun>()
            override fun latestWorkflowRuns(token: String, fullName: String, workflowId: Long?, branch: String?) =
                listOf(run(id = 900))
            override fun workflowRun(token: String, fullName: String, runId: Long) = error("unused")
            override fun jobs(token: String, fullName: String, runId: Long) = emptyList<GitHubWorkflowJob>()
            override fun jobLog(token: String, fullName: String, jobId: Long) = ""
            override fun artifacts(token: String, fullName: String, runId: Long) =
                if (ready) {
                    listOf(GitHubArtifact(5L, "orqen-debug-apk", apkZip.size.toLong(), "https://example.invalid/a"))
                } else {
                    emptyList()
                }
            override fun downloadArtifact(token: String, downloadUrl: String) =
                verifiedArtifactFixture(apkZip, "demo/app", run(id = 900))
        }
        val engine = CloudBuildEngine(
            api = api,
            apkIdentityVerifier = testApkIdentityVerifier,
            tokenProvider = object : GitHubTokenProvider { override fun token() = "tok" },
            store = store,
            publisherFactory = { r, g -> ProjectPublisher(r, g, GitRunner { _, _, _, _ -> GitCommandResult(0, "") }) },
        )
        val repo = repository()
        val root = workspace()

        val first = engine.syncLatestRun("proj-sync", repo, root)
        assertEquals(CloudBuildStatus.DOWNLOADING_APK, first!!.status)
        assertEquals(900L, first.runId)

        ready = true
        val second = engine.syncLatestRun("proj-sync", repo, root)
        assertEquals(CloudBuildStatus.SUCCEEDED, second!!.status)
        assertEquals("The same run must be downloaded, not a rebuild", 900L, second.runId)
    }

    @Test
    fun `a github api failure is recorded instead of pretending the build is alive`() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        store.saveRecord(
            CloudBuildRecord(
                projectId = "proj-sync",
                status = CloudBuildStatus.BUILDING_APK,
                runId = 410L,
                headSha = pushedSha,
                updatedAtMillis = 1_000L,
            ),
        )
        val api = object : GitHubApi {
            override fun account(token: String) = "tester"
            override fun createRepository(token: String, name: String, private: Boolean, description: String) =
                error("unused")
            override fun repository(token: String, fullName: String) = null
            override fun workflowId(token: String, fullName: String, workflowPath: String) = 77L
            override fun workflowRuns(token: String, fullName: String, workflowId: Long?, headSha: String) =
                emptyList<GitHubWorkflowRun>()
            override fun latestWorkflowRuns(token: String, fullName: String, workflowId: Long?, branch: String?): List<GitHubWorkflowRun> =
                throw GitHubApiException(401, "Bad credentials")
            override fun workflowRun(token: String, fullName: String, runId: Long) = error("unused")
            override fun jobs(token: String, fullName: String, runId: Long) = emptyList<GitHubWorkflowJob>()
            override fun jobLog(token: String, fullName: String, jobId: Long) = ""
            override fun artifacts(token: String, fullName: String, runId: Long) = emptyList<GitHubArtifact>()
            override fun downloadArtifact(token: String, downloadUrl: String) = ByteArray(0)
        }
        val engine = CloudBuildEngine(
            api = api,
            apkIdentityVerifier = testApkIdentityVerifier,
            tokenProvider = object : GitHubTokenProvider { override fun token() = "tok" },
            store = store,
            publisherFactory = { r, g -> ProjectPublisher(r, g, GitRunner { _, _, _, _ -> GitCommandResult(0, "") }) },
        )

        val synced = engine.syncLatestRun("proj-sync", repository(), workspace())

        assertNotNull(synced)
        assertTrue("The card must know the status is unconfirmed", synced!!.syncIsStale)
        assertTrue(synced.syncError!!.contains("401"))
        assertEquals(1, synced.syncRetryCount)
        assertTrue("A failed poll still records when it happened", synced.lastPollAtMillis > 0L)
        assertEquals(0L, synced.lastSuccessfulSyncAtMillis)
    }

    @Test
    fun `a successful poll clears the previous sync error`() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        store.saveRecord(
            CloudBuildRecord(
                projectId = "proj-sync",
                status = CloudBuildStatus.BUILDING_APK,
                runId = 410L,
                headSha = pushedSha,
                syncError = "old failure",
                syncRetryCount = 3,
                updatedAtMillis = 1_000L,
            ),
        )
        val engine = engine(store, runs = { listOf(run(id = 1_000, status = "in_progress", conclusion = null)) })

        val synced = engine.syncLatestRun("proj-sync", repository(), workspace())

        assertEquals(CloudBuildStatus.BUILDING_APK, synced!!.status)
        assertNull(synced.syncError)
        assertFalse(synced.syncIsStale)
        assertEquals(0, synced.syncRetryCount)
        assertTrue(synced.lastSuccessfulSyncAtMillis > 0L)
    }

    @Test
    fun `a verified apk is not downloaded again for the same run`() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        val root = workspace()
        val apkZip = fakeApkZipBytes()
        var downloads = 0
        val api = object : GitHubApi {
            override fun account(token: String) = "tester"
            override fun createRepository(token: String, name: String, private: Boolean, description: String) =
                error("unused")
            override fun repository(token: String, fullName: String) = null
            override fun workflowId(token: String, fullName: String, workflowPath: String) = 77L
            override fun workflowRuns(token: String, fullName: String, workflowId: Long?, headSha: String) =
                emptyList<GitHubWorkflowRun>()
            override fun latestWorkflowRuns(token: String, fullName: String, workflowId: Long?, branch: String?) =
                listOf(run(id = 1_100))
            override fun workflowRun(token: String, fullName: String, runId: Long) = error("unused")
            override fun jobs(token: String, fullName: String, runId: Long) = emptyList<GitHubWorkflowJob>()
            override fun jobLog(token: String, fullName: String, jobId: Long) = ""
            override fun artifacts(token: String, fullName: String, runId: Long) = listOf(
                GitHubArtifact(7L, "orqen-debug-apk", apkZip.size.toLong(), "https://example.invalid/a"),
            )
            override fun downloadArtifact(token: String, downloadUrl: String): ByteArray {
                downloads += 1
                return verifiedArtifactFixture(apkZip, "demo/app", run(id = 1_100))
            }
        }
        val engine = CloudBuildEngine(
            api = api,
            apkIdentityVerifier = testApkIdentityVerifier,
            tokenProvider = object : GitHubTokenProvider { override fun token() = "tok" },
            store = store,
            publisherFactory = { r, g -> ProjectPublisher(r, g, GitRunner { _, _, _, _ -> GitCommandResult(0, "") }) },
        )
        val repo = repository()

        val first = engine.syncLatestRun("proj-sync", repo, root)
        assertEquals(CloudBuildStatus.SUCCEEDED, first!!.status)
        assertEquals(1, downloads)

        val second = engine.syncLatestRun("proj-sync", repo, root)
        assertEquals(CloudBuildStatus.SUCCEEDED, second!!.status)
        assertEquals("A verified APK for the same run must not be fetched again", 1, downloads)
    }

    @Test
    fun `the previous apk survives a failed download`() = runBlocking {
        val store = CloudBuildStore(MemoryStorage())
        val root = workspace()
        val apkZip = fakeApkZipBytes()
        var failDownload = false
        var currentRunId = 1_200L
        val api = object : GitHubApi {
            override fun account(token: String) = "tester"
            override fun createRepository(token: String, name: String, private: Boolean, description: String) =
                error("unused")
            override fun repository(token: String, fullName: String) = null
            override fun workflowId(token: String, fullName: String, workflowPath: String) = 77L
            override fun workflowRuns(token: String, fullName: String, workflowId: Long?, headSha: String) =
                emptyList<GitHubWorkflowRun>()
            override fun latestWorkflowRuns(token: String, fullName: String, workflowId: Long?, branch: String?) =
                listOf(run(id = currentRunId))
            override fun workflowRun(token: String, fullName: String, runId: Long) = error("unused")
            override fun jobs(token: String, fullName: String, runId: Long) = emptyList<GitHubWorkflowJob>()
            override fun jobLog(token: String, fullName: String, jobId: Long) = ""
            override fun artifacts(token: String, fullName: String, runId: Long) = listOf(
                GitHubArtifact(8L, "orqen-debug-apk", apkZip.size.toLong(), "https://example.invalid/a"),
            )
            override fun downloadArtifact(token: String, downloadUrl: String): ByteArray {
                if (failDownload) throw java.io.IOException("network down")
                return verifiedArtifactFixture(apkZip, "demo/app", run(id = currentRunId))
            }
        }
        val engine = CloudBuildEngine(
            api = api,
            apkIdentityVerifier = testApkIdentityVerifier,
            tokenProvider = object : GitHubTokenProvider { override fun token() = "tok" },
            store = store,
            publisherFactory = { r, g -> ProjectPublisher(r, g, GitRunner { _, _, _, _ -> GitCommandResult(0, "") }) },
        )
        val repo = repository()

        val first = engine.syncLatestRun("proj-sync", repo, root)
        val installed = File(first!!.apkPath!!)
        assertTrue(installed.isFile)

        // A newer run appears and its download fails: the verified APK must stay intact.
        currentRunId = 1_300L
        failDownload = true
        val second = engine.syncLatestRun("proj-sync", repo, root)
        assertEquals(CloudBuildStatus.DOWNLOADING_APK, second!!.status)
        assertTrue("A failed download must not delete a working APK", installed.isFile)
    }
}
