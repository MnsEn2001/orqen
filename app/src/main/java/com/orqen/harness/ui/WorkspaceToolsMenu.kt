package com.orqen.harness.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orqen.harness.R
import com.orqen.harness.voice.VoiceCallState

internal enum class WorkspaceShortcut { GLOBAL_CHAT, GLOBAL_CALL, BROWSER, TERMINAL }

internal fun WorkspaceShortcut.open(
    onOpenAssistant: (Boolean) -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenTerminal: () -> Unit,
) = when (this) {
    WorkspaceShortcut.GLOBAL_CHAT -> onOpenAssistant(false)
    WorkspaceShortcut.GLOBAL_CALL -> onOpenAssistant(true)
    WorkspaceShortcut.BROWSER -> onOpenBrowser()
    WorkspaceShortcut.TERMINAL -> onOpenTerminal()
}

@Composable
internal fun WorkspaceToolsMenu(
    onOpenAssistant: (Boolean) -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenTerminal: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val view by VoiceCallState.view.collectAsStateWithLifecycle()
    val call = view.globalCallOnly()
    val colors = MaterialTheme.colorScheme
    val title = stringResource(R.string.workspace_tools_open)
    val accessibleTitle = if (call == null) title else
        stringResource(R.string.workspace_tools_with_call, title, stringResource(callStatusLabel(call)))
    Box {
        IconButton(onClick = { open = !open }) {
            BadgedBox(badge = {
                if (call != null) key(call.id) {
                    val pulse by rememberInfiniteTransition(label = "active call").animateFloat(
                        initialValue = .76f, targetValue = 1f,
                        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "call pulse",
                    )
                    Badge(containerColor = lerp(colors.errorContainer, colors.error, pulse))
                }
            }) {
                Icon(Icons.Default.GridView, contentDescription = accessibleTitle)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.widthIn(min = 200.dp)) {
            WorkspaceShortcut.entries.forEach { tool ->
                val icon = when (tool) {
                    WorkspaceShortcut.GLOBAL_CHAT -> Icons.Default.ChatBubbleOutline
                    WorkspaceShortcut.GLOBAL_CALL -> Icons.Default.Call
                    WorkspaceShortcut.BROWSER -> Icons.Default.Language
                    WorkspaceShortcut.TERMINAL -> Icons.Default.Terminal
                }
                val label = when (tool) {
                    WorkspaceShortcut.GLOBAL_CHAT -> R.string.workspace_tools_global_chat
                    WorkspaceShortcut.GLOBAL_CALL -> if (call != null) R.string.workspace_tools_return_call else R.string.workspace_tools_global_call
                    WorkspaceShortcut.BROWSER -> R.string.workspace_more_browser
                    WorkspaceShortcut.TERMINAL -> R.string.projects_terminal
                }
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    leadingIcon = {
                        Icon(icon, contentDescription = null,
                            tint = if (tool == WorkspaceShortcut.GLOBAL_CALL && call != null) colors.error else colors.onSurfaceVariant)
                    },
                    onClick = {
                        open = false
                        tool.open(onOpenAssistant, onOpenBrowser, onOpenTerminal)
                    },
                )
            }
        }
    }
}
