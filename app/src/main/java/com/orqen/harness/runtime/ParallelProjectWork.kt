package com.orqen.harness.runtime

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import com.orqen.harness.R
import com.orqen.harness.data.AgentSettingsStore
import com.orqen.harness.data.AppPreferences
import com.orqen.harness.model.*
import com.orqen.harness.network.ProviderApiClient
import com.orqen.harness.ui.AppStrings
import com.orqen.harness.ui.AiStatusPlan
import com.orqen.harness.ui.AiStatusRecovery
import com.orqen.harness.ui.WorkspaceFileActivity
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal object ParallelProjectPolicy {
    private fun group(kind: ProviderKind) =
        if (kind == ProviderKind.CLAUDE) ProviderKind.ANTHROPIC else kind

    fun sharesProvider(primary: ProviderKind?, secondary: ProviderKind): Boolean =
        primary != null && group(primary) == group(secondary)

    fun order(primary: ProviderKind?, available: List<ProviderProfile>): List<ProviderProfile> =
        available.distinctBy { it.kind }.sortedBy { sharesProvider(primary, it.kind) }

    fun sharesProfile(primary: ProviderProfile?, secondary: ProviderProfile): Boolean =
        if (primary?.kind == ProviderKind.CUSTOM && secondary.kind == ProviderKind.CUSTOM)
            primary.selectionId == secondary.selectionId
        else sharesProvider(primary?.kind, secondary.kind)

    fun sharesSelection(kind: ProviderKind, selection: String, candidate: ProviderProfile): Boolean =
        if (kind == ProviderKind.CUSTOM && candidate.kind == ProviderKind.CUSTOM)
            selection == candidate.selectionId
        else sharesProvider(kind, candidate.kind)

    fun canReserve(root: Path, occupied: List<Path>): Boolean =
        occupied.all { isolatedWorkspaces(it, root) }

    fun orderProfiles(primary: ProviderProfile?, available: List<ProviderProfile>): List<ProviderProfile> =
        available.distinctBy { it.selectionId }.sortedBy { sharesProfile(primary, it) }

    fun isolatedWorkspaces(primary: Path, secondary: Path): Boolean =
        !primary.startsWith(secondary) && !secondary.startsWith(primary)
}

internal data class ParallelProjectSnapshot(
    val id: String,
    val projectId: String,
    val chatId: String,
    val projectName: String,
    val provider: ProviderKind,
    val model: String,
    val running: Boolean = true,
    val approval: ToolRequest? = null,
    val activity: String = "",
    val messages: List<ChatMessage>? = null,
    val problem: String? = null,
    val toolReceipts: List<ActivityItem> = emptyList(),
    val fileOnly: Boolean = false,
    val resumableJournal: Boolean = false,
    val interrupted: Boolean = false,
    val providerLabel: String = provider.title,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val resultText: String = "",
    val liveAnswer: String = "",
    val userMessageId: String = "",
    val providerSelection: String = provider.name,
    val liveFile: WorkspaceFileActivity? = null,
    val plan: ActivityItem? = null,
    val recoveryPlans: List<ActivityItem> = emptyList(),
    val changedPaths: List<String> = emptyList(),
    val finishedAtMillis: Long? = null,
    val outstandingPlan: Boolean = false,
    val completion: ParallelCompletion? = null,
    val phase: RunPhase = RunPhase.PREPARING_RUNTIME,
    val deferredApkTaskId: String? = null,
)

/** Bounded independent Managed API lanes. The primary CLI, browser, build and notification owners are untouched. */
internal object ParallelProjectWork {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = MutableStateFlow<Map<String, ParallelProjectSnapshot>>(emptyMap())
    val snapshots: StateFlow<Map<String, ParallelProjectSnapshot>> get() = state
    private val mutex = Any()
    private val requests = mutableMapOf<String, Request>()
    private val runners = mutableMapOf<String, Job>()
    private val engines = mutableMapOf<String, ManagedDshSession>()
    // Keep detached voice completion evidence long enough for the durable queue to reconcile,
    // even if the user immediately sends a new message in the same project.
    private val completedVoiceRuns = linkedMapOf<String, ParallelProjectSnapshot>()
    fun recentVoiceCompletions() = synchronized(mutex) { completedVoiceRuns.values.toList() }
    const val MAX_EXTRA_PROJECTS = 2

    fun forProject(projectId: String?) = state.value[projectId]
    fun forRun(runId: String?) = state.value.values.firstOrNull { it.id == runId }
    fun matchingProviders(profile: ProviderProfile): List<ParallelProjectSnapshot> =
        state.value.values.filter { it.running && ParallelProjectPolicy.sharesSelection(it.provider,
            it.providerSelection, profile) }

    private data class Request(
        val view: ParallelProjectSnapshot,
        val root: File,
        val base: File,
        val prompt: String,
        val profile: ProviderProfile,
        val route: ManagedDshRoute,
        val key: String,
        val mode: PermissionMode,
        val workspaceStillBound: (() -> Boolean)?,
        val restrictedVoice: Boolean,
        val continuation: GlobalVoiceJournalRun?,
        val currentChatRows: List<ChatMessage>?,
        val attachments: List<ChatAttachment>,
        val projectAgent: AgentKind?,
    )

    fun owns(projectId: String): Boolean = forProject(projectId)?.running == true
    fun busy(): Boolean = state.value.values.any { it.running }
    fun full(): Boolean = state.value.values.count { it.running } >= MAX_EXTRA_PROJECTS
    fun forget(projectId: String, chatIds: Set<String>? = null) = synchronized(mutex) {
        val current = forProject(projectId) ?: return@synchronized
        if (!current.running && (chatIds == null || current.chatId in chatIds))
            state.value = state.value - projectId
    }

    fun start(
        app: Application, project: Project, chat: ProjectChat, originalRoot: File,
        primaryRoot: File, profile: ProviderProfile, secret: String, prompt: String,
        workspaceStillBound: (() -> Boolean)? = null,
        restrictedVoice: Boolean = false,
        continuation: GlobalVoiceJournalRun? = null,
        currentChatRows: List<ChatMessage>? = null,
        confirmedParallelRuns: Set<String> = emptySet(),
        attachments: List<ChatAttachment> = emptyList(),
        projectAgent: AgentKind? = null,
    ): Boolean {
        if (workspaceStillBound?.invoke() == false || (continuation != null && !restrictedVoice)) return false
        val route = ManagedDshRoute.from(profile) ?: return false
        // Neither lane can be mapped into the other root, including via symlinks.
        val workspaces = File(app.filesDir, "workspaces").canonicalFile.toPath()
        val rawBase = workspaces.resolve(project.id)
        if (Files.isSymbolicLink(rawBase)) return false
        val base = rawBase.toFile().canonicalFile
        val root = originalRoot.canonicalFile
        if (!root.isDirectory || base.toPath().parent != workspaces ||
            !root.toPath().startsWith(base.toPath()) ||
            !ParallelProjectPolicy.isolatedWorkspaces(primaryRoot.canonicalFile.toPath(), base.toPath())) return false
        if (secret.isBlank() || prompt.isBlank() || prompt.length > 12_000) return false
        if (attachments.isNotEmpty() && (restrictedVoice || !ProjectLocalFiles.attachments(root.toPath(), chat.id, attachments)))
            return false
        val id = UUID.randomUUID().toString()
        val view = ParallelProjectSnapshot(id, project.id, chat.id, project.name, profile.kind, profile.model,
            fileOnly = workspaceStillBound != null || restrictedVoice, providerLabel = profile.connectionLabel,
            providerSelection = profile.selectionId,
            userMessageId = continuation?.let { "assistant-task:${it.taskId}" } ?: "assistant-task:$id")
        val settings = AgentSettingsStore(AppPreferences(app))
        val mode = settings.projectPermissionMode(project.id).let {
            if (it == PermissionMode.FULL_ACCESS && !settings.explicitlyAllowsMaximumProjectAutomation(project.id))
                PermissionMode.FULL_AUTO else it
        }
        synchronized(mutex) {
            if (full() || owns(project.id) ||
                matchingProviders(profile).any { it.id !in confirmedParallelRuns } ||
                !ParallelProjectPolicy.canReserve(base.toPath(), requests.values.map { it.base.toPath() })) return false
            requests[id] = Request(view, root, base, prompt, profile, route, secret, mode, workspaceStillBound, restrictedVoice, continuation, currentChatRows, attachments.toList(), projectAgent)
            val retained = state.value.values.filterNot { it.projectId == project.id || it.running }
                .sortedByDescending { it.startedAtMillis }.take(16).associateBy { it.projectId }
            state.value = retained + state.value.filterValues { it.running } + (view.projectId to view)
        }
        return try {
            ContextCompat.startForegroundService(app, Intent(app, ParallelProjectWorkService::class.java)
                .putExtra(ParallelProjectWorkService.EXTRA_RUN, id))
            scope.launch { delay(10_000); failedStart(id, AppStrings.get(app, R.string.parallel_work_incomplete)) }
            true
        } catch (_: Exception) {
            failedStart(id)
            false
        }
    }

    fun failedStart(id: String, problem: String? = null) = synchronized(mutex) {
        if (id !in runners) requests.remove(id)?.let { request ->
            if (problem == null) state.value = state.value - request.view.projectId
            else update(id) { it.copy(running = false, approval = null, problem = problem, finishedAtMillis = System.currentTimeMillis()) }
        }
    }

    fun launch(app: Application, id: String): Boolean = synchronized(mutex) {
        val incoming = requests[id] ?: return@synchronized false
        if (id in runners) return@synchronized true
        val prefs = AppPreferences(app)
        val managed = ManagedDshSession(ProviderApiClient(app), AgentSettingsStore(prefs), app)
        val syntax = DshRuntimeBridge(app) { null }
        engines[id] = managed
        val work = scope.launch(start = CoroutineStart.LAZY) { run(app, prefs, incoming, managed, syntax) }
        runners[id] = work
        work.invokeOnCompletion { cause -> synchronized(mutex) {
            update(id) { it.copy(running = false, approval = null,
                finishedAtMillis = System.currentTimeMillis(),
                problem = it.problem ?: cause?.let { AppStrings.get(app, R.string.parallel_work_stopped) }) }
            forRun(id)?.takeIf { it.fileOnly }?.let {
                completedVoiceRuns[id] = it.copy(messages = null, toolReceipts = emptyList(), resultText = "", plan = null, recoveryPlans = emptyList(), changedPaths = emptyList())
                if (completedVoiceRuns.size > 24) completedVoiceRuns.remove(completedVoiceRuns.keys.first())
            }
            requests.remove(id)
            runners.remove(id)
            engines.remove(id)
        } }
        work.start()
        true
    }

    fun stop(id: String) = synchronized(mutex) {
        if (id !in requests) return@synchronized
        val work = runners[id]
        // Retain ownership until blocking I/O and transcript persistence finish.
        if (work == null) failedStart(id) else work.cancel()
    }

    fun respond(id: String, approvalId: String, allow: Boolean, remember: Boolean = false) = synchronized(mutex) {
        val current = forRun(id)?.takeIf { it.running } ?: return@synchronized
        val approval = current.approval?.takeIf { it.approvalId == approvalId } ?: return@synchronized
        if (engines[id]?.respond(approval, allow, remember && approval.canRememberForProject) == true)
            update(id) { it.copy(approval = null) }
    }

    private suspend fun run(
        app: Application, prefs: AppPreferences, work: Request,
        managed: ManagedDshSession, syntax: DshRuntimeBridge,
    ) {
        val view = work.view
        var rows: List<ChatMessage>? = null
        var answer = ""
        var problem: String? = null
        var awaitsAndroidBuild = false
        var receipts = emptyList<ActivityItem>()
        var plan: ActivityItem? = null
        var recoveryPlans: List<ActivityItem> = emptyList()
        var journalEvidence: ManagedWorkJournal? = null
        var resumableJournal = false
        var interrupted = false
        val started = view.startedAtMillis
        val job = kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]
        val chatKey = "${view.projectId}/${view.chatId}"
        val telemetry = com.orqen.harness.intelligence.OrqenIntelligence.telemetry
        var telemetryStarted = false
        var task: com.orqen.harness.data.TaskCheckpoint? = null
        var workflowAtStart: com.orqen.harness.workflow.WorkspaceWorkflowBinding? = null
        var laneAtStart: WorkspaceBuildLane? = null
        val tasks = com.orqen.harness.data.TaskCheckpointStore.forApp(app.filesDir)
        try {
            ensureRoot(work)
            check(work.attachments.isEmpty() || ProjectLocalFiles.attachments(work.root.toPath(), view.chatId, work.attachments)) {
                "ORQEN_ATTACHMENT_SCOPE_CHANGED"
            }
            val saved = prefs.loadMessages(view.projectId, view.chatId)
            val history = work.currentChatRows?.let { current ->
                val ids = current.mapTo(hashSetOf()) { it.id }
                current + saved.filterNot { it.id in ids }
            } ?: saved
            val continuation = work.continuation
            val journalTask = continuation?.taskId ?: view.id
            val journal = ManagedWorkJournal(app.filesDir, view.projectId, view.chatId, journalTask, work.prompt)
            journalEvidence = journal
            val ledgerStore = com.orqen.harness.data.ResumeCheckpointStore(prefs)
            val ledgerKey = "${view.projectId}/${view.chatId}/$journalTask"
            val userBubbleId = view.userMessageId
            val submitted = if (continuation?.resume == true) {
                check(history.count { it.id == userBubbleId && it.fromUser && !it.superseded && it.text == work.prompt } == 1 &&
                    journal.hasOutstandingSteps && journal.waitingExternal == null &&
                    settledGlobalVoiceLedger(ledgerStore.load(ledgerKey))) { "ORQEN_VOICE_RESUME_REVIEW" }
                history
            } else {
                check(history.none { it.id == userBubbleId }) { "ORQEN_VOICE_DUPLICATE_TASK" }
                (history + ChatMessage(id = userBubbleId, fromUser = true, text = work.prompt, attachments = work.attachments))
                    .also { prefs.saveMessages(view.projectId, view.chatId, it) }
            }
            rows = submitted
            update(view.id) { it.copy(messages = submitted) }
            val previous = history.filterNot(ChatMessage::superseded).takeLast(8).joinToString("\n") {
                (if (it.fromUser) "User: " else "Assistant: ") + it.text.takeLast(1_200)
            }
            val language = AiReplyLanguage.directiveFor(AiReplyLanguage.selected(app)).orEmpty()
            val binding = prefs.loadProjects().firstOrNull { it.id == view.projectId }
                ?.let { com.orqen.harness.workflow.WorkspaceWorkflowBinding(it) }
            workflowAtStart = binding
            val lane = binding?.resolve(work.root)?.lane ?: WorkspaceBuildLane.GENERAL
            laneAtStart = lane
            val workflowGuide = com.orqen.harness.workflow.WorkspaceWorkflow.forLane(lane, work.root).guidance(work.root)
            val actionsGuide = CloudBuildPolicy.MANDATORY_DIRECTIVE.takeIf {
                !view.fileOnly && lane == WorkspaceBuildLane.ANDROID && CloudBuildPolicy.isBuildOnlyEnabled(app, view.projectId)
            }.orEmpty()
            val priorBlocker = WorkspaceBlockerReport.hint(work.root.toPath()).orEmpty()
            val prompt = "$language\n$priorBlocker\n${workflowGuide.orEmpty()}\n$actionsGuide\n\nPrior messages from this project chat, for context only:\n$previous" +
                (if (continuation?.resume == true) "\n\nContinue the existing task using its saved journal. Preserve already applied changes; do not restart or replay completed operations.\n"
                else "\n\nLatest user task:\n") + work.prompt + ProjectLocalFiles.attachmentInstructions(work.attachments)
            if (continuation == null && work.projectAgent == AgentKind.DEEPSEEK_HARNESS && !view.fileOnly) {
                val agent = AgentKind.DEEPSEEK_HARNESS
                val pin = ProjectProviderBinding.capture(work.profile, agent)
                task = com.orqen.harness.data.TaskCheckpoint(
                    taskId = journalTask, projectId = view.projectId, chatId = view.chatId,
                    providerId = agent.name, model = pin.model,
                    originalPrompt = work.prompt + ProjectLocalFiles.attachmentInstructions(work.attachments),
                    phase = com.orqen.harness.data.TaskPhase.AI_RUNNING,
                    startedAtMillis = started, resumeOnRequest = true, parallelManaged = true,
                    projectRootPath = prefs.loadProjects().single { it.id == view.projectId }.rootPath,
                    managedRouteIdentity = com.orqen.harness.voice.voiceManagedRouteIdentity(work.profile, agent),
                    projectProviderRevision = pin.revision,
                ).also(tasks::save)
            }
            telemetry.beginTurn(chatKey, work.profile.connectionLabel, view.model, started, makeActive = false)
            telemetryStarted = true
            val route = work.route.copy(telemetrySessionKey = chatKey, contextLimits =
                com.orqen.harness.intelligence.EffectiveContextLimitsRegistry.resolve(view.model, view.provider.name, chatKey))
            managed.run(view.projectId, view.id, work.root.toPath(), work.profile, route,
                work.mode, work.key, prompt, { job?.isActive != true },
                { plan, source -> syntax.runManagedSyntaxCheck(plan, source) { job?.isActive != true } },
                journal = journal,
                workflowLane = lane,
                additionalRuntimeTools = RuntimeInstaller(app).managedToolCallbacks(view.id) {
                    check(job?.isActive == true)
                    ensureRoot(work)
                },
                nodeCheck = if (!view.fileOnly && !work.restrictedVoice && binding != null) {
                    val selected = prefs.loadProjects().firstOrNull { it.id == view.projectId }
                    fun capturedRoot() = runCatching {
                        selected?.let {
                            com.orqen.harness.voice.AssistantWorkspaceBinding.capture(
                                File(app.filesDir.canonicalFile, "workspaces"), view.projectId, it.rootPath)
                        }
                    }.getOrNull()
                    val captured = capturedRoot()
                    if (captured?.root == work.root.toPath()) managedNodeCheckRunner(app, RuntimeInstaller(app)) {
                        job?.isActive == true && prefs.loadProjects().any {
                            it.id == view.projectId && com.orqen.harness.workflow.WorkspaceWorkflowBinding(it) == binding
                        } && capturedRoot() == captured
                    } else null
                } else null,
                projectMcp = work.projectAgent?.takeUnless { view.fileOnly }?.let {
                    com.orqen.harness.voice.ProjectMcpSession.open(app, view.projectId, work.root.toPath(), it)
                },
                mutationLedger = if (continuation != null || task != null)
                    ManagedMutationLedger(ledgerStore, ledgerKey, view.id) else null,
                projectBase = if (work.workspaceStillBound != null || work.restrictedVoice) work.root.toPath() else work.base.toPath(),
                allowBackedUpExactEdits = AgentSettingsStore(prefs).explicitlyAllowsMaximumProjectAutomation(view.projectId),
                recovery = ProjectFileRecovery.forProject(app.noBackupFilesDir, view.projectId, work.root.toPath()),
                verifyGodot = if (work.workspaceStillBound == null && !work.restrictedVoice)
                    ({ root -> ManagedGodotVerification.android(app, root, "godot-" + view.projectId.take(24)) }) else null,
                scopedWorkspaceValid = work.workspaceStillBound ?: if (work.restrictedVoice) ({
                    runCatching { ensureRoot(work); true }.getOrDefault(false)
                }) else null,
                onVerifiedFileChange = { path -> update(view.id) { it.copy(
                    changedPaths = (it.changedPaths + redactSecrets(path).take(500)).distinct().takeLast(100)) } },
                emit = { event ->
                    if (event.sessionId == view.id) when (event) {
                        is RuntimeEvent.RuntimeLog -> if (event.title == ManagedWorkPlan.EVENT_TITLE) {
                            val item = ActivityItem(AppStrings.get(app, R.string.ai_behavior_plan_card),
                                redactSecrets(event.detail).take(12_000), isWorkPlan = true)
                            plan = AiStatusPlan.record(item, plan, view.id, android.os.SystemClock.elapsedRealtime()).first
                            update(view.id) { it.copy(plan = plan) }
                        } else if (event.title == AiStatusRecovery.EVENT_TITLE) {
                            AiStatusRecovery.record(event.sessionId, event.detail)?.let { recovery ->
                                recoveryPlans = AiStatusRecovery.append(recoveryPlans, recovery).takeLast(20)
                                update(view.id) { it.copy(recoveryPlans = recoveryPlans) }
                            }
                            Unit
                        } else Unit
                        is RuntimeEvent.RunStatus -> update(view.id) { it.copy(phase = event.phase) }
                        is RuntimeEvent.ToolRequested -> update(view.id) { it.copy(approval = event.request) }
                        is RuntimeEvent.ToolApproved -> clearApproval(view.id, event.approvalId)
                        is RuntimeEvent.ToolRejected -> clearApproval(view.id, event.approvalId)
                        is RuntimeEvent.ToolStarted, is RuntimeEvent.ToolCompleted -> {
                            receipts = appendParallelToolReceipt(receipts, event)
                            val name = if (event is RuntimeEvent.ToolStarted) event.toolName
                                else (event as RuntimeEvent.ToolCompleted).toolName
                            update(view.id) {
                                val file = if (event is RuntimeEvent.ToolStarted)
                                    WorkspaceFileActivity.started(view.projectId, view.chatId, event, listOf(work.root.path))
                                else it.liveFile?.takeUnless { active -> active.finishesWith(event as RuntimeEvent.ToolCompleted) }
                                it.copy(activity = name, toolReceipts = receipts, liveFile = file)
                            }
                        }
                        is RuntimeEvent.AssistantDelta -> {
                            answer += event.text.take((64_000 - answer.length).coerceAtLeast(0))
                            update(view.id) { it.copy(liveAnswer = answer) }
                        }
                        else -> Unit
                    }
                })
            check(answer.isNotBlank())
        } catch (_: CancellationException) {
            interrupted = true
            problem = AppStrings.get(app, R.string.parallel_work_stopped)
        } catch (failure: Exception) {
            val diagnostic = Regex("^ORQEN_[A-Z_]+").find(failure.message.orEmpty())?.value
            awaitsAndroidBuild = failure.message == ManagedWorkPlan.ANDROID_BUILD_HANDOFF &&
                journalEvidence?.needsAndroidBuildForKotlin() == true
            resumableJournal = rows != null && work.continuation?.let { binding -> runCatching {
                val journal = ManagedWorkJournal(app.filesDir, view.projectId, view.chatId, binding.taskId, work.prompt)
                journal.hasOutstandingSteps && journal.waitingExternal == null && settledGlobalVoiceLedger(
                    com.orqen.harness.data.ResumeCheckpointStore(prefs).load("${view.projectId}/${view.chatId}/${binding.taskId}"))
            }.getOrDefault(false) } == true
            if (!awaitsAndroidBuild && rows != null && kotlin.coroutines.coroutineContext[kotlinx.coroutines.Job]?.isActive == true) {
                runCatching { ensureRoot(work) }.getOrNull()?.let {
                    WorkspaceBlockerReport.kind(failure.message.orEmpty())?.let { kind ->
                        WorkspaceBlockerReport.save(work.root.toPath(), kind)
                    }
                }
            }
            val details = failure.message.orEmpty()
            problem = when {
                awaitsAndroidBuild -> AppStrings.get(app, R.string.cloud_saved_plan_waiting_build)
                details.startsWith("ORQEN_MANAGED_PLAN_INCOMPLETE: Deferred steps") ->
                    AppStrings.get(app, R.string.managed_deferred_remaining)
                details.startsWith("ORQEN_MANAGED_PLAN_INCOMPLETE: The active step is blocked.") ->
                    AppStrings.get(app, R.string.parallel_work_incomplete) + "\n" +
                        AppStrings.get(app, R.string.managed_plan_defer_tip)
                else -> AppStrings.get(app, R.string.parallel_work_incomplete) +
                    (diagnostic?.let { " ($it)" } ?: "")
            }
        } finally {
            managed.stop(view.id)
            val turnTelemetry = if (telemetryStarted) telemetry.completeTurn(chatKey, "", answer, 0L,
                estimateMissing = false) else null
            // Only a normal project execution may move into the publisher. Restricted
            // voice/file-only lanes never acquire permission to push from this completion.
            val buildCandidate = task?.takeIf { checkpoint ->
                (problem == null || awaitsAndroidBuild) && !interrupted && rows != null && !view.fileOnly &&
                    com.orqen.harness.ui.ProjectAutoBuildIntent.allows(work.prompt, checkpoint.originalPrompt,
                        awaitsAndroidBuild || forRun(view.id)?.changedPaths?.isNotEmpty() == true) &&
                    runCatching {
                        ensureRoot(work)
                        val project = prefs.loadProjects().single { it.id == view.projectId }
                        checkpoint.projectRootPath == project.rootPath &&
                            workflowAtStart?.matches(project) == true &&
                            laneAtStart == WorkspaceBuildLane.ANDROID &&
                            com.orqen.harness.workflow.WorkspaceWorkflow.forLane(
                                WorkspaceBuildLane.ANDROID, work.root,
                            ).mayAutoBuildAndroid
                    }.getOrDefault(false)
            }?.let { checkpoint ->
                runCatching {
                    val store = com.orqen.harness.cloud.CloudBuildStore(
                        com.orqen.harness.cloud.SharedPreferencesCloudBuildStorage(app))
                    if (!store.buildOnlyEnabled || store.loadPendingCompletion(view.projectId, view.chatId) != null ||
                        awaitsAndroidBuild && store.loadRepository(view.projectId) == null) return@runCatching null
                    checkpoint to store
                }.getOrNull()
            }
            val hasOpenRequirements =
                journalEvidence?.let { it.hasPlan && it.hasOutstandingSteps } == true
            val verificationRejected = setOf("verify_godot", "run_tests", "build_apk", "check_syntax").any { tool ->
                receipts.lastOrNull { it.title == "$tool completed" && it.toolFinishedAtMillis != null }
                    ?.executionSucceeded == false
            }
            var completion = parallelCompletion(view.fileOnly,
                forRun(view.id)?.changedPaths?.isNotEmpty() == true, hasOpenRequirements,
                verificationRejected, problem != null, interrupted)
            if (completion == ParallelCompletion.BLOCKED && problem == null) {
                problem = AppStrings.get(app, R.string.parallel_work_incomplete)
            }
            var transcriptSaved = false
            // Files are applied by ManagedProjectTools per tool call; failure/cancel never rolls them back.
            val originalRows = rows
            if (originalRows != null) {
                val status = if (awaitsAndroidBuild && buildCandidate != null)
                    AppStrings.get(app, R.string.cloud_saved_plan_auto_build) else problem
                val message = listOfNotNull(answer.takeIf(String::isNotBlank), status,
                    AppStrings.get(app, R.string.parallel_voice_not_verified).takeIf {
                        view.fileOnly && completion in setOf(ParallelCompletion.UNVERIFIED, ParallelCompletion.BLOCKED)
                    }).joinToString("\n\n")
                if (message.isNotBlank()) {
                    val observed = (listOfNotNull(plan) + recoveryPlans + receipts).takeIf { it.isNotEmpty() }?.let {
                        ChatMessage(id = "work:${view.id}:$started:0", fromUser = false, text = "",
                            workItems = it)
                    }
                    val finalRows = originalRows + listOfNotNull(observed) + ChatMessage(id = "assistant-result:${view.id}", fromUser = false, text = message,
                        workedMillis = (System.currentTimeMillis() - started).coerceAtLeast(0),
                        completedAt = Instant.now(), turnTelemetry = turnTelemetry)
                    try {
                        prefs.saveMessages(view.projectId, view.chatId, finalRows)
                        rows = finalRows
                        transcriptSaved = true
                    } catch (_: Exception) {
                        resumableJournal = false
                        awaitsAndroidBuild = false
                        problem = AppStrings.get(app, R.string.parallel_work_incomplete)
                        completion = ParallelCompletion.FAILED
                    }
                }
            }
            val deferredApk = buildCandidate?.takeIf { transcriptSaved }?.let { (checkpoint, store) ->
                runCatching {
                    if (!store.buildOnlyEnabled || store.loadPendingCompletion(view.projectId, view.chatId) != null)
                        return@runCatching null
                    val summary = if (awaitsAndroidBuild) AppStrings.get(app, R.string.cloud_kotlin_verify_summary)
                        else com.orqen.harness.ui.ProjectChatProse.filter(answer)
                    store.savePendingCompletion(com.orqen.harness.cloud.PendingCloudCompletion(
                        projectId = view.projectId, chatId = view.chatId, messageId = "assistant-result:${view.id}",
                        taskId = checkpoint.taskId, summaryText = summary,
                        turnTelemetryJson = turnTelemetry?.toJson()?.toString(), retryBudget = store.retryBudget,
                    ))
                    checkpoint.taskId
                }.getOrNull()
            }
            task?.let { checkpoint ->
                runCatching {
                    tasks.update(checkpoint.taskId) { saved ->
                        when {
                            interrupted -> saved.pauseBeforeStop(redactSecrets(answer), System.currentTimeMillis())
                            else -> saved.copy(
                                phase = when {
                                    deferredApk != null && !awaitsAndroidBuild -> com.orqen.harness.data.TaskPhase.VERIFICATION_PENDING
                                    completion in setOf(ParallelCompletion.BLOCKED, ParallelCompletion.UNVERIFIED) ->
                                        com.orqen.harness.data.TaskPhase.BLOCKED
                                    transcriptSaved && completion == ParallelCompletion.REPLIED ->
                                        com.orqen.harness.data.TaskPhase.DONE
                                    else -> com.orqen.harness.data.TaskPhase.FAILED
                                },
                                partialAssistantResponse = redactSecrets(answer).takeLast(12_000),
                                lastCheckpointAtMillis = System.currentTimeMillis(),
                            )
                        }
                    }
                }
            }
            val hasOpenPlan = deferredApk == null && problem != null && journalEvidence?.let { it.hasPlan && it.hasOutstandingSteps } == true
            update(view.id) { it.copy(approval = null, liveFile = null, messages = rows, problem = problem.takeIf { deferredApk == null },
                resumableJournal = resumableJournal, outstandingPlan = hasOpenPlan, interrupted = interrupted,
                completion = completion.takeIf { deferredApk == null },
                resultText = answer, liveAnswer = "", deferredApkTaskId = deferredApk) }
        }
    }

    private fun clearApproval(id: String, approvalId: String) =
        update(id) { if (it.approval?.approvalId == approvalId) it.copy(approval = null) else it }

    private fun ensureRoot(r: Request) {
        check(r.workspaceStillBound?.invoke() != false) { "ORQEN_SCOPE_CHANGED" }
        check(r.root.isDirectory && r.root.canonicalFile == r.root && r.base.canonicalFile == r.base)
    }

    private fun update(id: String, transform: (ParallelProjectSnapshot) -> ParallelProjectSnapshot) = synchronized(mutex) {
        forRun(id)?.let { state.value = state.value + (it.projectId to transform(it)) }
        Unit
    }
}

/** Append only local runtime receipts, never text claiming that the model ran a tool. */
internal fun appendParallelToolReceipt(previous: List<ActivityItem>, event: RuntimeEvent,
                                       now: Long = System.currentTimeMillis()): List<ActivityItem> {
    return when (event) {
        is RuntimeEvent.ToolStarted -> (previous + ActivityItem("${event.toolName} started",
            redactSecrets(event.detail).take(240), isComplete = false, toolStartedAtMillis = now,
            toolSessionId = event.sessionId)).takeLast(48)
        is RuntimeEvent.ToolCompleted -> {
            val i = previous.indexOfLast { !it.isComplete && it.title == "${event.toolName} started" &&
                it.toolSessionId == event.sessionId }
            val old = previous.getOrNull(i)
            val row = ActivityItem("${event.toolName} completed", listOfNotNull(old?.detail?.takeIf(String::isNotBlank),
                redactSecrets(event.summary).take(260).takeIf(String::isNotBlank)).distinct().joinToString("\n"),
                toolStartedAtMillis = old?.toolStartedAtMillis, toolFinishedAtMillis = now,
                toolDurationMillis = old?.toolStartedAtMillis?.let { (now - it).coerceAtLeast(0) },
                toolSessionId = event.sessionId, executionSucceeded = event.succeeded)
            if (i < 0) (previous + row).takeLast(48) else previous.toMutableList().apply { set(i, row) }
        }
        else -> previous
    }
}

/** A continuation is inside the existing file-only Managed runtime, never a shell/build replay. */
internal data class GlobalVoiceJournalRun(val taskId: String, val resume: Boolean)
internal fun settledGlobalVoiceLedger(rows: List<com.orqen.harness.data.ResumeCheckpoint>): Boolean =
    rows.all {
        it.operation == com.orqen.harness.data.CheckpointOperation.FILE_EDIT && it.fileEffect != null &&
            it.status in setOf(com.orqen.harness.data.CheckpointStatus.COMPLETED,
                com.orqen.harness.data.CheckpointStatus.FAILED)
    }
