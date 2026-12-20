package com.orqen.harness.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * The subset of the GitHub REST API Orqen needs for cloud builds.
 *
 * Kept behind an interface so the build engine can be unit tested without a
 * network connection.
 */
interface GitHubApi {
    fun account(token: String): String
    fun authorization(token: String): GitHubAuthorization = GitHubAuthorization(account(token), GitHubWorkflowAccess.UNKNOWN)
    fun createRepository(token: String, name: String, private: Boolean, description: String): GitHubRepositoryInfo
    fun repository(token: String, fullName: String): GitHubRepositoryInfo?
    /** Acknowledgement of deletion is true only after GitHub confirms HTTP 204. */
    fun deleteRepository(token: String, fullName: String): Boolean =
        throw GitHubApiException(405, "This GitHub client cannot delete repositories")
    fun branchHead(token: String, fullName: String, branch: String): String? = null

    fun dispatchTrackedWorkflow(token: String, fullName: String, workflowId: Long, ref: String): Long? {
        dispatchWorkflow(token, fullName, workflowId, ref)
        return null
    }
    fun workflowId(token: String, fullName: String, workflowPath: String): Long?
    fun workflowRuns(token: String, fullName: String, workflowId: Long?, headSha: String): List<GitHubWorkflowRun>
    fun latestWorkflowRuns(token: String, fullName: String, workflowId: Long?, branch: String? = null): List<GitHubWorkflowRun> = emptyList()
    fun workflowRun(token: String, fullName: String, runId: Long): GitHubWorkflowRun
    fun jobs(token: String, fullName: String, runId: Long): List<GitHubWorkflowJob>
    fun jobsForAttempt(token: String, fullName: String, runId: Long, attempt: Int): List<GitHubWorkflowJob> =
        jobs(token, fullName, runId)
    fun jobLog(token: String, fullName: String, jobId: Long): String
    fun downloadRunAttemptLogs(token: String, fullName: String, runId: Long, attempt: Int, target: File): Boolean =
        throw StepLogUnavailable()
    fun failedStepLog(token: String, fullName: String, jobId: Long, stepNumber: Int): String? = null
    fun artifacts(token: String, fullName: String, runId: Long): List<GitHubArtifact>
    fun downloadArtifact(token: String, downloadUrl: String): ByteArray

    /**
     * Streams an artifact archive straight to [target] instead of materialising it in
     * memory. A release APK archive is tens of megabytes, so the in-memory path can
     * exhaust the heap on a low-end phone.
     *
     * The default keeps older clients working; [GitHubApiClient] overrides it with a
     * real streamed copy.
     */
    fun downloadArtifactToFile(token: String, downloadUrl: String, target: File): Boolean {
        val bytes = downloadArtifact(token, downloadUrl)
        target.parentFile?.mkdirs()
        target.writeBytes(bytes)
        return target.length() > 0L
    }

    /**
     * Starts a `workflow_dispatch` run for [workflowId] on [ref].
     *
     * Used when a push does not queue a run by itself — because the workflow filters
     * on paths, or because only `workflow_dispatch` is enabled — so "Build APK" still
     * starts a build instead of waiting for a run that never appears.
     */
    fun rerunWorkflow(token: String, fullName: String, runId: Long) {
        throw GitHubApiException(0, "GitHub Actions retry is unavailable")
    }

    fun rerunSigningJob(token: String, fullName: String, jobId: Long) {
        throw GitHubApiException(0, "GitHub Actions retry is unavailable")
    }

    fun dispatchWorkflow(token: String, fullName: String, workflowId: Long, ref: String) {
        throw GitHubApiException(0, "This GitHub client cannot dispatch workflows")
    }
}

/** Supplies the authenticated GitHub token. Tokens are never persisted by Orqen. */
interface GitHubTokenProvider {
    /** Returns a non-blank token or throws with a user-facing message. */
    fun token(): String
}

class GitHubRestApi(
    private val apiBase: String = "https://api.github.com",
    private val userAgent: String = "Orqen-Android",
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 45_000,
) : GitHubApi {

    override fun account(token: String): String {
        val json = getJson("$apiBase/user", token)
        return json.optString("login").ifBlank {
            throw GitHubApiException(0, "GitHub did not return an account login")
        }
    }

    override fun authorization(token: String): GitHubAuthorization {
        var scopes: String? = null
        val json = requestJson("$apiBase/user", token, "GET", onSuccess = {
            scopes = it.getHeaderField("X-OAuth-Scopes")
        })
        val login = json.optString("login").ifBlank {
            throw GitHubApiException(0, "GitHub did not return an account login")
        }
        return GitHubAuthorization(
            login, GitHubAuthorizationPolicy.workflowAccess(scopes), GitHubAuthorizationPolicy.deletionScope(scopes),
        )
    }

    override fun createRepository(
        token: String,
        name: String,
        private: Boolean,
        description: String,
    ): GitHubRepositoryInfo {
        val body = JSONObject().apply {
            put("name", name)
            put("private", private)
            put("description", description)
            put("auto_init", false)
            put("has_issues", false)
            put("has_wiki", false)
            put("has_projects", false)
        }
        val json = requestJson(
            endpoint = "$apiBase/user/repos",
            token = token,
            method = "POST",
            body = body.toString().toByteArray(),
        )
        return json.toRepositoryInfo()
    }

    override fun repository(token: String, fullName: String): GitHubRepositoryInfo? = try {
        getJson("$apiBase/repos/${encodePath(fullName)}", token).toRepositoryInfo()
    } catch (error: GitHubApiException) {
        if (error.notFound) null else throw error
    }

    override fun deleteRepository(token: String, fullName: String): Boolean {
        val connection = open("$apiBase/repos/${encodePath(fullName)}", token, redirect = false)
        connection.requestMethod = "DELETE"
        try {
            val code = connection.responseCode
            if (code == 204) return true
            if (code !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readLine()?.take(500) }.orEmpty()
                throw errorFor(code, detail)
            }
            return false
        } finally {
            connection.disconnect()
        }
    }

    override fun workflowId(token: String, fullName: String, workflowPath: String): Long? {
        val json = getJson("$apiBase/repos/${encodePath(fullName)}/actions/workflows?per_page=100", token)
        val workflows = json.optJSONArray("workflows") ?: return null
        for (index in 0 until workflows.length()) {
            val workflow = workflows.optJSONObject(index) ?: continue
            if (workflow.optString("path") == workflowPath) {
                return workflow.optLong("id").takeIf { it > 0L }
            }
        }
        return null
    }

    override fun workflowRuns(
        token: String,
        fullName: String,
        workflowId: Long?,
        headSha: String,
    ): List<GitHubWorkflowRun> {
        val endpoint = if (workflowId != null) {
            "$apiBase/repos/${encodePath(fullName)}/actions/workflows/$workflowId/runs?head_sha=$headSha&per_page=30"
        } else {
            "$apiBase/repos/${encodePath(fullName)}/actions/runs?head_sha=$headSha&per_page=30"
        }
        val json = getJson(endpoint, token)
        val runs = json.optJSONArray("workflow_runs") ?: return emptyList()
        return (0 until runs.length()).mapNotNull { index ->
            runCatching { runs.getJSONObject(index).toWorkflowRun() }.getOrNull()
        }.filter { it.headSha == headSha }
    }

    override fun latestWorkflowRuns(
        token: String,
        fullName: String,
        workflowId: Long?,
        branch: String?,
    ): List<GitHubWorkflowRun> {
        val branchParam = branch?.takeIf(String::isNotBlank)?.let { "&branch=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
        val endpoint = if (workflowId != null) {
            "$apiBase/repos/${encodePath(fullName)}/actions/workflows/$workflowId/runs?per_page=10$branchParam"
        } else {
            "$apiBase/repos/${encodePath(fullName)}/actions/runs?per_page=10$branchParam"
        }
        val json = getJson(endpoint, token)
        val runs = json.optJSONArray("workflow_runs") ?: return emptyList()
        return (0 until runs.length()).mapNotNull { index ->
            runCatching { runs.getJSONObject(index).toWorkflowRun() }.getOrNull()
        }
    }

    override fun workflowRun(token: String, fullName: String, runId: Long): GitHubWorkflowRun =
        getJson("$apiBase/repos/${encodePath(fullName)}/actions/runs/$runId", token).toWorkflowRun()

    override fun jobs(token: String, fullName: String, runId: Long): List<GitHubWorkflowJob> =
        readJobs(token, "$apiBase/repos/${encodePath(fullName)}/actions/runs/$runId/jobs")

    override fun jobsForAttempt(token: String, fullName: String, runId: Long, attempt: Int): List<GitHubWorkflowJob> =
        readJobs(token, "$apiBase/repos/${encodePath(fullName)}/actions/runs/$runId/attempts/$attempt/jobs")

    private fun readJobs(token: String, endpoint: String): List<GitHubWorkflowJob> {
        val result = linkedMapOf<Long, GitHubWorkflowJob>()
        for (page in 1..10) {
            val json = getJson("$endpoint?per_page=100&page=$page", token)
            val jobs = json.optJSONArray("jobs") ?: break
            for (index in 0 until jobs.length()) {
                val job = jobs.optJSONObject(index) ?: continue
                val id = job.optLong("id")
                if (id <= 0) continue
                result[id] = GitHubWorkflowJob(
                    id = id,
                    name = job.optString("name"),
                    status = job.optString("status"),
                    conclusion = job.optionalGitHubText("conclusion"),
                    startedAt = job.optionalGitHubText("started_at"),
                    completedAt = job.optionalGitHubText("completed_at"),
                    steps = job.optJSONArray("steps")?.let { steps ->
                        (0 until steps.length()).mapNotNull { stepIndex ->
                            steps.optJSONObject(stepIndex)?.let { step ->
                                GitHubJobStep(
                                    name = step.optString("name"),
                                    status = step.optString("status"),
                                    conclusion = step.optionalGitHubText("conclusion"),
                                    number = step.optInt("number", stepIndex + 1),
                                    startedAt = step.optionalGitHubText("started_at"),
                                    completedAt = step.optionalGitHubText("completed_at"),
                                )
                            }
                        }
                    }.orEmpty(),
                )
            }
            if (jobs.length() < 100 || result.size >= json.optInt("total_count", Int.MAX_VALUE)) break
        }
        return result.values.toList()
    }

    private fun JSONObject.optionalGitHubText(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf(String::isNotBlank)

    /**
     * Downloads a job's log. GitHub answers with a redirect to a short-lived blob
     * URL, so the Authorization header must not be forwarded to that host.
     */
    override fun jobLog(token: String, fullName: String, jobId: Long): String {
        val bytes = download("$apiBase/repos/${encodePath(fullName)}/actions/jobs/$jobId/logs", token)
        return bytes.decodeToString().takeLast(2_000_000)
    }

    override fun failedStepLog(token: String, fullName: String, jobId: Long, stepNumber: Int): String? {
        require(jobId > 0 && stepNumber > 0)
        val file = File.createTempFile("orqen-failed-step-", ".log")
        return try {
            val endpoint = "$apiBase/repos/${encodePath(fullName)}/actions/jobs/$jobId/steps/$stepNumber/logs"
            if (downloadToFile(token, endpoint, file, 4L * 1024 * 1024)) file.readText() else null
        } finally {
            file.delete()
        }
    }

    override fun artifacts(token: String, fullName: String, runId: Long): List<GitHubArtifact> {
        val json = getJson("$apiBase/repos/${encodePath(fullName)}/actions/runs/$runId/artifacts?per_page=100", token)
        val artifacts = json.optJSONArray("artifacts") ?: return emptyList()
        return (0 until artifacts.length()).mapNotNull { index ->
            runCatching {
                val artifact = artifacts.getJSONObject(index)
                GitHubArtifact(
                    id = artifact.optLong("id"),
                    name = artifact.optString("name"),
                    sizeInBytes = artifact.optLong("size_in_bytes"),
                    archiveDownloadUrl = artifact.optString("archive_download_url"),
                    expired = artifact.optBoolean("expired", false),
                )
            }.getOrNull()
        }
    }

    override fun downloadArtifact(token: String, downloadUrl: String): ByteArray =
        download(downloadUrl, token)

    /**
     * Copies the artifact archive to [target] without buffering it in heap memory.
     * GitHub answers with a redirect to a signed blob host that must not receive the
     * API token, mirroring [download].
     */
    override fun downloadArtifactToFile(token: String, downloadUrl: String, target: File): Boolean =
        downloadToFile(token, downloadUrl, target, Long.MAX_VALUE)

    override fun downloadRunAttemptLogs(token: String, fullName: String, runId: Long, attempt: Int, target: File): Boolean =
        downloadToFile(token, "$apiBase/repos/${encodePath(fullName)}/actions/runs/$runId/attempts/$attempt/logs",
            target, CloudStepLogArchive.MAX_ARCHIVE_BYTES)

    private fun downloadToFile(token: String, downloadUrl: String, target: File, limit: Long): Boolean {
        val first = open(downloadUrl, token, redirect = false)
        val status = first.responseCode
        val connection = if (status in 300..399) {
            val location = first.getHeaderField("Location")
            first.disconnect()
            if (location.isNullOrBlank()) {
                throw GitHubApiException(status, "GitHub returned a redirect without a location")
            }
            open(location, token = null, redirect = false)
        } else {
            first
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                val body = connection.errorStream?.let { stream ->
                    runCatching { stream.use { it.readBytes().decodeToString().take(500) } }.getOrNull()
                }.orEmpty()
                throw errorFor(code, body)
            }
            if (connection.contentLengthLong > limit) throw StepLogSizeLimit()
            target.parentFile?.mkdirs()
            val temporary = File(target.parentFile, ".${target.name}.part")
            try {
                connection.inputStream.use { input ->
                    temporary.outputStream().buffered().use { output ->
                        var total = 0L
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > limit) throw StepLogSizeLimit()
                            output.write(buffer, 0, count)
                        }
                    }
                }
                if (temporary.length() <= 0L) return false
                if (!temporary.renameTo(target)) {
                    temporary.copyTo(target, overwrite = true)
                    temporary.delete()
                }
            } finally {
                temporary.delete()
            }
            return target.length() > 0L
        } finally {
            connection.disconnect()
        }
    }

    override fun rerunWorkflow(token: String, fullName: String, runId: Long) {
        require(runId > 0)
        request("$apiBase/repos/${encodePath(fullName)}/actions/runs/$runId/rerun", token, "POST", "{}".encodeToByteArray())
    }

    override fun rerunSigningJob(token: String, fullName: String, jobId: Long) {
        require(jobId > 0)
        request("$apiBase/repos/${encodePath(fullName)}/actions/jobs/$jobId/rerun", token, "POST", "{}".encodeToByteArray())
    }

    internal fun readSigningState(token: String, repo: String): GitHubSigningState {
        val vars = allSigningEntries(token, repo, "variables")
        val secretNames = allSigningEntries(token, repo, "secrets").keys
        return GitHubSigningState(vars["PROJECT_APK_PACKAGE"], vars["PROJECT_APK_SIGNER_SHA256"],
            secretNames intersect projectSigningSecretNames)
    }

    private fun allSigningEntries(token: String, repo: String, type: String): Map<String, String> {
        val json = getJson("$apiBase/repos/${encodePath(repo)}/actions/$type?per_page=100", token)
        val entries = json.getJSONArray(type)
        require(json.getInt("total_count") == entries.length()) { "Incomplete GitHub signing settings" }
        return (0 until entries.length()).associate { index ->
            val entry = entries.getJSONObject(index)
            entry.getString("name") to entry.optString("value")
        }
    }

    internal fun signingPublicKey(token: String, repo: String): Pair<String, ByteArray> {
        val json = getJson("$apiBase/repos/${encodePath(repo)}/actions/secrets/public-key", token)
        return json.getString("key_id") to java.util.Base64.getDecoder().decode(json.getString("key"))
    }

    internal fun createSigningVariable(token: String, repo: String, name: String, value: String) {
        request("$apiBase/repos/${encodePath(repo)}/actions/variables", token, "POST",
            JSONObject().put("name", name).put("value", value).toString().encodeToByteArray())
    }

    internal fun putSigningSecret(token: String, repo: String, name: String, value: ByteArray, key: Pair<String, ByteArray>) {
        val sealed = GitHubSealedBox.seal(key.second, value)
        request("$apiBase/repos/${encodePath(repo)}/actions/secrets/$name", token, "PUT",
            JSONObject().put("key_id", key.first).put("encrypted_value",
                java.util.Base64.getEncoder().encodeToString(sealed)).toString().encodeToByteArray())
    }

    internal fun onlyUnpublishedSigningInputs(
        token: String,
        repo: String,
        workflowPath: String,
        renderedWorkflow: String,
        run: GitHubWorkflowRun,
    ): Boolean {
        val base = "$apiBase/repos/${encodePath(repo)}"
        if (getJson("$base/actions/runs?status=success&per_page=1", token).getInt("total_count") != 0) return false
        if (requestJson("$base/releases?per_page=1", token, "GET", arrayResponse = true)
                .getJSONArray("list").length() != 0) return false
        val reply = getJson("$base/actions/artifacts?per_page=100", token)
        return signingInputsOnly(reply, run) { oldRunId, oldSha ->
            val old = workflowRun(token, repo, oldRunId)
            old.id == oldRunId && old.workflowId == run.workflowId && old.completed &&
                old.conclusion.equals("failure", ignoreCase = true) &&
                CloudArtifactProof.exactCommit(old.headSha, oldSha) &&
                failedSigningJob(jobsForAttempt(token, repo, old.id, old.runAttempt)) != null &&
                managedSigningWorkflowMatches(immutableWorkflow(token, repo, workflowPath, oldSha), renderedWorkflow)
        }
    }

    internal fun immutableWorkflow(token: String, repo: String, path: String, sha: String): String {
        require(path.matches(Regex("[.]github/workflows/[A-Za-z0-9_.-]+[.]ya?ml")))
        require(sha.matches(Regex("[a-fA-F0-9]{40}")))
        val json = getJson("$apiBase/repos/${encodePath(repo)}/contents/$path?ref=$sha", token)
        require(json.getString("type") == "file" && json.getInt("size") in 1..100_000)
        return java.util.Base64.getMimeDecoder().decode(json.getString("content")).decodeToString()
    }

    override fun branchHead(token: String, fullName: String, branch: String): String? =
        getJson("$apiBase/repos/${encodePath(fullName)}/branches/${URLEncoder.encode(branch, "UTF-8").replace("+", "%20")}", token)
            .optJSONObject("commit")?.optString("sha")

    override fun dispatchTrackedWorkflow(token: String, fullName: String, workflowId: Long, ref: String): Long? {
        val bytes = request(
            endpoint = "$apiBase/repos/${encodePath(fullName)}/actions/workflows/$workflowId/dispatches",
            token = token, method = "POST",
            body = JSONObject().put("ref", ref).toString().toByteArray(),
            apiVersion = "2026-03-10",
        )
        // Older gateways may accept the request without returning a run ID. Never POST again.
        return runCatching { JSONObject(bytes.decodeToString()).optLong("workflow_run_id") }
            .getOrNull()?.takeIf { it > 0 }
    }

    override fun dispatchWorkflow(token: String, fullName: String, workflowId: Long, ref: String) {
        val body = JSONObject().put("ref", ref).toString().toByteArray()
        request(
            endpoint = "$apiBase/repos/${encodePath(fullName)}/actions/workflows/$workflowId/dispatches",
            token = token,
            method = "POST",
            body = body,
        )
    }

    // --- HTTP plumbing -------------------------------------------------------

    private fun URLConnectionBody(
        connection: HttpURLConnection,
    ): Pair<Int, ByteArray> {
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val bytes = stream?.use { input ->
            val output = ByteArrayOutputStream()
            input.copyTo(output)
            output.toByteArray()
        } ?: ByteArray(0)
        return status to bytes
    }

    private fun requestJson(
        endpoint: String,
        token: String,
        method: String,
        body: ByteArray? = null,
        accept: String = "application/vnd.github+json",
        arrayResponse: Boolean = false,
        onSuccess: ((HttpURLConnection) -> Unit)? = null,
    ): JSONObject {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = false
            setRequestProperty("Accept", accept)
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", userAgent)
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body) }
            val (status, bytes) = URLConnectionBody(connection)
            val text = bytes.decodeToString()
            if (status !in 200..299) throw errorFor(status, text)
            onSuccess?.invoke(connection)
            return if (arrayResponse) JSONObject().put("list", JSONArray(text)) else JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private fun getJson(endpoint: String, token: String): JSONObject =
        requestJson(endpoint, token, "GET")

    /** POSTs [body] and ignores the response payload (`202`/`204` with no JSON body). */
    private fun request(endpoint: String, token: String, method: String, body: ByteArray,
        apiVersion: String = "2022-11-28",
    ): ByteArray {
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("X-GitHub-Api-Version", apiVersion)
            setRequestProperty("User-Agent", userAgent)
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body) }
            val (status, bytes) = URLConnectionBody(connection)
            if (status !in 200..299) throw errorFor(status, bytes.decodeToString())
            return bytes
        } finally {
            connection.disconnect()
        }
    }

    private fun download(endpoint: String, token: String): ByteArray {
        val first = open(endpoint, token, redirect = true)
        val status = first.responseCode
        if (status in 300..399) {
            val location = first.getHeaderField("Location")
            first.disconnect()
            if (location.isNullOrBlank()) throw GitHubApiException(status, "GitHub returned a redirect without a location")
            // The signed blob URL must not receive the API token.
            val second = open(location, token = null, redirect = false)
            try {
                val (finalStatus, bytes) = URLConnectionBody(second)
                if (finalStatus !in 200..299) throw errorFor(finalStatus, bytes.decodeToString().take(500))
                return bytes
            } finally {
                second.disconnect()
            }
        }
        try {
            val (finalStatus, bytes) = URLConnectionBody(first)
            if (finalStatus !in 200..299) throw errorFor(finalStatus, bytes.decodeToString().take(500))
            return bytes
        } finally {
            first.disconnect()
        }
    }

    private fun open(endpoint: String, token: String?, redirect: Boolean): HttpURLConnection =
        (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = redirect
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", userAgent)
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
        }

    private fun errorFor(status: Int, body: String): GitHubApiException {
        val message = runCatching {
            JSONObject(body).optString("message").ifBlank { body }
        }.getOrDefault(body).trim().take(500)
        val rateLimited = status == 429 || "rate limit" in message.lowercase()
        return GitHubApiException(status, message.ifBlank { "GitHub returned HTTP $status" }, rateLimited)
    }

    private fun encodePath(fullName: String): String =
        fullName.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    private fun JSONObject.toRepositoryInfo(): GitHubRepositoryInfo {
        val fullName = optString("full_name")
        if (fullName.isBlank()) throw GitHubApiException(0, "GitHub did not return a repository name")
        return GitHubRepositoryInfo(
            fullName = fullName,
            htmlUrl = optString("html_url").ifBlank { "https://github.com/$fullName" },
            cloneUrl = optString("clone_url").ifBlank { "https://github.com/$fullName.git" },
            defaultBranch = optString("default_branch", ProjectRepository.DEFAULT_BRANCH)
                .ifBlank { ProjectRepository.DEFAULT_BRANCH },
            private = optBoolean("private", true),
            ownerLogin = optJSONObject("owner")?.optString("login").orEmpty().ifBlank {
                fullName.substringBefore('/')
            },
            // GET /repos/{owner}/{repo} only returns `permissions` for authenticated
            // callers; a missing block means the account can read but not write.
            canPush = optJSONObject("permissions")?.let { permissions ->
                permissions.optBoolean("push", false) ||
                    permissions.optBoolean("admin", false) ||
                    permissions.optBoolean("maintain", false)
            } ?: false,
            canAdmin = optJSONObject("permissions")?.optBoolean("admin", false) == true,
            id = optLong("id"),
        )
    }

    private fun JSONObject.toWorkflowRun(): GitHubWorkflowRun = GitHubWorkflowRun(
        id = optLong("id"),
        workflowId = optLong("workflow_id"),
        runNumber = optInt("run_number"),
        headSha = optString("head_sha"),
        status = optString("status"),
        conclusion = optionalGitHubText("conclusion"),
        htmlUrl = optString("html_url"),
        createdAt = optString("created_at").takeIf(String::isNotBlank),
        runStartedAt = optString("run_started_at").takeIf(String::isNotBlank),
        workflowName = optString("name").takeIf(String::isNotBlank),
        event = optString("event").takeIf(String::isNotBlank),
        runAttempt = optInt("run_attempt", 1).coerceAtLeast(1),
        headBranch = optString("head_branch").takeIf(String::isNotBlank),
    )
}

/** Reads the token stored by the GitHub CLI that Orqen already signs users in with. */
class GitHubCliTokenProvider(
    private val runGh: (List<String>) -> Pair<Int, String>,
) : GitHubTokenProvider {
    @Volatile
    private var cached: String? = null

    override fun token(): String {
        cached?.takeIf(String::isNotBlank)?.let { return it }
        val (exit, output) = runGh(listOf("auth", "token", "--hostname", "github.com"))
        val token = output.lineSequence().map(String::trim)
            .lastOrNull { it.isNotBlank() && !it.contains(' ') }
            .orEmpty()
        if (exit != 0 || token.isBlank()) {
            cached = null
            throw GitHubApiException(401, "GitHub is not connected. Sign in from Settings → GitHub & Build.")
        }
        cached = token
        return token
    }

    fun invalidate() {
        cached = null
    }
}

/** Extracts the APK from a downloaded artifacts ZIP archive, rejecting unsafe paths. */
object ArtifactExtractor {
    private const val MAX_ENTRY_BYTES = 512L * 1024 * 1024

    data class Extracted(
        val apkBytes: ByteArray,
        val apkName: String,
        val metadataJson: String?,
    )

    fun extractApk(zipBytes: ByteArray): Extracted? =
        java.util.zip.ZipInputStream(zipBytes.inputStream().buffered()).use { archive -> extractApk(archive) }

    /** Streams the archive from disk so a large artifact never has to be held in heap. */
    fun extractApk(archiveFile: File): Extracted? =
        java.util.zip.ZipInputStream(archiveFile.inputStream().buffered()).use { archive -> extractApk(archive) }

    private fun extractApk(archive: java.util.zip.ZipInputStream): Extracted? {
        var apk: Pair<String, ByteArray>? = null
        var metadata: String? = null
        run {
            while (true) {
                val entry = archive.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = entry.name
                if (name.contains("..") || name.startsWith("/")) {
                    throw IllegalArgumentException("Artifact contains an unsafe path: $name")
                }
                val lower = name.lowercase()
                when {
                    lower.endsWith(".apk") && apk == null -> {
                        apk = name.substringAfterLast('/') to readEntry(archive)
                    }
                    (lower.substringAfterLast('/') == AndroidWorkflowTemplate.METADATA_FILE ||
                        lower.substringAfterLast('/') == "build-info.json") && metadata == null -> {
                        metadata = readEntry(archive).decodeToString()
                    }
                    else -> Unit
                }
                archive.closeEntry()
            }
        }
        val selected = apk ?: return null
        return Extracted(selected.second, selected.first, metadata)
    }

    private fun readEntry(archive: java.util.zip.ZipInputStream): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = archive.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_ENTRY_BYTES) throw IllegalArgumentException("Artifact entry is too large")
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    fun sha256(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    fun sha256(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
}
