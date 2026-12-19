package com.orqen.harness.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orqen.harness.R
import com.orqen.harness.browser.UniversalBrowserEngine
import com.orqen.harness.ui.theme.OrqenEmerald

@Composable
internal fun WorkspaceToolIcon(icon: ImageVector, label: Int, status: WorkspaceToolStatus, onClick: () -> Unit) {
    val tint = when (status) {
        WorkspaceToolStatus.WORKING, WorkspaceToolStatus.LOADING -> MaterialTheme.colorScheme.primary
        WorkspaceToolStatus.READY -> OrqenEmerald
        WorkspaceToolStatus.FAILED -> MaterialTheme.colorScheme.error
        WorkspaceToolStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            Icon(icon, stringResource(label), tint = tint, modifier = Modifier.size(20.dp))
            when (status) {
                WorkspaceToolStatus.WORKING, WorkspaceToolStatus.LOADING -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.BottomEnd).size(10.dp), color = tint, strokeWidth = 1.5.dp,
                )
                WorkspaceToolStatus.READY, WorkspaceToolStatus.FAILED ->
                    Box(Modifier.align(Alignment.BottomEnd).size(7.dp).background(tint, CircleShape))
                WorkspaceToolStatus.IDLE -> Unit
            }
        }
    }
}

@Composable
internal fun WebWorkspaceToolIcon(projectId: String, game: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val engine = remember(context) { UniversalBrowserEngine.getInstance(context) }
    val tabs by engine.tabs.collectAsStateWithLifecycle()
    val selected by engine.selectedTabs.collectAsStateWithLifecycle()
    val agentProjects by engine.projectBrowserActivity.collectAsStateWithLifecycle()
    val tab = tabs.firstOrNull { it.projectId == projectId && it.tabId == selected[projectId] }
        ?: tabs.firstOrNull { it.projectId == projectId }
    val status = webToolbarStatus(projectId, tab, agentProjects.keys)
    val label = when (status) {
        WorkspaceToolStatus.WORKING -> R.string.browser_watch_ai
        WorkspaceToolStatus.LOADING -> R.string.project_status_browser_loading
        WorkspaceToolStatus.READY -> R.string.project_status_browser_ready
        WorkspaceToolStatus.FAILED -> R.string.project_status_browser_failed
        WorkspaceToolStatus.IDLE -> if (game) R.string.project_type_browser_game else R.string.workspace_more_browser
    }
    WorkspaceToolIcon(if (game) Icons.Default.SportsEsports else Icons.Default.Language, label, status, onClick)
}
