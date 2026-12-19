package com.orqen.harness.cloud

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudRunReportTest {
    private val run = GitHubWorkflowRun(
        id = 77L, workflowId = 31L, runNumber = 8, headSha = "a".repeat(40),
        status = "in_progress", conclusion = null, htmlUrl = "https://untrusted.invalid",
        runAttempt = 2,
    )
    private val target = CloudRunTimelineTarget("project", "owner/project", 77, run.headSha)

    private fun report(timeline: CloudRunTimeline?, notices: List<String> = emptyList()) =
        formatCloudRunReport(
            timeline, target, "Android Build", notices,
            runHeader = { item, status -> "#${item.runNumber} : ${item.runAttempt} : $status" },
            rowStatus = { status, _, _ -> status.name },
            unnamed = "Unknown",
        )

    @Test fun includesEveryJobAndStepInOrderWithExactAttemptAndStatuses() {
        val steps = (1..80).map { GitHubJobStep("Step $it", "completed", "success", it) } +
            listOf(
                GitHubJobStep("Compile Kotlin", "completed", "failure", 81),
                GitHubJobStep("Log\nanalyzer", "in_progress", null, 82),
                GitHubJobStep("Assemble APK", "completed", "skipped", 83),
                GitHubJobStep("Publish", "queued", null, 84),
                GitHubJobStep("Cleanup", "completed", "cancelled", 85),
            )
        val result = report(CloudRunTimeline(run, listOf(
            GitHubWorkflowJob(1, "Unit tests", "completed", "failure", steps = steps),
            GitHubWorkflowJob(2, "Report", "in_progress", null),
        )))
        assertTrue(result.startsWith("Android Build\n#8 : 2 : RUNNING"))
        assertTrue(result.contains("https://github.com/owner/project/actions/runs/77/attempts/2"))
        assertTrue(result.contains(run.headSha))
        assertTrue(result.contains("Unit tests · FAILED"))
        assertTrue(result.contains("1. Step 1 · PASSED"))
        assertTrue(result.contains("80. Step 80 · PASSED"))
        assertTrue(result.contains("81. Compile Kotlin · FAILED"))
        assertTrue(result.contains("82. Log analyzer · RUNNING"))
        assertTrue(result.contains("83. Assemble APK · SKIPPED"))
        assertTrue(result.contains("84. Publish · QUEUED"))
        assertTrue(result.contains("85. Cleanup · CANCELLED"))
        assertTrue(result.endsWith("Report · RUNNING"))
        assertFalse(result.contains("untrusted.invalid"))
    }

    @Test fun missingSnapshotStillExportsVisibleStatusWithoutInventingAttemptOrResults() {
        val result = report(null, listOf("Blocked", "GitHub Actions access is required"))
        assertTrue(result.contains("Blocked\nGitHub Actions access is required"))
        assertFalse(result.contains("/attempts/"))
        assertFalse(result.contains("FAILED"))
    }
}
