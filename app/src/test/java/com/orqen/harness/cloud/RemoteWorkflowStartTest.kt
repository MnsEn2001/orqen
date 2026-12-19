package com.orqen.harness.cloud

import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RemoteWorkflowStartTest {
    private val sha = "a".repeat(40)
    private val repo = ProjectRepository("p", "owner/repo", "https://github.com/owner/repo",
        "https://github.com/owner/repo.git", lastPushedSha = sha)
    private val data = mutableMapOf<String, String>()
    private val storage = object : CloudBuildStorage {
        override fun get(key: String) = data[key]
        override fun put(key: String, value: String) { data[key] = value }
        override fun remove(key: String) { data.remove(key) }
        override fun keys(): Set<String> = data.keys
    }
    private var runs = emptyList<GitHubWorkflowRun>()
    private var head = sha
    private var dispatches = 0
    private var failure: Exception? = null
    private val unsupported = Proxy.newProxyInstance(GitHubApi::class.java.classLoader,
        arrayOf(GitHubApi::class.java)) { _, method, _ -> error(method.name) } as GitHubApi
    private val api = object : GitHubApi by unsupported {
        override fun branchHead(token: String, fullName: String, branch: String) = head
        override fun workflowRuns(token: String, fullName: String, workflowId: Long?, headSha: String) = runs
        override fun dispatchTrackedWorkflow(token: String, fullName: String, workflowId: Long, ref: String): Long {
            dispatches++
            failure?.let { throw it }
            return 123L
        }
    }

    @Test fun exactPushRunWinsWithoutDispatch() = runBlocking {
        runs = listOf(GitHubWorkflowRun(92, 11, 1, sha, "queued", null, "https://github.com/owner/repo/actions/runs/92"))
        val result = RemoteWorkflowStart(api, CloudBuildStore(storage)).start("fixture", repo, 11) { sha }
        assertEquals(92L, result.runId)
        assertEquals(0, dispatches)
    }

    @Test fun changedRemoteOrLocalRevisionNeverTriggersWorkflow() = runBlocking {
        val starter = RemoteWorkflowStart(api, CloudBuildStore(storage))
        assertNotNull(starter.start("fixture", repo, 11) { "c".repeat(40) }.blocker)
        head = "b".repeat(40)
        assertNotNull(starter.start("fixture", repo, 11) { sha }.blocker)
        assertEquals(0, dispatches)
    }

    @Test fun acceptedDispatchCannotRepeatAfterRecreatingEngine() = runBlocking {
        assertEquals(123L, RemoteWorkflowStart(api, CloudBuildStore(storage)).start("fixture", repo, 11) { sha }.runId)
        assertEquals(RemoteExecutionBlocker.CHECK_STATUS,
            RemoteWorkflowStart(api, CloudBuildStore(storage)).start("fixture", repo.copy(projectId = "different"), 11) { sha }.blocker)
        assertEquals(1, dispatches)
    }

    @Test fun account422IsExternalAndCanBeRetriedAfterRemediation() = runBlocking {
        val starter = RemoteWorkflowStart(api, CloudBuildStore(storage))
        failure = GitHubApiException(422, "Actions has been disabled for this user.")
        assertEquals(RemoteExecutionBlocker.ACTIONS_DISABLED, starter.start("fixture", repo, 11) { sha }.blocker)
        failure = null
        assertEquals(123L, starter.start("fixture", repo, 11) { sha }.runId)
        assertEquals(2, dispatches)
    }

    @Test fun unknownOutcomeRetainsDispatchFence() = runBlocking {
        val starter = RemoteWorkflowStart(api, CloudBuildStore(storage))
        failure = IllegalStateException("connection dropped after dispatch")
        assertTrue(runCatching { starter.start("fixture", repo, 11) { sha } }.isFailure)
        assertEquals(RemoteExecutionBlocker.CHECK_STATUS, starter.start("fixture", repo, 11) { sha }.blocker)
        assertEquals(1, dispatches)
    }
}
