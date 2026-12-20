package com.orqen.harness.cloud

import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

data class CloudBuildConfig(
    val maxRepairAttempts: Int = DEFAULT_MAX_REPAIR_ATTEMPTS,
    val runTimeoutMs: Long = 30 * 60_000L,
    val workflowDiscoveryTimeoutMs: Long = 5 * 60_000L,
    /** How long a push is given to queue a run before the workflow is dispatched. */
    val runDiscoveryGraceMs: Long = 90_000L,
    val initialPollMs: Long = 5_000L,
    val maxPollMs: Long = 60_000L,
    val maxIdenticalFailures: Int = 2,
    val artifactDirectory: String = ".orqen/artifacts/apk",
) {
    companion object {
        const val DEFAULT_MAX_REPAIR_ATTEMPTS = 5
    }
}

sealed interface CloudBuildOutcome {
    data class Success(val record: CloudBuildRecord, val apk: DownloadedApk) : CloudBuildOutcome
    data class Failure(
        val record: CloudBuildRecord,
        val reason: UnrecoverableBuildReason,
        val message: String,
    ) : CloudBuildOutcome
}

sealed interface RepositoryCreation {
    data class Created(val repository: ProjectRepository) : RepositoryCreation
    data class Failed(val message: String) : RepositoryCreation
}

/**
 * End-to-end GitHub Actions build orchestrator:
 * publish → monitor the exact run → repair with AI → download and verify the APK.
 *
 * All dependencies are injected so the whole flow is unit-testable without a
 * network, a device or a real GitHub account.
 */
class CloudBuildEngine(
    private val api: GitHubApi,
    private val tokenProvider: GitHubTokenProvider,
    private val store: CloudBuildStore,
    private val publisherFactory: (root: File, guestPath: String) -> ProjectPublisher,
    private val config: CloudBuildConfig = CloudBuildConfig(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
    private val apkIdentityVerifier: CloudApkIdentityVerifier = CloudApkIdentityVerifier { _, _, _ -> null },
    private val onProgress: (CloudBuildProgress) -> Unit = {},
    private val signingBootstrap: ProjectSigningBootstrap? = null,
) {

    // --- repository management ----------------------------------------------

    suspend fun createRepository(
        projectId: String,
        projectName: String,
        repositoryName: String,
        private: Boolean,
        newTemplatePackage: String? = null,
    ): RepositoryCreation {
        val token = try {
            tokenProvider.token()
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            return RepositoryCreation.Failed(error.message ?: "GitHub is not connected")
        }
        val name = sanitizeRepositoryName(repositoryName)
        if (name.isBlank()) return RepositoryCreation.Failed("Enter a valid repository name")
        return try {
            val created = api.createRepository(
                token = token,
                name = name,
                private = private,
                description = "Created by Orqen for $projectName",
            )
            val repository = ProjectRepository(
                projectId = projectId,
                fullName = created.fullName,
                htmlUrl = created.htmlUrl,
                cloneUrl = created.cloneUrl,
                defaultBranch = created.defaultBranch.ifBlank { ProjectRepository.DEFAULT_BRANCH },
                private = created.private,
                createdAtMillis = clock(),
                firstReleaseRepositoryId = created.id.takeIf { it > 0 && newTemplatePackage != null },
                firstReleasePackage = newTemplatePackage,
            )
            store.saveRepository(repository)
            RepositoryCreation.Created(repository)
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            val message = when {
                error is GitHubApiException && (error.unauthorized || error.forbidden) ->
                    "GitHub rejected repository creation. Reconnect GitHub and grant repository access."
                error is GitHubApiException && error.conflict ->
                    "A repository named \"$name\" already exists. Choose another name."
                error is GitHubApiException -> error.apiMessage
                else -> error.message ?: "Could not create the repository"
            }
            RepositoryCreation.Failed(message)
        }
    }

    suspend fun verifyRepositoryAccess(repository: ProjectRepository): Boolean = runCatching {
        api.repository(tokenProvider.token(), repository.fullName) != null
    }.getOrDefault(false)

    /**
     * Fetches the real latest GitHub Actions run for [projectId] so cancelling a build
     * or updating/restarting the app mid-build NEVER leaves the Build Manager stuck on an
     * old failed/interrupted run. Automatically downloads & verifies the latest succeeded APK.
     */
    suspend fun syncLatestRun(
        projectId: String,
        repository: ProjectRepository,
        root: File,
        persist: Boolean = true,
    ): CloudBuildRecord? {
        fun save(record: CloudBuildRecord) { if (persist) store.saveRecord(record) }
        val token = runCatching { tokenProvider.token() }.getOrNull() ?: return store.loadRecord(projectId)
        val current = store.loadRecord(projectId)?.takeIf {
            it.repositoryFullName.isNullOrBlank() || it.repositoryFullName.equals(repository.fullName, true)
        }
        // A read-only refresh must not hide a rejected push with an older successful run.
        if (current?.isWorkflowPermissionBlocked == true) return current
        val polledAt = clock()
        val triggerInfo = if (current?.filesPushObserved == true)
            WorkflowTriggerInspector.inspectExact(root, repository.workflowFile)
        else WorkflowTriggerInspector.inspect(root, repository.workflowFile)
        val workflowId = runCatching { api.workflowId(token, repository.fullName, triggerInfo.workflowPath) }.getOrNull()

        if (workflowId == null || workflowId <= 0) {
            return persistSyncFailure(projectId, repository, current?.copy(
                status = CloudBuildStatus.BLOCKED, apkPath = null, apkProof = null,
            ), IllegalStateException("Unverified: the configured Actions workflow could not be identified."), polledAt, persist)
        }
        val runsResult = runCatching {
            api.latestWorkflowRuns(token, repository.fullName, workflowId, repository.defaultBranch)
        }
        val syncFailure = runsResult.exceptionOrNull()
        if (syncFailure != null) {
            if (syncFailure is CancellationException) throw syncFailure
            // Never keep a spinner turning when GitHub could not be reached: record the
            // real reason so the Build Manager can say the status could not be synced.
            return persistSyncFailure(projectId, repository, current, syncFailure, polledAt, persist)
        }

        val runs = runsResult.getOrThrow()
        val confirmed = (current ?: CloudBuildRecord(projectId = projectId, status = CloudBuildStatus.IDLE)).copy(
            repositoryFullName = current?.repositoryFullName ?: repository.fullName,
            branch = current?.branch ?: repository.defaultBranch,
            lastPollAtMillis = polledAt,
            lastSuccessfulSyncAtMillis = polledAt,
            syncError = null,
            syncRetryCount = 0,
        )
        // A branch listing has a small window. If it does not include our tracked commit,
        // query exactly that commit before deciding whether its result is available.
        val preferredSha = repository.lastPushedSha?.takeIf(String::isNotBlank) ?: current?.headSha
        if (preferredSha.isNullOrBlank() || !CloudArtifactProof.exactCommit(preferredSha, preferredSha)) {
            val message = "Unverified: the project has no full tracked commit SHA."
            return confirmed.copy(status = CloudBuildStatus.BLOCKED, apkPath = null, apkSha256 = null, apkProof = null,
                testsPassed = false, message = message, messageKey = null, lastError = message).also(::save)
        }
        fun matchesWorkflow(run: GitHubWorkflowRun): Boolean =
            run.workflowId == workflowId && (persist || run.headBranch == repository.defaultBranch)
        var selection = WorkflowRunSelector.select(runs.filter(::matchesWorkflow), preferredSha, current?.runId)
        if (selection.isEmpty && CloudArtifactProof.exactCommit(preferredSha, preferredSha)) {
            val exact = try { api.workflowRuns(token, repository.fullName, workflowId, preferredSha) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { return persistSyncFailure(projectId, repository, confirmed, error, polledAt, persist) }
            selection = WorkflowRunSelector.select(exact.filter(::matchesWorkflow), preferredSha, current?.runId)
        }
        if (selection.isEmpty) {
            return confirmed.copy(status = CloudBuildStatus.WAITING_FOR_ACTIONS,
                headSha = preferredSha, runId = null, apkPath = null, apkSha256 = null, apkProof = null,
                lastError = "Waiting for a run for the tracked commit.").also(::save)
        }

        // 1. A run for this commit is still going: reflect it live.
        val inFlight = selection.inFlight
        if (inFlight != null) {
            val synced = confirmed.copy(
                status = if (inFlight.inProgress) CloudBuildStatus.BUILDING_APK else CloudBuildStatus.WAITING_FOR_ACTIONS,
                message = "GitHub Actions run #${inFlight.runNumber} is building",
                messageKey = if (inFlight.inProgress) CloudMessageKey.BUILDING_RUN else CloudMessageKey.WAITING_FOR_ACTIONS,
                messageArgs = if (inFlight.inProgress) listOf(inFlight.runNumber.toString()) else emptyList(),
                repositoryFullName = repository.fullName,
                branch = repository.defaultBranch,
                runId = inFlight.id,
                workflowId = inFlight.workflowId.takeIf { it > 0L } ?: workflowId,
                apkPath = null,
                apkSha256 = null,
                apkProof = null,
                testsPassed = false,
                headSha = inFlight.headSha,
                runNumber = inFlight.runNumber,
                runHtmlUrl = inFlight.htmlUrl,
                startedAtMillis = current?.startedAtMillis?.takeIf { current.runId == inFlight.id } ?: polledAt,
                finishedAtMillis = null,
                lastError = null,
                blockedReason = null,
                updatedAtMillis = polledAt,
            )
            save(synced)
            onProgress(
                CloudBuildProgress(
                    projectId = projectId,
                    status = synced.status,
                    message = synced.message,
                    messageKey = synced.messageKey,
                    messageArgs = synced.messageArgs,
                    runId = synced.runId,
                    headSha = synced.headSha,
                    runNumber = synced.runNumber,
                    runHtmlUrl = synced.runHtmlUrl,
                    record = synced,
                ),
            )
            return synced
        }

        val finished = selection.finished
        // 2. The newest finished run for this commit did not succeed: report the real
        //    conclusion. Never fall back to an older commit's success.
        if (finished != null && !finished.succeeded) {
            val synced = confirmed.copy(
                status = CloudBuildStatus.FAILED,
                message = "GitHub Actions run #${finished.runNumber} ${finished.conclusionLabel}",
                messageKey = CloudMessageKey.RUN_FAILED,
                messageArgs = listOf(finished.runNumber.toString()),
                repositoryFullName = repository.fullName,
                branch = repository.defaultBranch,
                runId = finished.id,
                workflowId = finished.workflowId.takeIf { it > 0L } ?: workflowId,
                apkPath = null,
                apkSha256 = null,
                apkProof = null,
                testsPassed = false,
                headSha = finished.headSha,
                runNumber = finished.runNumber,
                runHtmlUrl = finished.htmlUrl,
                finishedAtMillis = polledAt,
                lastError = null,
                updatedAtMillis = polledAt,
            )
            save(synced)
            return synced
        }

        // 3. The run succeeded: only report SUCCEEDED once the APK is on disk and verified.
        if (finished != null && finished.succeeded) {
            val base = confirmed.copy(
                status = CloudBuildStatus.DOWNLOADING_APK,
                testsPassed = false,
                message = "Downloading the APK from run #${finished.runNumber}",
                messageKey = CloudMessageKey.DOWNLOADING_APK,
                messageArgs = listOf(finished.runNumber.toString()),
                repositoryFullName = repository.fullName,
                branch = repository.defaultBranch,
                runId = finished.id,
                workflowId = finished.workflowId.takeIf { it > 0L } ?: workflowId,
                headSha = finished.headSha,
                runNumber = finished.runNumber,
                runHtmlUrl = finished.htmlUrl,
                finishedAtMillis = polledAt,
                updatedAtMillis = polledAt,
            )
            val downloaded = try {
                downloadApk(token, repository, finished, current ?: base, root, preservePrevious = !persist)
            } catch (error: UnverifiedCloudArtifact) {
                return base.copy(status = CloudBuildStatus.BLOCKED, message = error.message,
                    messageKey = null, apkPath = null, apkSha256 = null, apkProof = null,
                    lastError = error.message).also(::save)
            } catch (error: GitHubApiException) {
                val reason = describeSyncFailure(error)
                return persistSyncFailure(projectId, repository, base.copy(
                    status = CloudBuildStatus.BLOCKED, message = reason, messageKey = null,
                    lastError = reason, apkPath = null, apkSha256 = null, apkProof = null,
                ), error, polledAt, persist)
            }
            val synced = if (downloaded != null) {
                base.copy(
                    status = CloudBuildStatus.SUCCEEDED,
                    message = "APK built successfully",
                    messageKey = CloudMessageKey.SUCCEEDED,
                    messageArgs = emptyList(),
                    apkPath = downloaded.file.absolutePath,
                    apkSha256 = downloaded.sha256,
                    apkProof = downloaded.proof,
                    testsPassed = testedRun(token, repository, finished),
                    apkSizeBytes = downloaded.sizeBytes,
                    apkPackageName = downloaded.packageName,
                    apkVersionName = downloaded.versionName,
                    lastError = null,
                    blockedReason = null,
                    updatedAtMillis = clock(),
                )
            } else {
                // GitHub finished the build but the artifact is not downloadable yet.
                // Stay in the download step so the next poll retries the same run.
                base.copy(
                    message = "Build #${finished.runNumber} succeeded; waiting for the APK artifact",
                    messageKey = CloudMessageKey.DOWNLOADING_APK,
                    apkPath = null,
                    apkSha256 = null,
                    apkProof = null,
                    lastError = "Unverified APK: artifact, provenance or signing evidence is missing or invalid.",
                    updatedAtMillis = clock(),
                )
            }
            save(synced)
            return synced
        }

        save(confirmed)
        return confirmed
    }

    /**
     * Persists a failed status sync without pretending the build is still running.
     *
     * The last known status is kept (an in-flight build may still be advancing) but
     * [CloudBuildRecord.syncError] records why it could not be confirmed, so the UI
     * can stop the animation and offer a retry instead of spinning forever.
     */
    private fun persistSyncFailure(
        projectId: String,
        repository: ProjectRepository,
        current: CloudBuildRecord?,
        error: Throwable,
        polledAt: Long,
        persist: Boolean = true,
    ): CloudBuildRecord {
        val reason = describeSyncFailure(error)
        val base = current ?: CloudBuildRecord(projectId = projectId, status = CloudBuildStatus.IDLE)
        val next = base.copy(
            repositoryFullName = base.repositoryFullName ?: repository.fullName,
            branch = base.branch ?: repository.defaultBranch,
            lastPollAtMillis = polledAt,
            syncError = reason,
            syncRetryCount = base.syncRetryCount + 1,
            updatedAtMillis = polledAt,
        )
        if (persist) store.saveRecord(next)
        return next
    }

    /** Maps a GitHub/network failure onto a cause the user and the AI can both act on. */
    internal fun describeSyncFailure(error: Throwable): String = when {
        error is GitHubApiException && error.unauthorized ->
            "GitHub rejected the token (401). Reconnect GitHub."
        error is GitHubApiException && error.rateLimited ->
            "GitHub rate limit reached. The next poll will retry."
        error is GitHubApiException && error.forbidden ->
            "GitHub denied access to this repository (403). Check the token's permissions."
        error is GitHubApiException && error.notFound ->
            "Repository or workflow not found (404). Check the repository and workflow path."
        error is GitHubApiException && error.statusCode >= 500 ->
            "GitHub is unavailable (${error.statusCode}). The next poll will retry."
        error is GitHubApiException -> error.apiMessage
        error is java.net.UnknownHostException -> "Cannot reach GitHub. Check the network connection."
        error is java.net.SocketTimeoutException -> "GitHub did not answer in time."
        error is java.io.IOException -> error.message ?: "Network error while reading GitHub Actions status."
        else -> error.message ?: "Could not read the GitHub Actions status."
    }

    // --- full build flow -----------------------------------------------------

    /**
     * Publishes [root] and keeps building until GitHub Actions succeeds, the
     * failure is not something the AI can fix, or the repair budget is spent.
     *
     * [fixer] receives the diagnostics and a prompt, edits the project, and
     * returns true when it made changes worth publishing.
     */
    suspend fun run(
        projectId: String,
        projectName: String,
        repository: ProjectRepository,
        root: File,
        guestPath: String,
        plan: AndroidBuildPlan,
        commitMessage: String,
        taskId: String? = null,
        chatId: String? = null,
        rebuild: Boolean = false,
        observedPushSha: String? = null,
        scopeStillBound: () -> Boolean = { true },
        fixer: (suspend (diagnostics: List<BuildDiagnostic>, prompt: String, attempt: Int) -> Boolean)? = null,
    ): CloudBuildOutcome {
        val startedAt = clock()
        val previousRecord = store.loadRecord(projectId)
        // Always start a brand-new build record so stale run IDs, logs, errors, or old APK
        // paths from a previous failed or older build can NEVER bleed into the new build.
        var record = CloudBuildRecord(
            projectId = projectId,
            chatId = chatId,
            taskId = taskId,
            status = CloudBuildStatus.PREPARING_REPOSITORY,
            message = "Preparing the Git repository",
            messageKey = CloudMessageKey.PREPARING_REPOSITORY,
            repositoryFullName = repository.fullName,
            branch = repository.defaultBranch,
            startedAtMillis = startedAt,
            finishedAtMillis = null,
            attempt = 0,
            retryBudget = config.maxRepairAttempts,
            blockedReason = null,
            lastError = null,
            logTail = "",
            logFile = null,
            apkPath = null,
            apkSha256 = null,
            apkSizeBytes = null,
            apkPackageName = null,
            apkVersionName = null,
            repairAttempts = emptyList(),
            updatedAtMillis = startedAt,
        ).also(::publishRecord)

        try {
            val workflow = AndroidWorkflowTemplate.render(plan, branch = repository.defaultBranch)
            val workflowProblems = AndroidWorkflowTemplate.validate(workflow)
            if (workflowProblems.isNotEmpty()) {
                return fail(
                    record,
                    UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE,
                    "The Android build workflow is invalid: ${workflowProblems.joinToString("; ")}",
                )
            }
            val publisher = publisherFactory(root, guestPath)
            val scopedBuild = rebuild || observedPushSha != null
            val token = tokenProvider.token()
            val localHead = if (scopedBuild) publisher.checkedAndroidBuildRoot(repository, scopeStillBound) else null
            val remoteHead = if (scopedBuild) api.branchHead(token, repository.fullName, repository.defaultBranch) else null
            if (scopedBuild) {
                check(!remoteHead.isNullOrBlank()) { "Could not verify the default branch on GitHub." }
            }
            if (observedPushSha != null) {
                check(CloudArtifactProof.exactCommit(observedPushSha, localHead) &&
                    CloudArtifactProof.exactCommit(observedPushSha, remoteHead)) {
                    "The pushed commit no longer matches this project. No repair was started."
                }
            }
            val cleanRebuild = rebuild && !publisher.checkedAndroidBuildChanges() &&
                CloudArtifactProof.exactCommit(localHead.orEmpty(), remoteHead)
            if (!scopedBuild || rebuild && !cleanRebuild) {
                if (!scopedBuild) publisher.prepareRepository(repository.cloneUrl, repository.defaultBranch, workflow)
                record = record.copy(
                    status = CloudBuildStatus.PUSHING_CHANGES,
                    message = "Pushing the project to ${repository.fullName}",
                    messageKey = CloudMessageKey.PUSHING_TO_REPOSITORY,
                    messageArgs = listOf(repository.fullName),
                    branch = repository.defaultBranch,
                    updatedAtMillis = clock(),
                ).also(::publishRecord)
            }
            val triggerInfo = WorkflowTriggerInspector.inspect(root, repository.workflowFile)
            var repositoryState = repository.copy(workflowFile = triggerInfo.workflowPath)
            var (sha, pushed) = when {
                observedPushSha != null -> observedPushSha to true
                cleanRebuild -> requireNotNull(localHead) to false
                rebuild -> {
                    publisher.checkPendingAndroidHistory(requireNotNull(remoteHead))
                    publisher.publishScopedAndroid(commitMessage, repository, scopeStillBound)
                }
                else -> publisher.publish(commitMessage, repository.defaultBranch)
            }
            if (scopedBuild) check(CloudArtifactProof.exactCommit(sha,
                    api.branchHead(token, repository.fullName, repository.defaultBranch))) {
                "The GitHub default branch could not be verified after publishing."
            }
            repositoryState = repositoryState.copy(lastPushedSha = sha)
            store.saveRepository(repositoryState)
            record = record.copy(
                status = CloudBuildStatus.WAITING_FOR_ACTIONS,
                message = if (pushed) "Waiting for GitHub Actions to start" else "No changes to publish; waiting for the existing build",
                messageKey = if (pushed) CloudMessageKey.WAITING_FOR_ACTIONS else CloudMessageKey.NO_CHANGES_TO_PUBLISH,
                branch = repositoryState.defaultBranch,
                headSha = sha,
                updatedAtMillis = clock(),
            ).also(::publishRecord)

            val workflowId = discoverWorkflowId(token, repositoryState)?.takeIf { it > 0 }
                ?: return fail(record, UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE,
                    "Unverified: the configured Actions workflow could not be identified.")
            record = record.copy(workflowId = workflowId).also(::publishRecord)

            var attempt = 0
            val failureCounts = mutableMapOf<String, Int>()
            var signingRetryRequested = false

            while (true) {
                val run = (if (rebuild && attempt == 0 && !pushed) {
                    check(scopeStillBound()) { "The project changed before the Android build." }
                    rerunCurrentCommit(token, repositoryState, workflowId, sha, triggerInfo)
                } else startOrFindRun(
                    token = token,
                    repository = repositoryState,
                    workflowId = workflowId,
                    sha = sha,
                    projectId = projectId,
                    pushed = pushed,
                    triggerInfo = triggerInfo,
                ))
                    ?: return fail(
                        record,
                        UnrecoverableBuildReason.BUILD_TIMEOUT,
                        "GitHub Actions did not start a workflow run for commit ${sha.take(7)}. " +
                            "Open ${triggerInfo.workflowPath} in the repository and verify its push/workflow_dispatch trigger.",
                    )
                record = record.copy(
                    status = CloudBuildStatus.BUILDING_APK,
                    message = "GitHub Actions run #${run.runNumber} is building",
                    messageKey = CloudMessageKey.BUILDING_RUN,
                    messageArgs = listOf(run.runNumber.toString()),
                    runId = run.id,
                    workflowId = if (run.workflowId > 0L) run.workflowId else workflowId,
                    runNumber = run.runNumber,
                    runHtmlUrl = run.htmlUrl,
                    headSha = sha,
                    updatedAtMillis = clock(),
                ).also(::publishRecord)
                onProgress(
                    CloudBuildProgress(
                        projectId = projectId,
                        status = CloudBuildStatus.BUILDING_APK,
                        message = record.message,
                        messageKey = record.messageKey,
                        messageArgs = record.messageArgs,
                        runId = run.id,
                        headSha = sha,
                        runNumber = run.runNumber,
                        runHtmlUrl = run.htmlUrl,
                        attempt = attempt,
                        logTail = record.logTail,
                        record = record,
                    ),
                )

                var completed = awaitCompletion(token, repositoryState, run, projectId)
                    ?: return fail(
                        record,
                        UnrecoverableBuildReason.BUILD_TIMEOUT,
                        "GitHub Actions did not finish within ${config.runTimeoutMs / 60_000} minutes.",
                    )

                if (!CloudArtifactProof.exactCommit(completed.headSha, sha) || completed.id != run.id ||
                    scopedBuild && completed.headBranch != repositoryState.defaultBranch ||
                    completed.runAttempt < run.runAttempt || completed.workflowId <= 0 ||
                    completed.workflowId != run.workflowId || completed.workflowId != workflowId
                ) {
                    return fail(record, UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE,
                        "Unverified result: run #${completed.runNumber} does not identify the requested commit and workflow.")
                }
                var firstReleaseSigner: String? = null
                var testedSigningInput = false
                var failureLog: FailedRunLog? = if (!completed.succeeded)
                    collectFailureLog(token, repositoryState, completed) else null
                if (!completed.succeeded && !signingRetryRequested && signingBootstrap != null) {
                    val log = requireNotNull(failureLog)
                    val diagnosis = log.signingDiagnosis
                    val signingStepFailed = log.signingJobFailed
                    if ((!scopedBuild || scopeStillBound()) &&
                        (diagnosis == SigningFailureDiagnosis.IDENTITY_VARIABLES || diagnosis == SigningFailureDiagnosis.KEY_SECRETS ||
                            diagnosis == null && signingStepFailed)) {
                        when (val provision = signingBootstrap.prepare(token, repositoryState, plan, completed, workflow)) {
                            SigningBootstrapResult.NotApplicable -> Unit
                            is SigningBootstrapResult.Blocked -> return fail(record,
                                UnrecoverableBuildReason.SIGNING_IDENTITY, provision.message)
                            is SigningBootstrapResult.Ready -> {
                                testedSigningInput = testedRun(token, repositoryState, completed)
                                signingRetryRequested = true
                                firstReleaseSigner = provision.fingerprint
                                record = record.copy(
                                    status = CloudBuildStatus.BUILDING_APK,
                                    message = "GitHub Actions is retrying APK signing",
                                    messageKey = CloudMessageKey.BUILDING_RUN,
                                    messageArgs = listOf(completed.runNumber.toString()),
                                    updatedAtMillis = clock(),
                                ).also(::publishRecord)
                                api.rerunSigningJob(token, repositoryState.fullName, provision.jobId)
                                val next = awaitSigningRetry(token, repositoryState, completed)
                                    ?: return fail(record, UnrecoverableBuildReason.BUILD_TIMEOUT,
                                        "Project key saved, but GitHub did not confirm the signing retry. Reuse the saved key.")
                                failureLog = null
                                // A signer-only retry is still never a project-source repair.
                                completed = awaitCompletion(token, repositoryState, next, projectId)
                                    ?: return fail(record, UnrecoverableBuildReason.BUILD_TIMEOUT, "GitHub signing did not finish.")
                                if (completed.id != run.id || completed.workflowId != workflowId ||
                                    completed.runAttempt != next.runAttempt || !CloudArtifactProof.exactCommit(completed.headSha, sha)) {
                                    return fail(record, UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE,
                                        "Unverified result: GitHub signing attempt did not match this commit.")
                                }
                            }
                        }
                    }
                }
                if (completed.succeeded) {
                    record = record.copy(
                        status = CloudBuildStatus.DOWNLOADING_APK,
                        message = "Downloading and verifying the APK",
                        messageKey = CloudMessageKey.DOWNLOADING_APK,
                        finishedAtMillis = clock(),
                        updatedAtMillis = clock(),
                    ).also(::publishRecord)
                    val downloaded = downloadApk(token, repositoryState, completed, previousRecord ?: record, root, expectedSigner = firstReleaseSigner)
                        ?: return fail(
                            record,
                            UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE,
                            "Unverified APK: artifact, provenance or signing evidence is missing or invalid.",
                        )
                    record = record.copy(
                        status = CloudBuildStatus.SUCCEEDED,
                        message = "APK built successfully",
                        messageKey = CloudMessageKey.SUCCEEDED,
                        runId = completed.id,
                        runNumber = completed.runNumber,
                        runHtmlUrl = completed.htmlUrl,
                        headSha = completed.headSha,
                        apkPath = downloaded.file.absolutePath,
                        apkSha256 = downloaded.sha256,
                        apkProof = downloaded.proof,
                        testsPassed = testedSigningInput || testedRun(token, repositoryState, completed),
                        apkSizeBytes = downloaded.sizeBytes,
                        apkPackageName = downloaded.packageName,
                        apkVersionName = downloaded.versionName,
                        finishedAtMillis = clock(),
                        lastError = null,
                        updatedAtMillis = clock(),
                    ).also(::publishRecord)
                    return CloudBuildOutcome.Success(record, downloaded)
                }

                // --- failure path: analyze error logs before deciding fix vs blocked ---
                record = record.copy(
                    status = CloudBuildStatus.ANALYZING_ERROR,
                    message = "Analyzing build error logs from run #${completed.runNumber}",
                    messageKey = CloudMessageKey.RUN_FAILED,
                    messageArgs = listOf(completed.runNumber.toString()),
                    updatedAtMillis = clock(),
                ).also(::publishRecord)
                onProgress(
                    CloudBuildProgress(
                        projectId = projectId,
                        status = CloudBuildStatus.ANALYZING_ERROR,
                        message = record.message,
                        messageKey = record.messageKey,
                        messageArgs = record.messageArgs,
                        runId = completed.id,
                        headSha = completed.headSha,
                        runNumber = completed.runNumber,
                        runHtmlUrl = completed.htmlUrl,
                        attempt = attempt,
                        logTail = record.logTail,
                        record = record,
                    ),
                )
                val failure = failureLog ?: collectFailureLog(token, repositoryState, completed)
                val rawLog = failure.text
                val displayLog = com.orqen.harness.runtime.redactPersistedText(
                    BuildLogParser.excerpt(rawLog, 12_000), 12_000,
                )
                val diagnostics = BuildLogParser.actionable(BuildLogParser.extract(rawLog)).map {
                    it.copy(message = com.orqen.harness.runtime.redactSecrets(it.message))
                }
                val signature = BuildLogParser.failureSignature(diagnostics, displayLog)
                val identicalFailures = (failureCounts[signature] ?: 0) + 1
                failureCounts[signature] = identicalFailures

                val logFile = persistLog(root, completed, displayLog)
                record = record.copy(
                    status = CloudBuildStatus.ANALYZING_ERROR,
                    message = "GitHub Actions run #${completed.runNumber} failed",
                    messageKey = CloudMessageKey.RUN_FAILED,
                    messageArgs = listOf(completed.runNumber.toString()),
                    lastError = BuildLogParser.excerpt(displayLog, 4_000),
                    logTail = BuildLogParser.excerpt(displayLog, 12_000),
                    logFile = logFile?.absolutePath,
                    updatedAtMillis = clock(),
                ).also(::publishRecord)

                if (failure.signingJobFailed || failure.signingDiagnosis != null) {
                    return fail(record, UnrecoverableBuildReason.SIGNING_IDENTITY,
                        failure.signingDiagnosis?.let { BuildLogParser.excerpt(displayLog, 1_500) }
                            ?: "GitHub Actions could not finish APK signing. No project source repair was attempted.")
                }

                val infrastructure = BuildLogParser.unrecoverableReason(
                    rawLog, diagnostics = diagnostics, allowSigningMarker = !failure.signingSkipped,
                )
                if (infrastructure != null) {
                    return fail(record, infrastructure, BuildLogParser.excerpt(displayLog, 1_500))
                }
                if (identityFailuresExceeded(identicalFailures)) {
                    return fail(
                        record,
                        UnrecoverableBuildReason.REPEATED_FAILURE,
                        "The same build error repeated $identicalFailures times; automatic repair was stopped.",
                    )
                }
                if (fixer == null) {
                    return fail(record, UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE, "The build failed and automatic repair is unavailable.")
                }
                if (diagnostics.isEmpty()) {
                    val step = com.orqen.harness.runtime.redactSecrets(failure.failedStep.orEmpty())
                        .filterNot(Char::isISOControl).take(100).ifBlank { "—" }
                    return fail(
                        record,
                        UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE,
                        "GitHub Actions failed at $step, but did not provide an actionable source diagnostic.",
                        CloudMessageKey.NO_ACTIONABLE_LOG,
                        listOf(step),
                    )
                }
                if (attempt >= config.maxRepairAttempts) {
                    return fail(
                        record,
                        UnrecoverableBuildReason.MAX_ATTEMPTS,
                        "Automatic repair stopped after ${config.maxRepairAttempts} attempts.",
                    )
                }

                suspend fun stillOwnsRepairTarget(): Boolean =
                    tokenProvider.token() == token &&
                        CloudArtifactProof.exactCommit(publisher.currentHead().orEmpty(), completed.headSha) &&
                        GitHubRemote.fullName(publisher.remoteUrl()).equals(repositoryState.fullName, ignoreCase = true) &&
                        (!scopedBuild || CloudArtifactProof.exactCommit(publisher.checkedAndroidBuildRoot(repositoryState, scopeStillBound), completed.headSha) &&
                            CloudArtifactProof.exactCommit(completed.headSha,
                                api.branchHead(token, repositoryState.fullName, repositoryState.defaultBranch)))

                if (!stillOwnsRepairTarget() || scopedBuild && publisher.checkedAndroidBuildChanges()) {
                    return fail(record, UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE,
                        "The source commit or GitHub destination changed during the build. No automatic patch was started.")
                }

                attempt += 1
                val prompt = BuildLogParser.repairPrompt(
                    projectName = projectName,
                    branch = repositoryState.defaultBranch,
                    commitSha = completed.headSha,
                    diagnostics = diagnostics,
                    attempt = attempt,
                ) + if (scopedBuild) "\nRepair Android source/tests/resources or Gradle configuration only. " +
                    "Do not modify signing, CI workflows, Git settings, secrets, or publish changes yourself." else ""
                record = record.copy(
                    status = CloudBuildStatus.AI_FIXING,
                    message = "AI is fixing the build error (attempt $attempt)",
                    messageKey = CloudMessageKey.AI_FIXING,
                    messageArgs = listOf(attempt.toString()),
                    attempt = attempt,
                    repairAttempts = record.repairAttempts + BuildRepairAttempt(
                        attempt = attempt,
                        sha = completed.headSha,
                        summary = diagnostics.firstOrNull()?.message?.take(200) ?: "Build failed",
                        diagnostics = diagnostics.take(12),
                        atMillis = clock(),
                    ),
                    updatedAtMillis = clock(),
                ).also(::publishRecord)
                onProgress(
                    CloudBuildProgress(
                        projectId = projectId,
                        status = CloudBuildStatus.AI_FIXING,
                        message = record.message,
                        messageKey = record.messageKey,
                        messageArgs = record.messageArgs,
                        runId = completed.id,
                        headSha = completed.headSha,
                        runNumber = completed.runNumber,
                        runHtmlUrl = completed.htmlUrl,
                        attempt = attempt,
                        logTail = record.logTail,
                        record = record,
                    ),
                )

                val fixed = try {
                    fixer(diagnostics, prompt, attempt)
                } catch (error: Throwable) {
                    if (error is CancellationException) throw error
                    false
                }
                if (!fixed) {
                    return fail(record, UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE, "The AI could not produce a verified fix for this failure.")
                }

                if (!stillOwnsRepairTarget()) {
                    return fail(record, UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE,
                        "The source commit or GitHub destination changed during repair. Local edits were not pushed.")
                }

                record = record.copy(
                    status = CloudBuildStatus.PUSHING_CHANGES,
                    message = "Pushing the AI fix",
                    messageKey = CloudMessageKey.PUSHING_FIX,
                    updatedAtMillis = clock(),
                ).also(::publishRecord)
                val fixMessage = "fix(android): repair GitHub Actions build failure\n\n" +
                    "Repair attempt $attempt for commit ${completed.headSha.take(12)}"
                sha = try {
                    val (resultSha, didPush) = if (scopedBuild)
                        publisher.publishScopedAndroid(fixMessage, repositoryState, scopeStillBound)
                    else publisher.publish(fixMessage, repositoryState.defaultBranch)
                    pushed = didPush || resultSha != completed.headSha
                    resultSha
                } catch (error: Throwable) {
                    if (error is CancellationException) throw error
                    return fail(
                        record.copy(lastError = error.message),
                        UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE,
                        error.message ?: "Could not push the AI fix",
                    )
                }
                if (CloudArtifactProof.exactCommit(sha, completed.headSha)) {
                    return fail(
                        record,
                        UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE,
                        "The AI reported a fix but no project files changed, so the failed build was not retried.",
                    )
                }
                repositoryState = repositoryState.copy(lastPushedSha = sha)
                store.saveRepository(repositoryState)
                record = record.copy(
                    status = CloudBuildStatus.WAITING_FOR_ACTIONS,
                    message = "Waiting for GitHub Actions to build the fix",
                    messageKey = CloudMessageKey.WAITING_FOR_FIX,
                    headSha = sha,
                    updatedAtMillis = clock(),
                ).also(::publishRecord)
            }
        } catch (error: CancellationException) {
            store.saveRecord(
                record.copy(
                    status = CloudBuildStatus.FAILED,
                    message = "Cloud build cancelled",
                    messageKey = CloudMessageKey.CANCELLED,
                    finishedAtMillis = clock(),
                    updatedAtMillis = clock(),
                ),
            )
            throw error
        } catch (error: Throwable) {
            return fail(
                record,
                classificationFor(error),
                error.message ?: "Cloud build failed",
            )
        }
    }

    // --- monitoring ----------------------------------------------------------

    private suspend fun awaitSigningRetry(
        token: String,
        repository: ProjectRepository,
        before: GitHubWorkflowRun,
    ): GitHubWorkflowRun? {
        val deadline = clock() + 90_000L
        repeat(19) {
            val observed = api.workflowRun(token, repository.fullName, before.id)
            if (observed.id != before.id || observed.workflowId != before.workflowId ||
                !CloudArtifactProof.exactCommit(observed.headSha, before.headSha)) return null
            if (observed.runAttempt > before.runAttempt) {
                return observed.takeIf { it.runAttempt == before.runAttempt + 1 }
            }
            if (clock() >= deadline) return null
            sleeper(5_000)
        }
        return null
    }

    private suspend fun discoverWorkflowId(token: String, repository: ProjectRepository): Long? {
        val targetPath = repository.workflowFile.ifBlank { AndroidWorkflowTemplate.WORKFLOW_PATH }
        val deadline = clock() + config.workflowDiscoveryTimeoutMs
        var delayMs = config.initialPollMs
        while (clock() < deadline) {
            runCatching { api.workflowId(token, repository.fullName, targetPath) }
                .getOrNull()?.let { return it }
            sleeper(delayMs)
            delayMs = nextDelay(delayMs)
        }
        return null
    }

    /**
     * Reuses GitHub Actions' automatic `event=push` workflow run whenever the repository
     * already auto-builds on push, polling with backoff to handle GitHub's run creation delay.
     *
     * NEVER calls `workflow_dispatch` redundantly after a push that triggers an auto-build,
     * and NEVER auto-dispatches when workflow trigger inspection failed or the same commit
     * SHA was already dispatched (persistent idempotency).
     */
    private suspend fun startOrFindRun(
        token: String,
        repository: ProjectRepository,
        workflowId: Long?,
        sha: String,
        projectId: String,
        pushed: Boolean = true,
        triggerInfo: WorkflowTriggerInfo = WorkflowTriggerInfo(
            workflowPath = repository.workflowFile,
            hasPushTrigger = true,
            hasManualDispatch = true,
            inspectionSucceeded = true,
        ),
    ): GitHubWorkflowRun? {
        val branch = repository.defaultBranch.ifBlank { ProjectRepository.DEFAULT_BRANCH }
        val reusePushAutoBuild = triggerInfo.shouldReusePushAutoBuild(branch, pushed)
        val allowManualFallback = triggerInfo.canFallbackToManualDispatch(branch, pushed)

        // When a push auto-build is expected without path filters, wait for the full discovery
        // window with backoff and NEVER trigger a duplicate workflow_dispatch.
        val waitWindowMs = if (reusePushAutoBuild && !triggerInfo.hasPathFilters) {
            config.workflowDiscoveryTimeoutMs
        } else {
            config.runDiscoveryGraceMs
        }
        awaitRun(
            token = token,
            repository = repository,
            workflowId = workflowId,
            sha = sha,
            timeoutMs = waitWindowMs,
            preferPushEvent = pushed,
        )?.let { return it }

        if (workflowId == null) {
            return awaitRun(
                token = token,
                repository = repository,
                workflowId = null,
                sha = sha,
                timeoutMs = config.workflowDiscoveryTimeoutMs,
                preferPushEvent = pushed,
            )
        }

        // Strict guard: do NOT call workflow_dispatch when push auto-build should handle it,
        // when trigger inspection failed, or when this exact commit SHA was already dispatched.
        if (!allowManualFallback || store.hasDispatched(projectId, sha)) {
            return null
        }

        onProgress(
            CloudBuildProgress(
                projectId = projectId,
                status = CloudBuildStatus.WAITING_FOR_ACTIONS,
                message = "Starting the GitHub Actions workflow",
                messageKey = CloudMessageKey.DISPATCHING_WORKFLOW,
            ),
        )
        val dispatched = runCatching {
            api.dispatchWorkflow(token, repository.fullName, workflowId, branch)
        }
        if (dispatched.isSuccess) {
            // Persist the idempotency marker only after GitHub accepted the dispatch. Marking it
            // before meant a transient rejection (network drop, 5xx, revoked token) left the commit
            // permanently marked as "already dispatched", so every retry polled for a run that was
            // never started and eventually timed out instead of trying again.
            store.markDispatched(projectId, sha)
        }
        val run = awaitRun(
            token = token,
            repository = repository,
            workflowId = workflowId,
            sha = sha,
            timeoutMs = config.workflowDiscoveryTimeoutMs,
            preferPushEvent = false,
        )
        if (run == null) {
            val failure = dispatched.exceptionOrNull()
            if (failure != null) {
                throw IllegalStateException(
                    "GitHub did not start a build for this commit. " + dispatchFailureReason(failure),
                )
            }
        }
        return run
    }

    /** Turns a dispatch failure into something the user can act on. */
    private suspend fun rerunCurrentCommit(
        token: String,
        repository: ProjectRepository,
        workflowId: Long,
        sha: String,
        triggerInfo: WorkflowTriggerInfo,
    ): GitHubWorkflowRun? {
        val branch = repository.defaultBranch
        check(CloudArtifactProof.exactCommit(sha, api.branchHead(token, repository.fullName, branch))) {
            "The GitHub branch changed before the rebuild."
        }
        fun matches(run: GitHubWorkflowRun, exactId: Long? = null): Boolean =
            AndroidRebuildEvidence.matches(run, workflowId, branch, sha, exactId)
        val previous = api.workflowRuns(token, repository.fullName, workflowId, sha)
            .filter { matches(it) }.maxByOrNull { it.id }
        if (previous != null && !previous.completed) return previous
        val acknowledgedId = if (previous != null) {
            api.rerunWorkflow(token, repository.fullName, previous.id)
            previous.id
        } else {
            // No run exists for this HEAD. The usual dispatch guard prevents duplicate requests.
            return startOrFindRun(token, repository, workflowId, sha, repository.projectId,
                pushed = false, triggerInfo = triggerInfo)?.takeIf { matches(it) }
        }
        val deadline = clock() + config.workflowDiscoveryTimeoutMs
        var wait = config.initialPollMs
        while (clock() < deadline) {
            val fresh = api.workflowRun(token, repository.fullName, acknowledgedId)
            if (matches(fresh, acknowledgedId) && AndroidRebuildEvidence.isNewAttempt(previous, fresh)) return fresh
            sleeper(wait)
            wait = nextDelay(wait)
        }
        return null
    }

    private fun dispatchFailureReason(error: Throwable): String = when {
        RemoteExecutionBlocker.actionsDisabled(error) -> RemoteExecutionBlocker.ACTIONS_DISABLED.guidance
        error is GitHubApiException && (error.rateLimited || error.statusCode == 429) -> RemoteExecutionBlocker.RATE_LIMITED.guidance
        error is GitHubApiException && error.notFound ->
            "The repository workflow has no workflow_dispatch trigger, so Orqen cannot start it manually. " +
                "Allow Orqen to install its own workflow, or push a change that the workflow builds automatically."
        error is GitHubApiException && (error.forbidden || error.unauthorized) ->
            "The connected GitHub account may not run this workflow. Reconnect GitHub and grant Actions access."
        error is GitHubApiException && error.conflict ->
            "GitHub rejected the build request for this branch. Check that the repository's default branch exists and matches the project."
        else -> error.message?.take(300) ?: "The workflow could not be started."
    }

    private suspend fun awaitRun(
        token: String,
        repository: ProjectRepository,
        workflowId: Long?,
        sha: String,
        timeoutMs: Long = config.workflowDiscoveryTimeoutMs,
        preferPushEvent: Boolean = true,
    ): GitHubWorkflowRun? {
        val deadline = clock() + timeoutMs
        var delayMs = config.initialPollMs
        while (clock() < deadline) {
            val runs = runCatching { api.workflowRuns(token, repository.fullName, workflowId, sha) }
                .getOrElse { error ->
                    if (error is GitHubApiException && (error.unauthorized || error.forbidden)) throw error
                    emptyList()
                }
            val matchingSha = runs
                .filter { CloudArtifactProof.exactCommit(it.headSha, sha) && it.workflowId > 0 && it.id > 0 }
                .filter { workflowId == null || it.workflowId == workflowId }
            val match = if (preferPushEvent) {
                matchingSha.filter { it.event.equals("push", ignoreCase = true) }.maxByOrNull { it.id }
                    ?: matchingSha.maxByOrNull { it.id }
            } else {
                matchingSha.maxByOrNull { it.id }
            }
            if (match != null) return match
            sleeper(delayMs)
            delayMs = nextDelay(delayMs)
        }
        return null
    }

    private suspend fun awaitCompletion(
        token: String,
        repository: ProjectRepository,
        run: GitHubWorkflowRun,
        projectId: String,
    ): GitHubWorkflowRun? {
        val deadline = clock() + config.runTimeoutMs
        var delayMs = config.initialPollMs
        var current = run
        while (clock() < deadline) {
            if (current.completed) return current
            val jobs = runCatching { api.jobs(token, repository.fullName, current.id) }.getOrDefault(emptyList())
            val runningStep = jobs.asSequence()
                .flatMap { it.steps.asSequence() }
                .firstOrNull { it.status.equals("in_progress", ignoreCase = true) }
            val stage = when {
                runningStep?.name?.contains("test", ignoreCase = true) == true -> CloudBuildStatus.RUNNING_TESTS
                current.inProgress -> CloudBuildStatus.BUILDING_APK
                else -> CloudBuildStatus.WAITING_FOR_ACTIONS
            }
            onProgress(
                CloudBuildProgress(
                    projectId = projectId,
                    status = stage,
                    message = runningStep?.name?.let { "GitHub Actions: $it" },
                    messageKey = runningStep?.name?.let { CloudMessageKey.STEP },
                    messageArgs = listOfNotNull(runningStep?.name),
                    runId = current.id,
                    headSha = current.headSha,
                    runNumber = current.runNumber,
                    runHtmlUrl = current.htmlUrl,
                ),
            )
            sleeper(delayMs)
            delayMs = nextDelay(delayMs)
            val fresh = runCatching { api.workflowRun(token, repository.fullName, current.id) }
                .getOrElse { error ->
                    if (error is CancellationException || error is GitHubApiException && (error.unauthorized || error.forbidden)) throw error
                    null
                }
            if (fresh != null) {
                current = fresh
                val stamp = clock()
                store.loadRecord(projectId)?.takeIf { it.runId == run.id && !it.status.isTerminal }?.let {
                    val snapshot = it.copy(lastPollAtMillis = stamp,
                        lastSuccessfulSyncAtMillis = stamp, updatedAtMillis = stamp)
                    store.saveRecord(snapshot)
                    onProgress(CloudBuildProgress(projectId, snapshot.status, record = snapshot,
                        runId = snapshot.runId, headSha = snapshot.headSha))
                }
            }
        }
        return current.takeIf { it.completed }
    }

    private data class FailedRunLog(
        val text: String,
        val failedStep: String?,
        val signingJobFailed: Boolean,
        val signingSkipped: Boolean,
    ) {
        val signingDiagnosis: SigningFailureDiagnosis?
            get() = if (signingSkipped) null else BuildLogParser.signingFailureDiagnosis(text)
    }

    private inline fun <T> readGitHubEvidence(read: () -> T): T? = try {
        read()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private suspend fun collectFailureLog(token: String, repository: ProjectRepository, run: GitHubWorkflowRun): FailedRunLog {
        var last: FailedRunLog? = null
        repeat(3) { probe ->
            if (probe > 0) sleeper(2_000L * probe)
            val jobs = readGitHubEvidence {
                api.jobsForAttempt(token, repository.fullName, run.id, run.runAttempt)
            }.orEmpty()
            val failed = jobs.filter { it.failed }
            val signingSkipped = jobs.any {
                it.name == "Sign APK with the original project key" && it.conclusion.equals("skipped", true)
            } && failed.any { it.name == "Build APK" }
            val signingFailed = failedSigningJob(jobs) != null
            val failedSteps = failed.flatMap { job ->
                job.steps.filter { it.number > 0 && it.conclusion.equals("failure", true) }
                    .map { job to it }
            }.sortedByDescending { (_, step) -> step.name == AndroidWorkflowTemplate.VERIFY_SIGNING_STEP }
                .take(4)
            val failedName = failedSteps.firstOrNull()?.second?.name ?: failed.firstOrNull()?.name
            val archiveLogs = if (failedSteps.isEmpty()) emptyList() else readGitHubEvidence {
                val archive = File.createTempFile("orqen-build-logs-", ".zip")
                try {
                    if (!api.downloadRunAttemptLogs(token, repository.fullName, run.id, run.runAttempt, archive)) emptyList()
                    else failedSteps.mapNotNull { (job, step) ->
                        readGitHubEvidence {
                            CloudStepLogArchive.read(archive, CloudStepLogTarget(
                                CloudRunTimelineTarget(repository.projectId, repository.fullName, run.id, run.headSha),
                                run.runAttempt, job.id, job.name, step.number, step.name,
                            ))
                        }?.takeIf(String::isNotBlank)
                    }
                } finally {
                    archive.delete()
                }
            }.orEmpty()
            val stepLogs = archiveLogs.ifEmpty {
                failedSteps.mapNotNull { (job, step) ->
                    readGitHubEvidence {
                        api.failedStepLog(token, repository.fullName, job.id, step.number)
                    }?.takeIf(String::isNotBlank)
                }
            }
            val focusedLog = stepLogs.joinToString("\n\n")
            val jobLog = if (focusedLog.isNotBlank() && (
                    BuildLogParser.actionable(BuildLogParser.extract(focusedLog)).isNotEmpty() ||
                        !signingSkipped && BuildLogParser.containsSigningFailure(focusedLog)
                )) "" else failed.take(3).mapNotNull { job ->
                readGitHubEvidence { api.jobLog(token, repository.fullName, job.id) }
                    ?.takeIf(String::isNotBlank)
            }.joinToString("\n\n")
            val log = when {
                focusedLog.isBlank() -> jobLog
                jobLog.isBlank() -> focusedLog
                // Prefer the exact failed step. A job-wide log includes echoed commands
                // and earlier setup, useful only if the step log omitted diagnostics.
                BuildLogParser.actionable(BuildLogParser.extract(jobLog)).isNotEmpty() -> jobLog
                else -> focusedLog
            }
            val report = FailedRunLog(log.ifBlank {
                failed.joinToString("\n") { "Job ${it.name}: ${it.conclusion ?: it.status}" }
            }, failedName, signingFailed, signingSkipped)
            if (report.signingJobFailed || report.signingDiagnosis != null ||
                BuildLogParser.actionable(BuildLogParser.extract(log)).isNotEmpty() ||
                BuildLogParser.unrecoverableReason(log, allowSigningMarker = !signingSkipped) != null
            ) return report
            if (last == null || log.isNotBlank() || failedName != null) last = report
        }
        return requireNotNull(last)
    }

    /** Only the expected step from the authenticated run attempt counts; skipped/absent is unknown. */
    private fun testedRun(token: String, repository: ProjectRepository, run: GitHubWorkflowRun): Boolean =
        try {
            val tests = api.jobsForAttempt(token, repository.fullName, run.id, run.runAttempt)
                .flatMap { it.steps }.filter { it.name == "Run unit tests" }
            tests.isNotEmpty() && tests.all {
                it.status.equals("completed", true) && it.conclusion.equals("success", true)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }

    // --- artifacts -----------------------------------------------------------

    private class UnverifiedCloudArtifact(message: String) : IllegalStateException(message)

    private fun downloadApk(
        token: String,
        repository: ProjectRepository,
        run: GitHubWorkflowRun,
        record: CloudBuildRecord,
        root: File,
        expectedSigner: String? = null,
        preservePrevious: Boolean = false,
    ): DownloadedApk? {
        val artifacts = try {
            api.artifacts(token, repository.fullName, run.id)
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: GitHubApiException) {
            if (failure.unauthorized || failure.forbidden) throw failure
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }.filterNot { it.expired || it.name.startsWith("signing-input-", ignoreCase = true) }
        val candidates = artifacts
            .filter { it.id > 0 && it.archiveDownloadUrl.isNotBlank() }
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<GitHubArtifact> {
                    it.name.startsWith("orqen-debug-apk", ignoreCase = true) ||
                        it.name.startsWith(AndroidWorkflowTemplate.APK_ARTIFACT_NAME, ignoreCase = true)
                }.thenByDescending { it.id },
            )
        if (candidates.isEmpty()) return null
        record.apkPath?.let { path ->
            val existing = File(path)
            val proof = record.apkProof
            if (record.status == CloudBuildStatus.SUCCEEDED && proof != null &&
                (expectedSigner == null || expectedSigner.equals(proof.signerSha256, true)) &&
                proof.matches(record, repository.fullName, run.headSha) &&
                proof.runAttempt == run.runAttempt && proof.runId == run.id &&
                proof.workflowId == run.workflowId && candidates.any { it.id == proof.artifactId } &&
                CloudCompletionPolicy.hasIntactArtifact(record)
            ) {
                return DownloadedApk(existing, proof.sha256, existing.length(), record.apkPackageName,
                    record.apkVersionName, proof = proof)
            }
        }

        val projectApkDir = File(root, "apk").apply { mkdirs() }
        val directory = File(root, config.artifactDirectory).apply { mkdirs() }

        // GitHub's run-scoped list can include artifacts from earlier attempts. A
        // higher ID or preferred name is only a download hint, not provenance.
        // Probe a bounded set and accept only identity proven for this attempt.
        var verified: VerifiedArtifactCandidate? = null
        var invalid: UnverifiedCloudArtifact? = null
        for (candidate in candidates.take(4)) {
            try {
                verified = verifyArtifactCandidate(token, repository, run, candidate, projectApkDir)
                if (verified != null && expectedSigner != null && !expectedSigner.equals(verified.proof.signerSha256, true)) {
                    verified = null
                    invalid = UnverifiedCloudArtifact("The APK signature did not match the project key saved by Orqen.")
                }
                if (verified != null) break
            } catch (failure: UnverifiedCloudArtifact) {
                invalid = failure
            }
        }
        val (extracted, proof, identity) = verified ?: run {
            if (invalid != null) throw invalid
            return null
        }
        val computedSha = proof.sha256

        // Only now that the new APK is verified is it safe to drop the previous one.
        if (!preservePrevious) clearPreviousApkFiles(projectApkDir)
        val safeName = sanitizeFileName(extracted.apkName.ifBlank { "app-${run.runNumber}.apk" })
            .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
        val versionedName = safeName.removeSuffix(".apk") + "-b${run.runNumber}.apk"
        val projectApkName = if (preservePrevious) versionedName else safeName
        val projectApkFile = writeAtomicFile(projectApkDir, projectApkName, extracted.apkBytes)
        val destination = writeAtomicFile(directory, versionedName, extracted.apkBytes)
        File(directory, "$versionedName.sha256").writeText("$computedSha  $versionedName\n")
        File(projectApkDir, "$projectApkName.sha256").writeText("$computedSha  $projectApkName\n")
        val metadata = runCatching { org.json.JSONObject(extracted.metadataJson.orEmpty()) }
            .getOrDefault(org.json.JSONObject())
        metadata.put("orqenRunId", run.id)
        metadata.put("orqenRunNumber", run.runNumber)
        metadata.put("orqenCommit", run.headSha)
        metadata.put("orqenRepository", repository.fullName)
        metadata.put("verifiedSha256", computedSha)
        metadata.put("projectApkPath", projectApkFile.absolutePath)
        metadata.put("downloadedAtMillis", clock())
        File(directory, AndroidWorkflowTemplate.METADATA_FILE).writeText(metadata.toString(2))
        return DownloadedApk(destination, computedSha, destination.length(), identity.packageName,
            identity.versionName, File(directory, AndroidWorkflowTemplate.METADATA_FILE), proof)
    }

    private data class VerifiedArtifactCandidate(
        val extracted: ArtifactExtractor.Extracted,
        val proof: CloudArtifactProof,
        val identity: VerifiedApkIdentity,
    )

    private fun verifyArtifactCandidate(
        token: String,
        repository: ProjectRepository,
        run: GitHubWorkflowRun,
        artifact: GitHubArtifact,
        directory: File,
    ): VerifiedArtifactCandidate? {
        val archive = File.createTempFile(".orqen-artifact-", ".zip", directory)
        val extracted = try {
            val received = try {
                api.downloadArtifactToFile(token, artifact.archiveDownloadUrl, archive)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: GitHubApiException) {
                if (failure.unauthorized || failure.forbidden) throw failure
                false
            } catch (_: Exception) {
                false
            }
            if (!received) return null
            runCatching { ArtifactExtractor.extractApk(archive) }.getOrNull()
        } finally {
            archive.delete()
        } ?: throw UnverifiedCloudArtifact("Unverified APK: the downloaded archive is not a valid APK artifact.")
        val digest = ArtifactExtractor.sha256(extracted.apkBytes)
        val (proof, expectedPackage) = CloudArtifactVerification.metadata(
            extracted.metadataJson, repository, run, artifact, digest, extracted.apkBytes.size.toLong(),
        ) ?: throw UnverifiedCloudArtifact("Unverified APK: the artifact has incomplete or mismatched provenance.")
        if (!isValidApk(extracted.apkBytes)) throw UnverifiedCloudArtifact("Unverified APK: invalid APK file.")
        val candidate = File.createTempFile("orqen-signature-", ".apk")
        val identity = try {
            candidate.writeBytes(extracted.apkBytes)
            try {
                apkIdentityVerifier.verify(candidate, expectedPackage, proof.signerSha256)
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                null
            }
        } finally {
            candidate.delete()
        } ?: throw UnverifiedCloudArtifact("Unverified APK: the certificate or package did not verify.")
        return VerifiedArtifactCandidate(extracted, proof, identity)
    }

    private fun clearPreviousApkFiles(directory: File) {
        directory.listFiles()?.forEach { stale ->
            if (stale.isFile && (
                    stale.name.endsWith(".apk", ignoreCase = true) ||
                        stale.name.endsWith(".apk.sha256", ignoreCase = true) ||
                        stale.name.endsWith(".zip", ignoreCase = true)
                    )
            ) {
                stale.delete()
            }
        }
    }

    private fun writeAtomicFile(directory: File, fileName: String, bytes: ByteArray): File {
        val destination = File(directory, fileName)
        val temporary = File(directory, ".$fileName.tmp")
        temporary.writeBytes(bytes)
        if (!temporary.renameTo(destination)) {
            temporary.copyTo(destination, overwrite = true)
            temporary.delete()
        }
        return destination
    }

    private fun isValidApk(bytes: ByteArray): Boolean = runCatching {
        val temporary = File.createTempFile("orqen-apk-verify", ".apk")
        try {
            temporary.writeBytes(bytes)
            ZipFile(temporary).use { zip -> zip.getEntry("AndroidManifest.xml") != null }
        } finally {
            temporary.delete()
        }
    }.getOrDefault(false)

    // --- persistence helpers -------------------------------------------------

    private fun publishRecord(record: CloudBuildRecord) {
        store.saveRecord(record)
        onProgress(
            CloudBuildProgress(
                projectId = record.projectId,
                status = record.status,
                message = record.message,
                messageKey = record.messageKey,
                messageArgs = record.messageArgs,
                runId = record.runId,
                headSha = record.headSha,
                runNumber = record.runNumber,
                runHtmlUrl = record.runHtmlUrl,
                attempt = record.attempt,
                logTail = record.logTail,
                record = record,
                testsPassed = record.testsPassed,
            ),
        )
    }

    private fun persistLog(root: File, run: GitHubWorkflowRun, log: String): File? = runCatching {
        val directory = File(root, ".orqen/artifacts/logs").apply { mkdirs() }
        File(directory, "run-${run.id}.log").apply { writeText(log) }
    }.getOrNull()

    private fun fail(
        record: CloudBuildRecord,
        reason: UnrecoverableBuildReason,
        message: String,
        key: CloudMessageKey? = null,
        args: List<String> = emptyList(),
    ): CloudBuildOutcome.Failure {
        val terminalStatus = if (reason == UnrecoverableBuildReason.CANCELLED) {
            CloudBuildStatus.FAILED
        } else {
            CloudBuildStatus.BLOCKED
        }
        val failed = record.copy(
            status = terminalStatus,
            blockedReason = reason,
            message = message,
            messageKey = key ?: when (reason) {
                UnrecoverableBuildReason.WORKFLOW_WRITE_PERMISSION -> CloudMessageKey.WORKFLOW_WRITE_PERMISSION
                UnrecoverableBuildReason.SIGNING_IDENTITY -> CloudMessageKey.SIGNING_IDENTITY
                else -> null
            },
            messageArgs = args,
            lastError = message,
            finishedAtMillis = clock(),
            updatedAtMillis = clock(),
        ).also(::publishRecord)
        return CloudBuildOutcome.Failure(failed, reason, message)
    }

    private fun classificationFor(error: Throwable): UnrecoverableBuildReason = when (error) {
        is WorkflowWritePermissionException -> UnrecoverableBuildReason.WORKFLOW_WRITE_PERMISSION
        is GitHubApiException -> when {
            error.unauthorized -> UnrecoverableBuildReason.GITHUB_AUTHENTICATION
            error.forbidden || error.notFound -> UnrecoverableBuildReason.MISSING_PERMISSIONS
            error.rateLimited || error.statusCode == 429 -> UnrecoverableBuildReason.EXHAUSTED_QUOTA
            error.statusCode in 500..599 -> UnrecoverableBuildReason.GITHUB_SERVICE_UNAVAILABLE
            else -> UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE
        }
        is java.net.UnknownHostException, is java.net.SocketTimeoutException,
        is java.net.ConnectException -> UnrecoverableBuildReason.NETWORK_UNAVAILABLE
        else -> UnrecoverableBuildReason.NON_ACTIONABLE_FAILURE
    }

    private fun nextDelay(current: Long): Long = (current * 2).coerceAtMost(config.maxPollMs)

    private fun identityFailuresExceeded(count: Int): Boolean = count >= config.maxIdenticalFailures

    companion object {
        fun sanitizeRepositoryName(raw: String): String = raw.trim()
            .replace(Regex("\\s+"), "-")
            .replace(Regex("[^A-Za-z0-9._-]"), "-")
            .replace(Regex("-{2,}"), "-")
            .trim('-', '.', '_')
            .take(100)

        fun sanitizeFileName(raw: String): String = raw
            .substringAfterLast('/')
            .replace(Regex("[^A-Za-z0-9._-]"), "-")
            .trim('-', '.')
            .ifBlank { "app.apk" }
    }
}
