package com.orqen.harness.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.text.input.VisualTransformation
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orqen.harness.runtime.McpRemoteChecks
import com.orqen.harness.runtime.McpTestStatus
import com.orqen.harness.runtime.remoteCheckKey
import com.orqen.harness.runtime.mcpCheckFailure
import com.orqen.harness.runtime.McpImportPreview
import com.orqen.harness.runtime.previewMcpImport
import com.orqen.harness.runtime.exportMcpServers
import kotlinx.coroutines.delay

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.voice.ProjectMcpGrants
import com.orqen.harness.data.AppPreferences
import com.orqen.harness.model.Project
import com.orqen.harness.model.AgentKind
import com.orqen.harness.runtime.ManagedMcpServer
import com.orqen.harness.runtime.McpAuthNormalizer
import com.orqen.harness.runtime.McpPresets
import com.orqen.harness.runtime.ManagedMcpServers
import com.orqen.harness.runtime.McpConnectionReport
import com.orqen.harness.runtime.McpTransport
import com.orqen.harness.runtime.mcpTransport
import com.orqen.harness.runtime.testMcpConnectionDetailed
import com.orqen.harness.runtime.validateMcpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private data class McpEditor(val server: ManagedMcpServer? = null, val importJson: Boolean = false,
    val preset: McpPresets.Preset? = null)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun McpServersScreen(onBack: () -> Unit, initialPreset: String? = null) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { ManagedMcpServers(context) }
    val scope = rememberCoroutineScope()
    val projectGrants = remember(context) { ProjectMcpGrants(context) }
    var shareTarget by remember { mutableStateOf<ManagedMcpServer?>(null) }
    var projectChoices by remember { mutableStateOf<List<Project>?>(null) }
    var sharedIds by remember { mutableStateOf(emptySet<String>()) }
    var servers by remember { mutableStateOf<List<ManagedMcpServer>?>(null) }
    var editor by remember { mutableStateOf<McpEditor?>(null) }
    var remove by remember { mutableStateOf<ManagedMcpServer?>(null) }
    val localTestStatuses = remember { mutableStateMapOf<String, McpTestStatus>() }
    val remoteStatuses by McpRemoteChecks.states.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var toolsTab by remember { mutableStateOf(false) }
    var exportTarget by remember { mutableStateOf<List<ManagedMcpServer>?>(null) }
    var fullExport by remember { mutableStateOf<List<ManagedMcpServer>?>(null) }
    var runExecutableProbe by remember { mutableStateOf<ManagedMcpServer?>(null) }
    LaunchedEffect(initialPreset) {
        val preset = McpPresets.ALL.firstOrNull { it.name == initialPreset } ?: return@LaunchedEffect
        val existing = withContext(Dispatchers.IO) { store.list().firstOrNull { it.name.equals(preset.name, true) } }
        editor = if (existing != null) McpEditor(existing) else McpEditor(preset = preset)
    }
    val failure = stringResource(R.string.mcp_operation_failed)

    fun statusFor(server: ManagedMcpServer): McpTestStatus? {
        val key = remoteCheckKey(server)
        return if (key != null) remoteStatuses[key] else localTestStatuses[server.name]
    }

    fun forgetStatus(name: String) {
        localTestStatuses.remove(name)
        McpRemoteChecks.forget(name)
    }

    fun test(server: ManagedMcpServer) {
        if (mcpTransport(server.config)?.isRemote == true) {
            McpRemoteChecks.start(context, server)
            return
        }
        // Executable probes still require separate confirmation and remain screen-scoped.
        if (localTestStatuses[server.name] == McpTestStatus.Running) return
        localTestStatuses[server.name] = McpTestStatus.Running
        scope.launch {
            try {
                localTestStatuses[server.name] = McpTestStatus.Connected(testMcpConnectionDetailed(context, server))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failed: Exception) {
                localTestStatuses[server.name] = mcpCheckFailure(failed)
            }
        }
    }

    fun operation(inEditor: Boolean = false, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        editorError = null
        scope.launch {
            try {
                action()
                servers = withContext(Dispatchers.IO) { store.list() }
                if (inEditor) editor = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failed: Exception) {
                if (inEditor) editorError = failed.localizedMessage ?: failure
                else error = failed.localizedMessage ?: failure
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(store) { operation {} }
    BackHandler { if (!busy) onBack() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.mcp_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(enabled = !busy, onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(enabled = !busy, onClick = { editor = McpEditor(); editorError = null }) {
                        Icon(Icons.Default.Add, stringResource(R.string.mcp_add_server))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !toolsTab, onClick = { toolsTab = false },
                    label = { Text(stringResource(R.string.mcp_servers_tab, servers.orEmpty().size)) },
                )
                FilterChip(
                    selected = toolsTab, onClick = { toolsTab = true },
                    label = { Text(stringResource(R.string.mcp_tool_inventory)) },
                )
            }
            if (!toolsTab) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    TextButton(enabled = !busy, onClick = { editor = McpEditor(importJson = true); editorError = null }) {
                        Text(stringResource(R.string.mcp_import_json))
                    }
                    TextButton(enabled = !busy && !servers.isNullOrEmpty(), onClick = { exportTarget = servers }) {
                        Text(stringResource(R.string.mcp_copy_all_json))
                    }
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                error?.let { message ->
                    item { Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                }
                if (toolsTab) {
                    item {
                        Text(stringResource(R.string.mcp_inventory_hint), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val reported = servers.orEmpty().mapNotNull { server ->
                        (statusFor(server) as? McpTestStatus.Connected)?.let { server.name to it.report }
                    }
                    if (reported.isEmpty()) item {
                        Text(stringResource(R.string.mcp_inventory_empty), style = MaterialTheme.typography.bodySmall)
                    }
                    items(reported, key = { it.first }) { (name, report) ->
                        McpInventoryCard(name, report)
                    }
                } else {
                    if (servers?.isEmpty() == true && error == null) item {
                        Text(stringResource(R.string.mcp_empty_list), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(servers.orEmpty(), key = { it.name }) { server ->
                        McpServerCard(
                            server = server,
                            busy = busy,
                            testStatus = statusFor(server),
                            onTest = {
                                if (mcpTransport(server.config) == McpTransport.STDIO) runExecutableProbe = server
                                else test(server)
                            },
                            onEdit = { editor = McpEditor(server); editorError = null },
                            onCopy = { exportTarget = listOf(server) },
                            onToggle = { operation { withContext(Dispatchers.IO) { store.toggle(server.name) } } },
                            onRemove = { remove = server },
                            onProjects = {
                                projectChoices = null
                                sharedIds = emptySet()
                                shareTarget = server
                            }.takeIf { server.enabled && ProjectMcpGrants.grantKey(server) != null },
                        )
                    }
                }
            }
        }
    }
    editor?.let { form ->
        McpEditorDialog(form, busy, editorError, servers.orEmpty(), onDismiss = { if (!busy) editor = null }) { entries ->
            operation(inEditor = true) {
                withContext(Dispatchers.IO) { store.put(entries, replacing = form.server?.name) }
                (entries.map { it.name } + listOfNotNull(form.server?.name)).distinct().forEach(::forgetStatus)
            }
        }
    }
    fun copy(entries: List<ManagedMcpServer>, sensitive: Boolean) {
        val copied = runCatching {
            val json = exportMcpServers(entries, includeSensitive = sensitive)
            val clip = ClipData.newPlainText("MCP JSON", json)
            if (sensitive) {
                clip.description.extras = PersistableBundle().apply {
                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                }
            }
            requireNotNull(context.getSystemService(ClipboardManager::class.java)).setPrimaryClip(clip)
        }.isSuccess
        Toast.makeText(context, if (copied) R.string.mcp_json_copied else R.string.mcp_operation_failed, Toast.LENGTH_SHORT).show()
    }
    exportTarget?.let { entries ->
        AlertDialog(
            onDismissRequest = { exportTarget = null },
            title = { Text(stringResource(R.string.mcp_copy_json)) },
            text = { Text(stringResource(R.string.mcp_copy_json_safe_hint)) },
            confirmButton = {
                TextButton(enabled = entries.any { mcpTransport(it.config)?.isRemote == true }, onClick = {
                    exportTarget = null
                    copy(entries, sensitive = false)
                }) { Text(stringResource(R.string.mcp_copy_redacted_json)) }
            },
            dismissButton = {
                TextButton(onClick = { fullExport = entries; exportTarget = null }) {
                    Text(stringResource(R.string.mcp_copy_full_json))
                }
            },
        )
    }
    fullExport?.let { entries ->
        AlertDialog(
            onDismissRequest = { fullExport = null },
            title = { Text(stringResource(R.string.mcp_copy_full_json)) },
            text = { Text(stringResource(R.string.mcp_copy_full_json_warning)) },
            confirmButton = {
                TextButton(onClick = { copy(entries, sensitive = true); fullExport = null }) {
                    Text(stringResource(R.string.mcp_copy_full_json_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { fullExport = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    shareTarget?.let { server ->
        LaunchedEffect(server.name) {
            val (projects, selected) = withContext(Dispatchers.IO) {
                AppPreferences(context).loadProjects() to projectGrants.projects(server)
            }
            projectChoices = projects
            sharedIds = selected.intersect(projects.map { it.id }.toSet())
        }
        AlertDialog(
            onDismissRequest = { if (!busy) shareTarget = null },
            title = { Text(stringResource(R.string.mcp_project_access_title, server.name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.mcp_project_access_hint))
                    val projects = projectChoices
                    if (projects == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    else if (projects.isEmpty()) Text(stringResource(R.string.mcp_project_access_empty))
                    else {
                        TextButton(onClick = {
                            val all = projects.map { it.id }.toSet()
                            sharedIds = if (sharedIds == all) emptySet() else all
                        }) { Text(stringResource(R.string.mcp_project_access_select_all)) }
                        LazyColumn(Modifier.heightIn(max = 300.dp)) {
                            items(projects, key = { it.id }) { project ->
                                val checked = project.id in sharedIds
                                Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox,
                                    onValueChange = { enabled -> sharedIds = if (enabled) sharedIds + project.id else sharedIds - project.id }),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(8.dp))
                                    Column {
                                        Text(project.name, style = MaterialTheme.typography.bodyMedium)
                                        Text(project.slug, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && projectChoices != null, onClick = {
                    val selected = sharedIds
                    shareTarget = null
                    operation { check(withContext(Dispatchers.IO) { projectGrants.save(server, selected) }) { failure } }
                }) { Text(stringResource(R.string.mcp_project_access_save)) }
            },
            dismissButton = { TextButton(onClick = { shareTarget = null }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
    runExecutableProbe?.let { item ->
        AlertDialog(
            onDismissRequest = { runExecutableProbe = null },
            title = { Text(stringResource(R.string.mcp_connection_test)) },
            text = { Text(stringResource(R.string.mcp_test_executable_warning, item.name)) },
            confirmButton = {
                TextButton(onClick = { runExecutableProbe = null; test(item) }) {
                    Text(stringResource(R.string.mcp_connection_test))
                }
            },
            dismissButton = {
                TextButton(onClick = { runExecutableProbe = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    remove?.let { server ->
        AlertDialog(
            onDismissRequest = { remove = null },
            title = { Text(stringResource(R.string.mcp_remove_server)) },
            text = { Text(stringResource(R.string.mcp_remove_confirm, server.name)) },
            confirmButton = {
                TextButton(onClick = {
                    remove = null
                    operation {
                        withContext(Dispatchers.IO) { store.remove(server.name) }
                        forgetStatus(server.name)
                    }
                }) { Text(stringResource(R.string.action_remove), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { remove = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun McpInventoryCard(name: String, report: McpConnectionReport) {
    var expanded by remember(name) { mutableStateOf(false) }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.mcp_tools_found, report.tools.size), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.mcp_extra_capabilities, report.resources.size, report.prompts.size),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (report.tools.isNotEmpty() || report.resources.isNotEmpty() || report.prompts.isNotEmpty()) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(stringResource(if (expanded) R.string.mcp_inventory_hide else R.string.mcp_inventory_show))
                }
            }
            if (expanded) {
                val groups = listOf(
                    R.string.mcp_tool_inventory to report.tools,
                    R.string.mcp_inventory_resources to report.resources,
                    R.string.mcp_inventory_prompts to report.prompts,
                )
                for ((heading, names) in groups) {
                    if (names.isEmpty()) continue
                    Text(stringResource(heading), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    names.forEach { value -> Text(value, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable
private fun McpServerCard(
    server: ManagedMcpServer,
    busy: Boolean,
    testStatus: McpTestStatus?,
    onTest: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
    onProjects: (() -> Unit)?,
) {
    val transport = mcpTransport(server.config)
    val testing = testStatus == McpTestStatus.Running
    var menu by remember { mutableStateOf(false) }
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(server.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(when (transport) {
                            McpTransport.AUTO -> R.string.mcp_transport_auto
                            McpTransport.HTTP -> R.string.mcp_remote_http
                            McpTransport.SSE -> R.string.mcp_legacy_sse
                            McpTransport.STDIO -> R.string.mcp_local_stdio
                            null -> R.string.mcp_legacy_transport
                        }),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        if (server.enabled) server.agents.joinToString(", ") { it.title } else stringResource(R.string.skills_disabled),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(enabled = !busy && !testing, onClick = { menu = true }) {
                        Icon(Icons.Default.MoreVert, stringResource(R.string.mcp_server_options, server.name))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            enabled = transport != null,
                            text = { Text(stringResource(R.string.mcp_edit_server)) },
                            onClick = { menu = false; onEdit() },
                        )
                        DropdownMenuItem(
                            enabled = transport != null,
                            text = { Text(stringResource(R.string.mcp_copy_json)) },
                            onClick = { menu = false; onCopy() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(if (server.enabled) R.string.skills_disable else R.string.skills_enable)) },
                            onClick = { menu = false; onToggle() },
                        )
                        if (onProjects != null) DropdownMenuItem(
                            text = { Text(stringResource(R.string.mcp_project_access_menu)) },
                            onClick = { menu = false; onProjects() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.mcp_remove_server), color = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onRemove() },
                        )
                    }
                }
            }
            if (transport != null) {
                OutlinedButton(enabled = !busy && !testing, onClick = onTest) {
                    if (testing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(stringResource(if (testing) R.string.mcp_testing else R.string.mcp_connection_test))
                }
            }
            when (testStatus) {
                is McpTestStatus.Connected -> {
                    val report = testStatus.report
                    val meta = listOfNotNull(
                        report.transport.takeIf { it.isNotBlank() },
                        report.protocolVersion.takeIf { it.isNotBlank() }?.let { "MCP $it" },
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(stringResource(R.string.mcp_tools_found, report.tools.size), style = MaterialTheme.typography.labelLarge)
                    val authLabel = when (report.authStatus) {
                        "bearer" -> stringResource(R.string.mcp_auth_bearer)
                        "custom" -> stringResource(R.string.mcp_auth_custom)
                        "none" -> stringResource(R.string.mcp_auth_none)
                        else -> ""
                    }
                    if (authLabel.isNotBlank()) {
                        Text(
                            stringResource(R.string.mcp_auth_status, authLabel),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                McpTestStatus.Busy -> Text(
                    stringResource(R.string.mcp_check_busy),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                is McpTestStatus.Failed -> Text(
                    testStatus.httpCode?.let { stringResource(R.string.mcp_test_http_status, it) }
                        ?: stringResource(R.string.mcp_test_safe_failure),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                else -> Unit
            }
        }
    }
}

@Composable
private fun McpEditorDialog(
    form: McpEditor,
    busy: Boolean,
    saveError: String?,
    currentServers: List<ManagedMcpServer>,
    onDismiss: () -> Unit,
    onSave: (List<ManagedMcpServer>) -> Unit,
) {
    val previous = form.server
    var agents by remember(form) { mutableStateOf(previous?.agents ?: AgentKind.entries.toSet()) }
    var transport by remember(form) { mutableStateOf(previous?.let { mcpTransport(it.config) } ?: form.preset?.transport ?: McpTransport.AUTO) }
    var name by remember(form) { mutableStateOf(previous?.name ?: form.preset?.name.orEmpty()) }
    var json by remember(form) { mutableStateOf("") }
    var url by remember(form) {
        mutableStateOf(previous?.config?.optString("url").orEmpty().ifBlank {
            previous?.config?.optString("serverUrl").orEmpty().ifBlank { form.preset?.url.orEmpty() }
        })
    }
    var command by remember(form) { mutableStateOf(previous?.config?.optString("command").orEmpty()) }
    val originalArgs = previous?.config?.optJSONArray("args")
    val originalArgsText = remember(form) {
        originalArgs?.let { array -> (0 until array.length()).joinToString("\n", transform = array::getString) }.orEmpty()
    }
    var args by remember(form) { mutableStateOf(originalArgsText) }
    val priorHeaders = remember(form) { JSONObject(previous?.config?.optJSONObject("headers")?.toString() ?: "{}") }
    val bearerHeader = remember(form) {
        priorHeaders.keys().asSequence().firstOrNull { it.equals("Authorization", true) &&
            priorHeaders.optString(it).startsWith("Bearer ", true) }
    }
    var bearer by remember(form) {
        // Pre-fill the editable token only when the saved value really is a Bearer
        // credential. Basic or custom schemes are shown verbatim so saving again can
        // never rewrite them into a Bearer token.
        mutableStateOf(
            bearerHeader?.let { header ->
                val saved = priorHeaders.optString(header)
                McpAuthNormalizer.bearerTokenOf(saved) ?: saved
            }.orEmpty(),
        )
    }
    var advanced by remember(form) { mutableStateOf(false) }
    var headers by remember(form) {
        val copy = JSONObject(priorHeaders.toString())
        bearerHeader?.let(copy::remove)
        mutableStateOf(if (copy.length() > 0) copy.toString(2) else "")
    }
    var environment by remember(form) { mutableStateOf(previous?.config?.optJSONObject("env")?.toString(2).orEmpty()) }
    var localError by remember(form) { mutableStateOf<String?>(null) }
    var preview by remember(form) { mutableStateOf<McpImportPreview?>(null) }
    val owner = LocalLifecycleOwner.current
    var tokenVisible by remember(form) { mutableStateOf(false) }
    var headersVisible by remember(form) { mutableStateOf(false) }
    var envVisible by remember(form) { mutableStateOf(false) }
    LaunchedEffect(tokenVisible) { if (tokenVisible) { delay(20_000); tokenVisible = false } }
    LaunchedEffect(headersVisible) { if (headersVisible) { delay(20_000); headersVisible = false } }
    LaunchedEffect(envVisible) { if (envVisible) { delay(20_000); envVisible = false } }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                tokenVisible = false
                headersVisible = false
                envVisible = false
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    fun buildEntries(): List<ManagedMcpServer> {
        val config = JSONObject(previous?.config?.toString() ?: "{}")
        listOf("type", "url", "serverUrl", "command", "args", "headers", "env").forEach(config::remove)
        if (transport.isRemote) {
            // One canonical Authorization entry: accepts a raw token or a complete
            // scheme, collapses duplicate headers and never doubles `Bearer`.
            val customHeaders = McpAuthNormalizer.buildHeaders(
                bearer,
                if (headers.isBlank()) null else JSONObject(headers),
            )
            config.remove("cwd")
            val typeString = when (transport) {
                McpTransport.AUTO -> "auto"
                McpTransport.HTTP -> "http"
                McpTransport.SSE -> "sse"
                McpTransport.STDIO -> "stdio"
            }
            config.put("type", typeString).put("url", url.trim()).put("headers", customHeaders)
        } else {
            config.put("type", "stdio").put("command", command.trim())
            val values = if (args == originalArgsText && originalArgs != null) originalArgs
                else JSONArray(if (args.isEmpty()) emptyList() else args.lines())
            config.put("args", values)
            if (environment.isNotBlank()) config.put("env", JSONObject(environment))
        }
        val server = ManagedMcpServer(
            name.trim(), config, agents, previous?.enabled ?: true,
            allowClaudeTools = previous?.allowClaudeTools ?: false,
        )
        validateMcpServer(server)
        return listOf(server)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(when {
                form.importJson -> R.string.mcp_import_json
                previous != null -> R.string.mcp_edit_server
                else -> R.string.mcp_add_server
            }))
        },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (form.importJson) {
                    OutlinedTextField(
                        json, { text ->
                            if (text.length <= 128 * 1024) json = text
                            preview = null
                            localError = null
                        }, label = { Text(stringResource(R.string.mcp_json_label)) },
                        visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = { McpSecretEye(tokenVisible) { tokenVisible = !tokenVisible } },
                        minLines = 4, maxLines = 8, modifier = Modifier.fillMaxWidth(),
                    )
                    Text(stringResource(R.string.mcp_import_disabled_hint), style = MaterialTheme.typography.bodySmall)
                    preview?.let { plan ->
                        Text(stringResource(R.string.mcp_import_count, plan.new.size), style = MaterialTheme.typography.labelLarge)
                        plan.new.forEach { item -> Text(item.name, style = MaterialTheme.typography.bodySmall) }
                        if (plan.existingNames.isNotEmpty()) {
                            Text(stringResource(R.string.mcp_import_skipped, plan.existingNames.joinToString(", ")),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = transport == McpTransport.AUTO,
                            onClick = { transport = McpTransport.AUTO },
                            label = { Text(stringResource(R.string.mcp_transport_auto)) },
                        )
                        FilterChip(
                            selected = transport == McpTransport.HTTP,
                            onClick = { transport = McpTransport.HTTP },
                            label = { Text(stringResource(R.string.mcp_remote_http)) },
                        )
                        FilterChip(
                            selected = transport == McpTransport.SSE,
                            onClick = { transport = McpTransport.SSE },
                            label = { Text(stringResource(R.string.mcp_legacy_sse)) },
                        )
                        FilterChip(
                            selected = transport == McpTransport.STDIO,
                            onClick = { transport = McpTransport.STDIO },
                            label = { Text(stringResource(R.string.mcp_local_stdio)) },
                        )
                    }
                    OutlinedTextField(
                        name, { name = it }, label = { Text(stringResource(R.string.mcp_server_name)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    if (transport.isRemote) {
                        OutlinedTextField(
                            url, { url = it }, label = { Text(stringResource(R.string.mcp_endpoint)) },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            bearer, { bearer = it }, label = { Text(stringResource(R.string.mcp_bearer)) },
                            singleLine = true,
                            visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = { McpSecretEye(tokenVisible) { tokenVisible = !tokenVisible } },
                            modifier = Modifier.fillMaxWidth(),
                            supportingText = { Text(stringResource(R.string.mcp_auth_hint)) },
                        )
                        OutlinedButton(
                            enabled = !busy,
                            onClick = {
                                name = McpPresets.GITHUB.name
                                url = McpPresets.GITHUB.url
                                transport = McpPresets.GITHUB.transport
                                localError = null
                            },
                        ) { Text(stringResource(R.string.mcp_github_preset)) }
                    } else {
                        OutlinedTextField(
                            command, { command = it }, label = { Text(stringResource(R.string.mcp_command)) },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            args, { args = it }, label = { Text(stringResource(R.string.mcp_args)) },
                            maxLines = 4, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    TextButton(onClick = { advanced = !advanced; headersVisible = false; envVisible = false }) {
                        Text(stringResource(R.string.mcp_advanced))
                    }
                    if (advanced && transport.isRemote) {
                        OutlinedTextField(
                            headers, { headers = it }, label = { Text(stringResource(R.string.mcp_headers)) },
                            visualTransformation = if (headersVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = { McpSecretEye(headersVisible) { headersVisible = !headersVisible } },
                            maxLines = 4, modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (advanced) {
                        OutlinedTextField(
                            environment, { environment = it }, label = { Text(stringResource(R.string.mcp_environment)) },
                            visualTransformation = if (envVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = { McpSecretEye(envVisible) { envVisible = !envVisible } },
                            maxLines = 4, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Text(stringResource(R.string.mcp_enable_for), style = MaterialTheme.typography.titleSmall)
                for (agent in AgentKind.entries) {
                    val selected = agent in agents
                    Row(
                        Modifier.fillMaxWidth().toggleable(selected, role = Role.Checkbox) { checked ->
                            agents = if (checked) agents + agent else agents - agent
                            preview = null
                        }.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = selected, onCheckedChange = null)
                        Text(agent.title)
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                (localError ?: saveError)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            val review = stringResource(R.string.mcp_preview_json)
            val importLabel = stringResource(R.string.mcp_import_json)
            val save = stringResource(R.string.save)
            val invalid = stringResource(R.string.mcp_invalid_json_config)
            Button(enabled = !busy && preview?.new?.isEmpty() != true, onClick = {
                localError = null
                if (form.importJson) {
                    val plan = preview
                    if (plan != null) onSave(plan.new)
                    else runCatching { previewMcpImport(json, agents, currentServers) }
                        .onSuccess { preview = it }.onFailure { localError = invalid }
                } else {
                    runCatching { buildEntries() }.onSuccess(onSave).onFailure {
                        localError = if (it is org.json.JSONException) invalid else it.localizedMessage
                    }
                }
            }) { Text(if (!form.importJson) save else if (preview == null) review else importLabel) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun McpSecretEye(visible: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
            stringResource(if (visible) R.string.mcp_hide_secret else R.string.mcp_show_secret))
    }
}
