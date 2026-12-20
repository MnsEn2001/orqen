package com.orqen.harness.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orqen.harness.R
import com.orqen.harness.companion.*
import com.orqen.harness.model.Project
import com.orqen.harness.model.ProjectType
import com.orqen.harness.runtime.ParallelProjectWork
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.time.ZoneId
import java.util.Date

@Composable
internal fun DashboardBrand() {
    Icon(painterResource(R.drawable.ic_orqen_mark), contentDescription = null,
        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CompanionDashboard(
    state: AppUiState,
    viewModel: MainViewModel,
    onCompanion: () -> Unit,
    onProviders: () -> Unit,
    onSettings: () -> Unit,
    onChat: () -> Unit,
    onProjects: () -> Unit,
    onCall: () -> Unit,
    onOpenProject: (Project) -> Unit,
    workspaceTools: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val store = remember(context.applicationContext) { CompanionStore.get(context) }
    val goals by store.goals.collectAsStateWithLifecycle()
    val conversation = viewModel.globalAssistantConversation
    val chatBusy by conversation.busy.collectAsStateWithLifecycle(initialValue = conversation.state.value.busy)
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val zone = ZoneId.systemDefault()
    val overview = remember(goals, now, zone) { dashboardGoals(goals, now, zone) }
    val parallel by ParallelProjectWork.snapshots.collectAsStateWithLifecycle()
    val queues by viewModel.workspaceQueuePhases().collectAsStateWithLifecycle()
    val plans by remember(viewModel) { viewModel.workspacePendingPlans() }.collectAsStateWithLifecycle(initialValue = emptySet())
    val projects = remember(state, parallel, queues, plans) {
        dashboardProjects(state.projects, state.projects.associate { project ->
            project.id to state.workspaceProjectWorkBadge(project.id, parallel[project.id], queues[project.id],
                plannedWorkPending = project.id in plans)
        })
    }
    val projectSections = remember(projects) { dashboardProjectSections(projects) }
    val date = DateFormat.getDateInstance(DateFormat.FULL, context.resources.configuration.locales[0]).format(Date(now))
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding().testTag("companion-home"),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DashboardBrand()
                        Text("Orqen", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    workspaceTools()
                    IconButton(onClick = onCompanion, modifier = Modifier.testTag("dashboard-goals")) {
                        BadgedBox(badge = {
                            if (overview.attention > 0) Badge { Text(overview.attention.toString()) }
                        }) { Icon(Icons.Default.Notifications, stringResource(R.string.dashboard_goals)) }
                    }
                    IconButton(onClick = onProviders, modifier = Modifier.testTag("dashboard-providers")) {
                        Icon(Icons.Default.SmartToy, stringResource(R.string.settings_category_providers))
                    }
                    IconButton(onClick = onSettings, modifier = Modifier.testTag("dashboard-settings")) {
                        BadgedBox(badge = { if (!state.backupFeatureSeen) Badge() }) {
                            Icon(Icons.Default.Settings, stringResource(R.string.tab_settings))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item("greeting") {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(date, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        Text(stringResource(R.string.dashboard_greeting), style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.dashboard_subtitle), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (chatBusy) item("current-chat") {
                    Surface(onClick = onChat, shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(stringResource(R.string.dashboard_chat_running), Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
                if (projectSections.tracked.isNotEmpty()) item("tracked") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DashboardSection(R.string.dashboard_tracked_work, R.string.dashboard_view_all, onProjects)
                        projectSections.tracked.forEach { item ->
                            DashboardProjectRow(item, state.deletingProjectId == item.project.id) {
                                onOpenProject(item.project)
                            }
                        }
                    }
                }
                if (projects.isEmpty() || projectSections.recent.isNotEmpty()) item("recent") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DashboardSection(R.string.dashboard_recent_projects, R.string.dashboard_view_all, onProjects)
                        if (projects.isEmpty()) {
                            DashboardEmpty(Icons.Default.Folder, R.string.dashboard_no_projects,
                                R.string.dashboard_open_projects, onProjects)
                        } else projectSections.recent.forEach { item ->
                            DashboardProjectRow(item, state.deletingProjectId == item.project.id) {
                                onOpenProject(item.project)
                            }
                        }
                    }
                }
                item("schedule") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DashboardSection(R.string.dashboard_goals, R.string.dashboard_view_all, onCompanion)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DashboardMetric(Icons.Default.Assignment, overview.active.takeIf { store.readable },
                                stringResource(R.string.dashboard_active_goals), Modifier.weight(1f), onCompanion)
                            DashboardMetric(Icons.Default.Event, overview.today.takeIf { store.readable },
                                stringResource(R.string.dashboard_today), Modifier.weight(1f), onCompanion)
                        }
                        if (!store.readable) {
                            Text(stringResource(R.string.dashboard_goals_unavailable), color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium)
                        } else if (overview.rows.isEmpty()) {
                            DashboardEmpty(Icons.Default.Event, R.string.dashboard_no_goals,
                                R.string.dashboard_manage_goals, onCompanion)
                        } else overview.rows.take(3).forEach { goal ->
                            DashboardGoalRow(goal, now, state.projects, onCompanion)
                        }
                    }
                }
            }
            GlobalAssistantComposer(conversation,
                viewModel.composerModelSettings(state, com.orqen.harness.voice.GLOBAL_TEXT),
                viewModel.globalAssistantProviderPicker(state), onCall, onSent = onChat)
        }
    }
}

@Composable
private fun DashboardMetric(icon: ImageVector, value: Int?, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 56.dp), shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Column(Modifier.weight(1f)) {
                Text(value?.toString() ?: "—", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DashboardSection(title: Int, action: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = onClick) { Text(stringResource(action)) }
    }
}

@Composable
private fun DashboardEmpty(icon: ImageVector, title: Int, action: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(action), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DashboardGoalRow(goal: CompanionGoal, now: Long, projects: List<Project>, onClick: () -> Unit) {
    val status = when (goal.phase) {
        GoalPhase.REVIEW -> R.string.dashboard_needs_review
        GoalPhase.CLAIMING, GoalPhase.QUEUED -> R.string.dashboard_queued
        GoalPhase.RUNNING -> R.string.dashboard_admitted
        GoalPhase.WAITING -> if (goal.due(now)) R.string.dashboard_due else R.string.dashboard_scheduled
        GoalPhase.CANCELLED -> R.string.dashboard_cancelled
        GoalPhase.FINISHED_UNVERIFIED -> R.string.dashboard_ended
    }
    val project = projects.firstOrNull { it.id == goal.projectId }?.name
    val type = when (goal.mode) {
        GoalMode.REMINDER -> R.string.dashboard_reminder
        GoalMode.PROJECT_WORK -> R.string.dashboard_project_task
        GoalMode.PROJECT_MONITOR -> R.string.dashboard_monitor
    }
    val date = if (goal.phase == GoalPhase.WAITING) DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(goal.dueAt)) else null
    val attention = goal.phase == GoalPhase.REVIEW || goal.due(now)
    DashboardActivityRow(
        title = goal.title,
        subtitle = listOfNotNull(stringResource(type), project).joinToString(" · "),
        status = listOfNotNull(stringResource(status), date).joinToString(" · "),
        icon = when (goal.mode) {
            GoalMode.REMINDER -> Icons.Default.Notifications
            GoalMode.PROJECT_MONITOR -> Icons.Default.MonitorHeart
            GoalMode.PROJECT_WORK -> Icons.Default.Assignment
        },
        attention = attention,
        onClick = onClick,
    )
}

@Composable
private fun DashboardProjectRow(item: DashboardProject, deleting: Boolean, onClick: () -> Unit) {
    val project = item.project
    val status = when {
        deleting -> stringResource(R.string.ws_delete_in_progress)
        item.badge != null -> stringResource(projectWorkLabel(item.badge))
        else -> stringResource(R.string.dashboard_updated,
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(project.updatedAtMillis)))
    }
    val working = !deleting && item.badge.spinning()
    val category = stringResource(projectCategoryLabel(project.type))
    DashboardActivityRow(project.name, if (working) "$category · $status" else category, status,
        when (project.type) {
            ProjectType.ANDROID -> Icons.Default.Android
            ProjectType.GAME -> Icons.Default.SportsEsports
            ProjectType.WEBSITE -> Icons.Default.Language
            ProjectType.GENERAL -> Icons.Default.Folder
        }, item.badge == ProjectWorkBadge.WAITING_APPROVAL || item.badge == ProjectWorkBadge.INTERRUPTED,
        onClick, enabled = !deleting, working = working)
}

@Composable
private fun DashboardActivityRow(
    title: String, subtitle: String, status: String, icon: ImageVector,
    attention: Boolean, onClick: () -> Unit, enabled: Boolean = true, working: Boolean = false,
) {
    Surface(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(34.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(22.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (working) {
                    val green = if (MaterialTheme.colorScheme.surface.luminance() < 0.35f)
                        androidx.compose.ui.graphics.Color(0xFF6EE7A1) else androidx.compose.ui.graphics.Color(0xFF146C3A)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircularProgressIndicator(Modifier.size(12.dp), color = green, strokeWidth = 2.dp)
                        Text(stringResource(R.string.dashboard_project_working), color = green,
                            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                } else Text(status, style = MaterialTheme.typography.bodySmall,
                    color = if (attention) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
