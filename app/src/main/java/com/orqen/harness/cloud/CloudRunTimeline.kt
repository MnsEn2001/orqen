package com.orqen.harness.cloud

import java.time.Instant
import java.time.OffsetDateTime

data class CloudRunTimelineTarget(
    val projectId: String,
    val repository: String,
    val runId: Long,
    val expectedSha: String?,
    val expectedWorkflowId: Long? = null,
)

data class CloudRunTimeline(
    val run: GitHubWorkflowRun,
    val jobs: List<GitHubWorkflowJob>,
)

class CloudRunTimelineLoader(private val api: GitHubApi, private val tokens: GitHubTokenProvider) {
    fun load(target: CloudRunTimelineTarget): CloudRunTimeline {
        val token = tokens.token()
        val run = api.workflowRun(token, target.repository, target.runId)
        check(run.id == target.runId &&
            (target.expectedWorkflowId == null || run.workflowId == target.expectedWorkflowId) && (target.expectedSha == null ||
            target.expectedSha.equals(run.headSha, ignoreCase = true))) { "GitHub run did not match this build" }
        val jobs = api.jobsForAttempt(token, target.repository, run.id, run.runAttempt)
        return CloudRunTimeline(run, jobs.map { job -> job.copy(
            steps = if (job.steps.all { it.number > 0 }) job.steps.sortedBy { it.number } else job.steps,
        ) })
    }
}

enum class WorkflowRowStatus { PASSED, RUNNING, QUEUED, FAILED, SKIPPED, CANCELLED, UNKNOWN }

fun workflowRowStatus(status: String, conclusion: String?): WorkflowRowStatus {
    return when (status.lowercase()) {
        "in_progress" -> WorkflowRowStatus.RUNNING
        "queued", "waiting", "requested", "pending" -> WorkflowRowStatus.QUEUED
        "completed" -> when (conclusion?.lowercase()) {
            "success" -> WorkflowRowStatus.PASSED
            "skipped", "neutral" -> WorkflowRowStatus.SKIPPED
            "cancelled", "canceled", "stale" -> WorkflowRowStatus.CANCELLED
            "failure", "timed_out", "action_required", "startup_failure" -> WorkflowRowStatus.FAILED
            else -> WorkflowRowStatus.UNKNOWN
        }
        else -> WorkflowRowStatus.UNKNOWN
    }
}

fun workflowElapsedSeconds(status: WorkflowRowStatus, startedAt: String?, endedAt: String?, now: Long): Long? {
    if (status == WorkflowRowStatus.QUEUED || status == WorkflowRowStatus.SKIPPED || status == WorkflowRowStatus.UNKNOWN) return null
    val start = workflowTimestamp(startedAt) ?: return null
    val end = if (status == WorkflowRowStatus.RUNNING) now else workflowTimestamp(endedAt) ?: return null
    return (end - start).coerceAtLeast(0) / 1000L
}

private fun workflowTimestamp(raw: String?): Long? {
    if (raw.isNullOrBlank()) return null
    return runCatching { Instant.parse(raw).toEpochMilli() }.getOrElse {
        runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull()
    }
}

/** Formats the full snapshot, including rows outside the viewport, without loading raw logs. */
internal fun formatCloudRunReport(
    timeline: CloudRunTimeline?,
    target: CloudRunTimelineTarget?,
    title: String,
    notices: List<String>,
    runHeader: (GitHubWorkflowRun, WorkflowRowStatus) -> String,
    rowStatus: (WorkflowRowStatus, String?, String?) -> String,
    unnamed: String,
): String = buildString {
    fun oneLine(text: String): String = text.replace(Regex("[\\r\\n]+"), " ").trim()
    fun displayName(text: String): String = oneLine(text).ifBlank { unnamed }
    val run = timeline?.run
    appendLine(displayName(title))
    if (run != null) appendLine(runHeader(run, workflowRowStatus(run.status, run.conclusion)))
    if (target != null) {
        appendLine(displayName(target.repository))
        appendLine("https://github.com/${target.repository}/actions/runs/${target.runId}" +
            (run?.runAttempt?.let { "/attempts/$it" } ?: ""))
    }
    (run?.headSha ?: target?.expectedSha)?.takeIf { it.isNotBlank() }?.let { appendLine(oneLine(it)) }
    notices.filter { it.isNotBlank() }.distinct().forEach { appendLine(oneLine(it)) }
    timeline?.jobs?.forEach { job ->
        appendLine()
        val jobStatus = rowStatus(workflowRowStatus(job.status, job.conclusion), job.startedAt, job.completedAt)
        appendLine("${displayName(job.name)} · $jobStatus")
        job.steps.forEach { step ->
            val number = if (step.number > 0) "${step.number}. " else "• "
            val stepStatus = rowStatus(workflowRowStatus(step.status, step.conclusion), step.startedAt, step.completedAt)
            appendLine("  $number${displayName(step.name)} · $stepStatus")
        }
    }
}.trimEnd()
