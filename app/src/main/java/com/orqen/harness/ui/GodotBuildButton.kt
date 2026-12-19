package com.orqen.harness.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.orqen.harness.R
import com.orqen.harness.cloud.*
import com.orqen.harness.runtime.GodotAndroidStarter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Godot jobs are observed separately: never routed through the Gradle APK installer. */
@Composable
internal fun GodotBuildButton(
    projectId: String,
    repository: ProjectRepository?,
    repositoryChecking: Boolean,
    canPush: Boolean,
    pushing: Boolean,
    onPush: () -> Unit,
    onRequestBuild: (suspend (String, String) -> RemoteWorkflowStart.Result)? = null,
    onFind: suspend (String, String) -> GodotBuildStatus,
    onLoad: suspend (CloudRunTimelineTarget) -> CloudRunTimeline,
    onLoadStepLog: suspend (CloudStepLogTarget) -> String,
    onOpen: (String) -> Unit,
    onLinkRepository: () -> Unit,
) {
    val repo = repository?.takeIf { it.projectId == projectId }
    val slug = repo?.fullName?.takeIf {
        GitHubRemote.fullName(GitHubRemote.htmlUrl(it)) == it
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val find by rememberUpdatedState(onFind)
    var expanded by remember(projectId) { mutableStateOf(false) }
    var status by remember(projectId, slug, repo?.lastPushedSha) { mutableStateOf<GodotBuildStatus?>(null) }
    var errorRes by remember(projectId, slug, repo?.lastPushedSha) { mutableStateOf<Int?>(null) }
    var refresh by remember(projectId) { mutableIntStateOf(0) }

    val scope = rememberCoroutineScope()
    var waitingForInitialRun by remember(projectId, slug, repo?.lastPushedSha) { mutableStateOf(true) }
    var requesting by remember(projectId, slug, repo?.lastPushedSha) { mutableStateOf(false) }
    var requested by remember(projectId, slug, repo?.lastPushedSha) { mutableStateOf(false) }
    var blocker by remember(projectId, slug, repo?.lastPushedSha) { mutableStateOf<RemoteExecutionBlocker?>(null) }
    LaunchedEffect(projectId, slug, repo?.lastPushedSha, expanded, pushing) {
        waitingForInitialRun = true
        if (expanded && !pushing) {
            delay(35_000)
            waitingForInitialRun = false
        }
    }

    LaunchedEffect(projectId, slug, repo?.lastPushedSha, repositoryChecking, pushing, expanded, lifecycle, refresh) {
        if (slug == null || repositoryChecking || pushing) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var checksRemaining = 12 // At most ~3 minutes waiting for a new run, refreshed by a tap.
            while (isActive && checksRemaining-- > 0) {
                try {
                    status = find(projectId, slug)
                    errorRes = null
                    val current = status ?: break
                    if (!expanded || (current.run != null && !current.showsOlderRun)) break
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    val api = error as? GitHubApiException
                    errorRes = when {
                        api?.rateLimited == true -> R.string.cloud_timeline_rate_limited
                        api?.forbidden == true || api?.unauthorized == true -> R.string.cloud_timeline_permission
                        else -> R.string.cloud_timeline_unavailable
                    }
                    break
                }
                delay(15_000L)
            }
        }
    }

    val run = status?.run
    val rowState = run?.let { workflowRowStatus(it.status, it.conclusion) }
    val tint = when (rowState.takeIf { errorRes == null && !repositoryChecking && !pushing && status?.showsOlderRun != true }) {
        WorkflowRowStatus.RUNNING, WorkflowRowStatus.QUEUED -> Color(0xFFE18A27)
        WorkflowRowStatus.PASSED -> Color(0xFF2E9E55)
        WorkflowRowStatus.FAILED -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(contentAlignment = Alignment.Center) {
        IconButton(onClick = { expanded = true; refresh++ }) {
            Icon(Icons.Default.SportsEsports, stringResource(R.string.godot_build_title), tint = tint)
        }
    }
    if (!expanded) return
    val target = if (run != null && slug != null && !repositoryChecking && errorRes == null)
        CloudRunTimelineTarget(projectId, slug, run.id, run.headSha, run.workflowId) else null
    val message = when {
        pushing && slug != null -> stringResource(R.string.cloud_repository_pushing, slug)
        repositoryChecking -> stringResource(R.string.cloud_repository_detecting)
        slug == null -> stringResource(R.string.godot_build_link_message)
        errorRes != null -> stringResource(requireNotNull(errorRes))
        status?.workflowPublished == false -> stringResource(R.string.godot_build_no_workflow)
        status == null -> stringResource(R.string.cloud_timeline_loading)
        requesting -> stringResource(R.string.cloud_timeline_loading)
        (target == null || status?.showsOlderRun == true) && blocker != null -> when (blocker) {
            RemoteExecutionBlocker.ACTIONS_DISABLED -> stringResource(R.string.cloud_actions_account_disabled)
            RemoteExecutionBlocker.RATE_LIMITED -> stringResource(R.string.cloud_timeline_rate_limited)
            RemoteExecutionBlocker.AUTHENTICATION, RemoteExecutionBlocker.PERMISSION -> stringResource(R.string.cloud_timeline_permission)
            RemoteExecutionBlocker.CHECK_STATUS, RemoteExecutionBlocker.UNAVAILABLE -> stringResource(R.string.godot_build_requested)
            else -> stringResource(R.string.godot_build_dispatch_rejected)
        }
        (target == null || status?.showsOlderRun == true) && requested -> stringResource(R.string.godot_build_requested)
        target == null -> stringResource(R.string.godot_build_no_run)
        status?.showsOlderRun == true -> stringResource(R.string.godot_build_older_run)
        else -> null
    }
    val actionsUrl = slug?.let {
        GitHubRemote.htmlUrl(it) + if (target != null && status?.showsOlderRun != true) "/actions/runs/${target.runId}"
        else if (status?.workflowPublished != true) "/actions"
        else "/actions/workflows/${GodotAndroidStarter.WORKFLOW_PATH.substringAfterLast('/')}"
    }
    CloudRunTimelineDialog(
        target = target,
        waitingForRun = false,
        onLoad = onLoad,
        onLoadStepLog = onLoadStepLog,
        titleOverride = stringResource(R.string.godot_build_title),
        subtitleOverride = slug,
        contextHint = message,
        onRefreshWithoutRun = { refresh++ },
        onOpenGitHub = actionsUrl?.let { url -> { onOpen(url) } },
        onStartRemote = if (slug != null && onRequestBuild != null && canPush && !pushing && !requesting &&
            !requested && !waitingForInitialRun && status?.workflowPublished == true &&
            (target == null || status?.showsOlderRun == true) && repo?.lastPushedSha != null && errorRes == null
        ) {{
            requesting = true
            blocker = null
            scope.launch {
                try {
                    val result = onRequestBuild(projectId, slug)
                    blocker = result.blocker
                    requested = result.blocker == null || result.blocker == RemoteExecutionBlocker.CHECK_STATUS
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    blocker = RemoteExecutionBlocker.from(error)
                } finally {
                    requesting = false
                    refresh++
                }
            }
        }} else null,
        onPushProject = onPush.takeIf { slug != null && canPush && !pushing && !repositoryChecking },
        onLinkRepository = if (slug == null && !repositoryChecking) {{
            expanded = false
            onLinkRepository()
        }} else null,
        onObservedRun = { observed ->
            // The history fallback can be replaced by the actual current-commit run while this request is in flight.
            status = status?.takeIf { it.run?.id == observed.id }?.copy(run = observed) ?: status
        },
        onDismiss = { expanded = false },
    )
}
