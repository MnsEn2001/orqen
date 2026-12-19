package com.orqen.harness.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.orqen.harness.R

internal data class WorkspaceTool(
    @StringRes val title: Int,
    @StringRes val description: Int,
    val icon: ImageVector,
    val open: () -> Unit,
)

/** The only home for secondary project commands. No app-wide settings belong here. */
@Composable
internal fun ProjectToolsMenu(
    projectName: String,
    workTools: List<WorkspaceTool>,
    chatTools: List<WorkspaceTool>,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val transition = remember { MutableTransitionState(false) }
    val label = stringResource(R.string.workspace_tools_heading)
    val iconColor = MaterialTheme.colorScheme.onSurface
    IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = label }) {
        Canvas(Modifier.size(20.dp)) {
            val margin = size.minDimension * .14f
            val edge = size.minDimension - 2f * margin
            val weight = 1.65.dp.toPx()
            drawRoundRect(iconColor, Offset(margin, margin), Size(edge, edge),
                CornerRadius(2.dp.toPx()), style = Stroke(weight))
            val dividerX = margin + edge * .69f
            drawLine(iconColor, Offset(dividerX, margin + weight), Offset(dividerX, margin + edge - weight),
                weight, StrokeCap.Round)
        }
    }
    if (open || transition.currentState || transition.targetState) {
        SideEffect { transition.targetState = open }
        Dialog(
            onDismissRequest = { open = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.matchParentSize()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = false }
                    .clearAndSetSemantics { })
                AnimatedVisibility(
                    visibleState = transition,
                    modifier = Modifier.align(AbsoluteAlignment.CenterRight),
                    enter = slideInHorizontally(initialOffsetX = { it }),
                    exit = slideOutHorizontally(targetOffsetX = { it }),
                ) {
                    Surface(
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                            .widthIn(max = 370.dp).fillMaxWidth(.92f).fillMaxHeight(),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shadowElevation = 12.dp,
                    ) {
                        Column(Modifier.fillMaxWidth()
                            .verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                    if (projectName.isNotBlank()) {
                                        Text(projectName, style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                                IconButton(onClick = { open = false }) {
                                    Icon(Icons.Default.Close, stringResource(R.string.action_close))
                                }
                            }
                            WorkspaceToolsGroup(stringResource(R.string.workspace_tools_work_group), workTools) { tool ->
                                open = false
                                tool.open()
                            }
                            if (workTools.isNotEmpty() && chatTools.isNotEmpty()) {
                                HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
                            }
                            WorkspaceToolsGroup(stringResource(R.string.workspace_tools_chat_group), chatTools) { tool ->
                                open = false
                                tool.open()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.WorkspaceToolsGroup(
    label: String, tools: List<WorkspaceTool>, onSelect: (WorkspaceTool) -> Unit,
) {
    if (tools.isEmpty()) return
    Text(label, modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp),
        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    tools.forEach { tool ->
        WorkspaceToolRow(stringResource(tool.title), stringResource(tool.description), tool.icon) { onSelect(tool) }
    }
}

@Composable
internal fun WorkspaceToolRow(title: String, description: String?, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
