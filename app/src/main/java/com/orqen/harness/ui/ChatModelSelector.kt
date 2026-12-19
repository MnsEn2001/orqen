package com.orqen.harness.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.orqen.harness.R
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.isAntigravityRoute
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.connectionLabel
import com.orqen.harness.model.selectionId
import com.orqen.harness.network.DiscoveredModel
import com.orqen.harness.network.ModelDiscoveryResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun composerCatalogKey(profile: ProviderProfile, agent: AgentKind): String =
    ActivityTimelineExpansion.key(agent.name, listOf(profile.kind.name, profile.customProfileId.orEmpty(),
        profile.resolvedBaseUrl, profile.dshApi).joinToString("|"))

internal fun composerSelectionKey(chatScope: String, catalog: String): String =
    ActivityTimelineExpansion.key(chatScope, catalog)

internal data class ComposerModelSettings(
    val scope: String,
    val catalog: String,
    val active: String,
    val agentLabel: String,
    val locked: Boolean,
    val models: List<DiscoveredModel>,
    val fetch: suspend (Boolean) -> ModelDiscoveryResult,
    val apply: (String) -> Boolean,
)

internal enum class ProjectProviderGroup { ACCOUNT, API, CUSTOM }

internal data class ProjectProviderChoice(val profile: ProviderProfile, val engine: AgentKind, val issue: String?,
    val selectable: Boolean = true) {
    val group: ProjectProviderGroup get() = when {
        profile.isAntigravityRoute || profile.kind == ProviderKind.CLAUDE -> ProjectProviderGroup.ACCOUNT
        profile.kind == ProviderKind.CUSTOM -> ProjectProviderGroup.CUSTOM
        else -> ProjectProviderGroup.API
    }
}

internal data class ProjectProviderPicker(
    val projectId: String,
    val selectedProfile: String?,
    val profiles: List<ProviderProfile>,
    val selectedLabel: String,
    val locked: Boolean,
    val apply: (String?) -> Boolean,
    val choices: List<ProjectProviderChoice> = emptyList(),
    val defaultLabel: String = "",
    val selectedStatus: String? = null,
    val runtime: AgentKind? = null,
    val global: Boolean = false,
    val defaultSelectable: Boolean = true,
    val startOnProviders: Boolean = false,
    val pendingProjectSelection: Boolean = false,
)

@Composable
internal fun ComposerModelControl(
    config: ComposerModelSettings?, fallbackModel: String, providerLabel: String,
    projectPicker: ProjectProviderPicker? = null,
) {
    if (config != null || projectPicker != null) {
        var open by rememberSaveable(projectPicker?.projectId ?: config?.scope) { mutableStateOf(false) }
        ComposerProviderLabel(config?.agentLabel ?: providerLabel, config?.active ?: fallbackModel,
            Modifier, { open = true })
        if (open) ComposerModelSheet(config, projectPicker, onDismiss = { open = false })
    } else Column(Modifier.padding(horizontal = 4.dp)) {
        Text(providerLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (fallbackModel.isNotBlank()) Text(fallbackModel, style = MaterialTheme.typography.labelMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun ComposerModelButton(config: ComposerModelSettings, modifier: Modifier = Modifier) {
    var open by rememberSaveable(config.scope, config.catalog) { mutableStateOf(false) }
    ComposerProviderLabel(config.agentLabel, config.active, modifier, { open = true })
    if (open) ComposerModelSheet(config, null, onDismiss = { open = false })
}

@Composable
internal fun ComposerProviderLabel(label: String, model: String, modifier: Modifier, onOpen: () -> Unit) {
    Row(modifier.heightIn(min = 44.dp).widthIn(max = 132.dp)
        .clickable(role = Role.Button, onClick = onOpen).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f, fill = false)) {
            Text(label, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(model.ifBlank { stringResource(R.string.provider_available_models) },
                style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Default.KeyboardArrowDown, null, Modifier.size(15.dp))
    }
}

@Composable
internal fun ComposerModelSheet(
    config: ComposerModelSettings?,
    projectPicker: ProjectProviderPicker?,
    onDismiss: () -> Unit,
) {
    var showModels by rememberSaveable(projectPicker?.projectId, config?.scope) { mutableStateOf(config != null && projectPicker?.startOnProviders != true) }
    var providerError by remember(projectPicker?.projectId, projectPicker?.selectedProfile) { mutableStateOf(false) }
    val blocked = stringResource(R.string.chat_model_selection_blocked)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = minOf(maxHeight, 600.dp)),
                shape = MaterialTheme.shapes.extraLarge,
                tonalElevation = 5.dp,
            ) {
                Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(when {
                            projectPicker == null -> R.string.project_ai_tab_model
                            projectPicker.global -> R.string.global_ai_configuration
                            else -> R.string.project_ai_configuration
                        }), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, stringResource(R.string.chat_model_close_picker))
                        }
                    }
                    if (projectPicker != null) {
                        Text(projectPicker.selectedLabel, style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(!showModels, { showModels = false },
                                { Text(stringResource(R.string.project_ai_tab_provider), maxLines = 1) }, Modifier.weight(1f))
                            FilterChip(showModels, { showModels = true },
                                { Text(stringResource(R.string.project_ai_tab_model), maxLines = 1) }, Modifier.weight(1f))
                        }
                        if (providerError || projectPicker.locked && !showModels)
                            Text(blocked, style = MaterialTheme.typography.bodySmall)
                        if (!showModels) {
                            ProjectProviderGroups(projectPicker) { selected ->
                                providerError = !projectPicker.apply(selected)
                                if (!providerError) showModels = true
                            }
                            return@Column
                        }
                        projectPicker.selectedStatus?.let {
                            Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (projectPicker?.pendingProjectSelection == true) Unit // The old provider's catalog is not the pending selection.
                    else if (config != null) ComposerModelCatalog(config, onDismiss)
                    else Text(stringResource(R.string.project_ai_models_unavailable),
                        Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

internal fun filterComposerProviders(
    choices: List<ProjectProviderChoice>, query: String, group: ProjectProviderGroup?,
): List<ProjectProviderChoice> {
    val term = query.trim()
    return choices.filter {
        (group == null || it.group == group) && (term.isEmpty() ||
            it.profile.connectionLabel.contains(term, ignoreCase = true) ||
            it.profile.model.contains(term, ignoreCase = true))
    }.distinctBy { it.profile.selectionId }
}

private fun groupLabel(group: ProjectProviderGroup): Int = when (group) {
    ProjectProviderGroup.ACCOUNT -> R.string.project_ai_group_account
    ProjectProviderGroup.API -> R.string.project_ai_group_api
    ProjectProviderGroup.CUSTOM -> R.string.project_ai_group_custom
}

@Composable
private fun ColumnScope.ProjectProviderGroups(picker: ProjectProviderPicker, choose: (String?) -> Unit) {
    var query by rememberSaveable(picker.projectId) { mutableStateOf("") }
    var groupName by rememberSaveable(picker.projectId) { mutableStateOf("") }
    val groupFilter = ProjectProviderGroup.entries.firstOrNull { it.name == groupName }
    val candidates = picker.choices.ifEmpty {
        picker.profiles.map { ProjectProviderChoice(it, picker.runtime ?: AgentKind.DEEPSEEK_HARNESS, null) }
    }
    val rows = remember(candidates, query, groupFilter) { filterComposerProviders(candidates, query, groupFilter) }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
        placeholder = { Text(stringResource(R.string.chat_model_search_providers)) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = if (query.isNotEmpty()) {
            { IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, stringResource(R.string.chat_model_clear_search)) } }
        } else null)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(groupFilter == null, { groupName = "" }, { Text(stringResource(R.string.chat_model_all_providers)) })
        ProjectProviderGroup.entries.forEach { group ->
            FilterChip(groupFilter == group, { groupName = group.name }, { Text(stringResource(groupLabel(group))) })
        }
    }
    LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(bottom = 8.dp)) {
        if (groupFilter == null && query.isBlank()) item("app-default") {
            ProjectProviderRow(stringResource(R.string.project_ai_provider_default), picker.defaultLabel,
                picker.selectedProfile == null, !picker.locked && picker.defaultSelectable) { choose(null) }
        }
        if (rows.isEmpty()) item("empty-providers") {
            Text(stringResource(if (groupFilter == ProjectProviderGroup.CUSTOM && query.isBlank())
                R.string.project_ai_add_custom else R.string.chat_model_no_matching_providers),
                Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodySmall)
        }
        for (group in ProjectProviderGroup.entries) {
            val grouped = rows.filter { it.group == group }
            if (grouped.isEmpty()) continue
            item("group-${group.name}") {
                HorizontalDivider()
                Text(stringResource(groupLabel(group)), Modifier.padding(start = 12.dp, top = 8.dp, bottom = 3.dp),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            items(grouped, key = { it.profile.selectionId }) { row ->
                val info = when {
                    row.profile.isAntigravityRoute -> stringResource(R.string.project_ai_google_account)
                    row.profile.kind == ProviderKind.CLAUDE -> stringResource(R.string.project_ai_claude_account)
                    else -> row.profile.model
                }
                val message = listOfNotNull(info.takeIf(String::isNotBlank), row.issue).joinToString(" · ")
                ProjectProviderRow(row.profile.connectionLabel, message,
                    picker.selectedProfile == row.profile.selectionId, !picker.locked && row.selectable) { choose(row.profile.selectionId) }
            }
        }
    }
}

@Composable
private fun ProjectProviderRow(title: String, detail: String, selected: Boolean, enabled: Boolean, choose: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = if (detail.isBlank()) null else { { Text(detail, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
        trailingContent = if (selected) { { Icon(Icons.Default.Check, stringResource(R.string.chat_model_selected)) } } else null,
        modifier = Modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = choose),
    )
}

@Composable
private fun ColumnScope.ComposerModelCatalog(config: ComposerModelSettings, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var models by remember(config.catalog) { mutableStateOf(config.models) }
    var query by rememberSaveable(config.catalog) { mutableStateOf("") }
    var loading by remember(config.catalog) { mutableStateOf(false) }
    var problem by remember(config.catalog) { mutableStateOf<String?>(null) }
    var verifiedCatalog by remember(config.catalog) { mutableStateOf(false) }
    val genericError = stringResource(R.string.chat_model_catalog_failed)
    val blocked = stringResource(R.string.chat_model_selection_blocked)
    suspend fun fetch(force: Boolean) {
        if (loading) return
        loading = true
        problem = null
        verifiedCatalog = false
        try {
            when (val reply = config.fetch(force)) {
                is ModelDiscoveryResult.Success -> {
                    models = reply.models
                    if (force) verifiedCatalog = true
                }
                is ModelDiscoveryResult.Failure -> problem = reply.message
            }
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { problem = genericError }
        finally { loading = false }
    }
    LaunchedEffect(config.catalog) { if (models.isEmpty()) fetch(false) }
    val filtered = remember(query, models) {
        val term = query.trim()
        models.filter { term.isEmpty() || it.id.contains(term, true) || it.displayName.contains(term, true) }
    }
    if (config.locked) Text(blocked, style = MaterialTheme.typography.bodySmall)
    if (verifiedCatalog) Text(stringResource(R.string.project_ai_catalog_reached),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(query, { query = it }, Modifier.weight(1f), singleLine = true,
            placeholder = { Text(stringResource(R.string.provider_search_models)) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = if (query.isNotEmpty()) {
                { IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, stringResource(R.string.chat_model_clear_search)) } }
            } else null)
        IconButton(enabled = !loading, onClick = { scope.launch { fetch(true) } }) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(Icons.Default.Refresh, stringResource(R.string.provider_refresh_models))
        }
    }
    if (!loading && filtered.isEmpty())
        Text(stringResource(R.string.provider_no_matching_models), Modifier.padding(vertical = 12.dp))
    LazyColumn(Modifier.weight(1f, fill = false), contentPadding = PaddingValues(bottom = 18.dp)) {
        items(filtered.distinctBy { it.id }, key = { it.id }) { option ->
            val selected = option.id == config.active
            ListItem(
                headlineContent = { Text(option.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = option.id.takeIf { it != option.displayName }?.let {
                    { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                },
                trailingContent = if (selected) {
                    { Icon(Icons.Default.Check, stringResource(R.string.chat_model_selected)) }
                } else null,
                modifier = Modifier.selectable(selected, enabled = !config.locked, role = Role.RadioButton) {
                    if (config.apply(option.id)) onDismiss() else problem = blocked
                },
            )
        }
    }
}
