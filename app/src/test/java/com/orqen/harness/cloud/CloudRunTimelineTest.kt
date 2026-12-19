package com.orqen.harness.cloud

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class CloudRunTimelineTest {
    private val started = "2026-12-12T22:02:01Z"
    private val finished = "2026-12-12T22:02:09Z"
    private val now = Instant.parse("2026-12-12T22:03:03Z").toEpochMilli()

    @Test fun mapsOnlyReportedStatuses() {
        assertEquals(WorkflowRowStatus.PASSED, workflowRowStatus("completed", "success"))
        assertEquals(WorkflowRowStatus.FAILED, workflowRowStatus("completed", "timed_out"))
        assertEquals(WorkflowRowStatus.CANCELLED, workflowRowStatus("completed", "cancelled"))
        assertEquals(WorkflowRowStatus.SKIPPED, workflowRowStatus("completed", "skipped"))
        assertEquals(WorkflowRowStatus.QUEUED, workflowRowStatus("pending", null))
        assertEquals(WorkflowRowStatus.RUNNING, workflowRowStatus("in_progress", null))
        assertEquals(WorkflowRowStatus.UNKNOWN, workflowRowStatus("completed", null))
    }

    @Test fun ticksWhileRunningButNeverCountsQueuedOrChangesFinalDuration() {
        assertEquals(62L, workflowElapsedSeconds(WorkflowRowStatus.RUNNING, started, null, now))
        assertEquals(63L, workflowElapsedSeconds(WorkflowRowStatus.RUNNING, started, null, now + 1_000))
        assertEquals(8L, workflowElapsedSeconds(WorkflowRowStatus.PASSED, started, finished, now))
        assertEquals(8L, workflowElapsedSeconds(WorkflowRowStatus.FAILED, "2026-12-12T14:02:01-08:00", finished, now + 5_000))
        assertNull(workflowElapsedSeconds(WorkflowRowStatus.QUEUED, started, null, now))
        assertNull(workflowElapsedSeconds(WorkflowRowStatus.PASSED, started, null, now))
        assertNull(workflowElapsedSeconds(WorkflowRowStatus.RUNNING, "bad date", null, now))
    }

    @Test fun loadsExactRunAttemptAndOrdersRealSteps() {
        var requestedAttempt = 0
        val api = object : GitHubApi by GitHubRestApi() {
            override fun workflowRun(token: String, fullName: String, runId: Long): GitHubWorkflowRun {
                assertEquals("owner/fixture", fullName)
                assertEquals(77L, runId)
                return GitHubWorkflowRun(77, 6, 12, "head", "in_progress", null, "", runAttempt = 2)
            }
            override fun jobsForAttempt(token: String, fullName: String, runId: Long, attempt: Int): List<GitHubWorkflowJob> {
                requestedAttempt = attempt
                return listOf(GitHubWorkflowJob(88, "Build APK", "in_progress", null, steps = listOf(
                    GitHubJobStep("Build", "queued", null, 3),
                    GitHubJobStep("Start", "completed", "success", 1, started, finished),
                    GitHubJobStep("Test", "in_progress", null, 2, finished),
                )))
            }
        }
        val target = CloudRunTimelineTarget("project", "owner/fixture", 77, "head")
        val loader = CloudRunTimelineLoader(api, GitHubCliTokenProvider { 0 to "fixture-token" })
        val timeline = loader.load(target)
        assertEquals(2, requestedAttempt)
        assertEquals(listOf("Start", "Test", "Build"), timeline.jobs.single().steps.map { it.name })
        assertTrue(runCatching { loader.load(target.copy(expectedSha = "another-head")) }.isFailure)
        assertTrue(runCatching { loader.load(target.copy(expectedWorkflowId = 70L)) }.isFailure)
        assertEquals(77L, loader.load(target.copy(expectedWorkflowId = 6L)).run.id)
    }
}
