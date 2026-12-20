package com.orqen.harness.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.CustomProviderProfile
import com.orqen.harness.model.CustomProviderSummary
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.network.DiscoveredModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class CustomProfileProbe(val message: String, val ok: Boolean, val models: List<DiscoveredModel> = emptyList())

internal data class CustomProviderActions(
    val save: (CustomProviderProfile, String, String, Boolean, Boolean) -> String?,
    val use: (String) -> String?,
    val delete: (String) -> String?,
    val probe: suspend (CustomProviderProfile, String, String, Boolean, Boolean, Boolean) -> CustomProfileProbe,
)

@Composable
internal fun CustomProfilesCard(
    state: AppUiState,
    actions: CustomProviderActions,
    installEngine: (AgentKind) -> Unit,
) {
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf<CustomProviderProfile?>(null) }
    var remove by remember { mutableStateOf<CustomProviderSummary?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    val busy = state.isRunning || state.androidBuildRunning || state.cloudBuildRunning
    val activeId = state.provider.customProfileId.takeIf { state.provider.kind == ProviderKind.CUSTOM }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.custom_profiles_title), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium)
                Button(enabled = !busy, onClick = {
                    status = null
                    draft = CustomProviderProfile(engine = AgentKind.DEEPSEEK_HARNESS)
                }) { Text(stringResource(R.string.custom_profile_add)) }
            }
            Text(stringResource(R.string.custom_profiles_explainer), style = MaterialTheme.typography.bodySmall)
            if (state.customProviders.isEmpty()) Text(stringResource(R.string.custom_profiles_empty),
                style = MaterialTheme.typography.bodyMedium)
            state.customProviders.forEach { saved ->
                key(saved.profile.id) {
                    val entry = saved.profile
                    val active = entry.id == activeId
                    val expanded = expandedId == entry.id
                    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                        color = if (active) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface) {
                        Column {
                            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable {
                                expandedId = nextExpandedProvider(expandedId, entry.id)
                            }.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                    Text("${entry.model} · ${entry.engine.title}", style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (active) Text(stringResource(R.string.custom_profile_active), color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 80.dp))
                                Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    stringResource(if (expanded) R.string.activity_collapse else R.string.activity_expand),
                                    Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            AnimatedVisibility(expanded) {
                                Column(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp)) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text(entry.baseUrl, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(stringResource(when {
                                        saved.hasKey -> R.string.custom_profile_key_saved
                                        saved.hasHeaders -> R.string.custom_profile_headers_saved
                                        else -> R.string.custom_profile_no_key
                                    }), style = MaterialTheme.typography.labelSmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(enabled = !busy && !active && state.installedAgentVersions.containsKey(entry.engine),
                                            onClick = { status = actions.use(entry.id) }) { Text(stringResource(R.string.custom_profile_use)) }
                                        TextButton(enabled = !busy, onClick = { status = null; draft = entry }) {
                                            Text(stringResource(R.string.custom_profile_edit))
                                        }
                                        TextButton(enabled = !busy, onClick = { remove = saved }) {
                                            Text(stringResource(R.string.custom_profile_remove))
                                        }
                                    }
                                    if (!state.installedAgentVersions.containsKey(entry.engine)) {
                                        TextButton(enabled = !busy && state.agentInstalling == null,
                                            onClick = { installEngine(entry.engine) }) {
                                            Text(stringResource(R.string.custom_profile_install_engine, entry.engine.title))
                                        }
                                    }
                                }
                            }
                        }
                    }

                }
            }
            status?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
    draft?.let { initial ->
        val saved = state.customProviders.firstOrNull { it.profile.id == initial.id }
        CustomProfileEditor(initial, saved, actions, !busy, onClose = { draft = null })
    }
    remove?.let { saved ->
        AlertDialog(
            onDismissRequest = { remove = null },
            title = { Text(stringResource(R.string.custom_profile_remove_title, saved.profile.name)) },
            text = { Text(stringResource(R.string.custom_profile_remove_body)) },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                status = actions.delete(saved.profile.id)
                remove = null
            }) { Text(stringResource(R.string.custom_profile_remove), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

internal fun nextExpandedProvider(previous: String?, id: String): String? =
    id.takeUnless { it == previous }

private data class CustomModelLookup(
    val url: String,
    val engine: AgentKind,
    val protocol: String,
    val key: String,
    val headers: String,
    val clearKey: Boolean,
    val clearHeaders: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomProfileEditor(
    initial: CustomProviderProfile,
    existing: CustomProviderSummary?,
    actions: CustomProviderActions,
    canSave: Boolean,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var entry by remember(initial.id) { mutableStateOf(initial.copy(
        protocol = if (existing == null && initial.engine == AgentKind.DEEPSEEK_HARNESS)
            "openai-completions" else initial.protocol)) }
    var urlInput by remember(initial.id) { mutableStateOf(initial.baseUrl) }
    var key by remember(initial.id) { mutableStateOf("") }
    var headers by remember(initial.id) { mutableStateOf("") }
    var clearKey by remember(initial.id) { mutableStateOf(false) }
    var clearHeaders by remember(initial.id) { mutableStateOf(false) }
    var allowWithoutKey by remember(initial.id) { mutableStateOf(false) }
    var urlEditing by remember { mutableStateOf(false) }
    var keyEditing by remember { mutableStateOf(false) }
    var headerEditing by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    var manualModel by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf(emptyList<DiscoveredModel>()) }
    var modelResult by remember { mutableStateOf<CustomProfileProbe?>(null) }
    var connectionResult by remember { mutableStateOf<CustomProfileProbe?>(null) }
    var busy by remember { mutableStateOf<Boolean?>(null) } // true = list, false = test
    var lastAuto by remember { mutableStateOf<CustomModelLookup?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    val genericFailure = stringResource(R.string.custom_profile_check_failed)

    val endpoint = parseCustomEndpointInput(urlInput)
    val canonical = endpoint?.baseUrl.orEmpty()
    val endpointChanged = existing != null && canonical != initial.baseUrl.trim().trimEnd('/')
    val keptKey = existing?.hasKey == true && !endpointChanged && !clearKey
    val keptHeaders = existing?.hasHeaders == true && !endpointChanged && !clearHeaders &&
        entry.engine == AgentKind.CLAUDE_CODE
    val ready = key.isNotBlank() && !clearKey || keptKey || allowWithoutKey || keptHeaders ||
        (entry.engine == AgentKind.CLAUDE_CODE && headers.isNotBlank() && !clearHeaders)
    val lookup = CustomModelLookup(canonical, entry.engine, entry.protocol, key, headers, clearKey, clearHeaders)

    fun invalidate() {
        generation++
        job?.cancel()
        busy = null
        lastAuto = null
        models = emptyList()
        modelResult = null
        connectionResult = null
        picker = false
    }

    fun probe(discover: Boolean) {
        if (busy != null || endpoint == null || !ready || (!discover && entry.model.isBlank())) return
        val draft = entry.copy(baseUrl = endpoint.baseUrl,
            name = entry.name.ifBlank { "Custom" },
            model = if (discover) "list-models" else entry.model)
        val selected = lookup
        if (discover) lastAuto = selected
        val ticket = ++generation
        busy = discover
        if (discover) modelResult = null else connectionResult = null
        job = scope.launch {
            try {
                val checked = actions.probe(draft, selected.key, selected.headers, selected.clearKey, selected.clearHeaders, discover)
                if (ticket != generation) return@launch
                if (discover) {
                    modelResult = checked
                    models = checked.models
                    entry = entry.copy(model = selectOnlyAvailableModel(entry.model, models))
                } else connectionResult = checked
            } catch (cancel: CancellationException) { throw cancel }
              catch (_: Exception) {
                if (ticket == generation) {
                    val failure = CustomProfileProbe(genericFailure, false)
                    if (discover) modelResult = failure else connectionResult = failure
                }
            } finally {
                if (ticket == generation) busy = null
            }
        }
    }

    val canAuto = shouldLoadCustomModels(endpoint, ready, urlEditing, keyEditing || headerEditing)
    LaunchedEffect(lookup, canAuto, busy) {
        if (canAuto && busy == null && lastAuto != lookup) {
            delay(450)
            if (lastAuto != lookup) probe(discover = true)
        }
    }

    val formatName = when (entry.protocol) {
        "openai-completions" -> "OpenAI Chat"
        "openai-responses" -> "OpenAI Responses"
        else -> "Anthropic Messages"
    }
    val finalDraft = entry.copy(baseUrl = canonical)
    val pricingProfile = finalDraft.cleaned()?.provider()
    var showPricing by remember { mutableStateOf(false) }
    var priceFields by remember(pricingProfile?.baseUrl, pricingProfile?.model, pricingProfile?.dshApi, entry.id) {
        mutableStateOf(pricingProfile?.let { com.orqen.harness.intelligence.CustomModelPricing.read(appContext, it) }
            ?.fields() ?: List(4) { "" })
    }
    val pricing = com.orqen.harness.intelligence.CustomModelPricing.parse(priceFields)
    val priceValid = priceFields.all(String::isBlank) || pricing != null
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(.96f).fillMaxHeight(.92f).widthIn(max = 640.dp),
            shape = MaterialTheme.shapes.extraLarge, tonalElevation = 4.dp) {
            Column(Modifier.fillMaxSize().imePadding().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(if (existing == null) R.string.custom_profile_add else R.string.custom_profile_edit),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    CustomSetupStep(1, R.string.custom_setup_address, R.string.custom_setup_address_hint)
                    OutlinedTextField(entry.name, { entry = entry.copy(name = it.take(60)) },
                        label = { Text(stringResource(R.string.custom_profile_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(urlInput, { changed ->
                        val value = changed.take(600)
                        val guess = parseCustomEndpointInput(value)
                        if (guess?.baseUrl != canonical) {
                            invalidate()
                            key = ""; headers = ""; clearKey = false; clearHeaders = false; allowWithoutKey = false
                            entry = entry.copy(model = "", protocol = if (entry.engine == AgentKind.CLAUDE_CODE) "anthropic-messages"
                                else guess?.suggestedProtocol ?: "openai-completions")
                        } else if (guess?.suggestedProtocol != null && entry.engine == AgentKind.DEEPSEEK_HARNESS &&
                            guess.suggestedProtocol != entry.protocol) {
                            invalidate()
                            entry = entry.copy(protocol = guess.suggestedProtocol)
                        }
                        urlInput = value
                    }, label = { Text("Base URL") }, placeholder = { Text("https://api.example.com/v1") },
                        isError = urlInput.isNotBlank() && endpoint == null && !urlEditing,
                        singleLine = true, modifier = Modifier.fillMaxWidth().onFocusChanged { urlEditing = it.isFocused },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
                    if (endpoint != null && endpoint.baseUrl != urlInput.trim().trimEnd('/'))
                        Text(stringResource(R.string.custom_setup_normalized, endpoint.baseUrl), style = MaterialTheme.typography.bodySmall)
                    if (urlInput.isNotBlank() && endpoint == null && !urlEditing) Text(stringResource(R.string.custom_profile_invalid),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    if (endpointChanged) Text(stringResource(R.string.custom_profile_route_changed),
                        style = MaterialTheme.typography.bodySmall)

                    CustomSetupStep(2, R.string.custom_setup_format, R.string.custom_setup_format_hint)
                    if (entry.engine == AgentKind.DEEPSEEK_HARNESS) {
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                            listOf("openai-completions" to "OpenAI Chat", "openai-responses" to "OpenAI Responses",
                                "anthropic-messages" to "Anthropic Messages").forEach { (wire, label) ->
                                FilterChip(selected = entry.protocol == wire, onClick = {
                                    if (entry.protocol != wire) { invalidate(); entry = entry.copy(protocol = wire, model = "") }
                                }, label = { Text(label) })
                            }
                        }
                    } else Text("Anthropic Messages", style = MaterialTheme.typography.bodyMedium)
                    val suggestion = endpoint?.suggestedProtocol
                    if (suggestion != null && suggestion != entry.protocol) {
                        TextButton(onClick = {
                            invalidate()
                            entry = entry.copy(engine = AgentKind.DEEPSEEK_HARNESS, protocol = suggestion, model = "")
                        }) { Text(stringResource(R.string.custom_setup_use_suggestion)) }
                    }
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.fillMaxWidth().padding(9.dp)) {
                            Text(stringResource(R.string.custom_setup_engine_line, entry.engine.localizedRuntimeTitle()),
                                style = MaterialTheme.typography.labelLarge)
                            Text(stringResource(R.string.custom_setup_engine_hint, AgentKind.DEEPSEEK_HARNESS.localizedRuntimeTitle()), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { advanced = !advanced }) {
                                Text(stringResource(if (advanced) R.string.custom_setup_hide_advanced else R.string.custom_setup_advanced))
                            }
                            if (advanced) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(AgentKind.DEEPSEEK_HARNESS, AgentKind.CLAUDE_CODE).forEach { engine ->
                                        FilterChip(selected = entry.engine == engine, onClick = {
                                            if (entry.engine != engine) {
                                                invalidate(); headers = ""; clearHeaders = false
                                                entry = entry.copy(engine = engine, model = "", protocol =
                                                    if (engine == AgentKind.CLAUDE_CODE) "anthropic-messages"
                                                    else endpoint?.suggestedProtocol ?: "openai-completions")
                                            }
                                        }, label = { Text(engine.localizedRuntimeTitle(), maxLines = 1) })
                                    }
                                }
                                if (entry.engine == AgentKind.CLAUDE_CODE) {
                                    OutlinedTextField(headers, { invalidate(); headers = it; if (it.isNotBlank()) clearHeaders = false },
                                        label = { Text(stringResource(R.string.custom_profile_headers)) },
                                        maxLines = 4, visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth().onFocusChanged { headerEditing = it.isFocused })
                                    if (existing?.hasHeaders == true && !endpointChanged) {
                                        TextButton(onClick = { invalidate(); clearHeaders = !clearHeaders; headers = "" }) {
                                            Text(stringResource(if (clearHeaders) R.string.custom_profile_undo_clear_key else R.string.custom_profile_clear_headers))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    CustomSetupStep(3, R.string.custom_setup_credential, R.string.custom_setup_credential_hint)
                    OutlinedTextField(key, {
                        if (key != it) invalidate()
                        key = it
                        if (it.isNotBlank()) { clearKey = false; allowWithoutKey = false }
                    }, label = { Text(stringResource(if (keptKey) R.string.custom_profile_replace_key else R.string.custom_setup_key)) },
                        visualTransformation = PasswordVisualTransformation(), singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { keyEditing = it.isFocused })
                    if (existing?.hasKey == true && !endpointChanged) {
                        TextButton(onClick = { invalidate(); clearKey = !clearKey; key = "" }) {
                            Text(stringResource(if (clearKey) R.string.custom_profile_undo_clear_key else R.string.custom_profile_clear_key))
                        }
                    }
                    if (key.isBlank() && !keptKey) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(allowWithoutKey, { invalidate(); allowWithoutKey = it })
                            Text(stringResource(R.string.custom_setup_without_key), style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    CustomSetupStep(4, R.string.custom_setup_model_pick, R.string.custom_setup_model_hint)
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        enabled = models.isNotEmpty(),
                        onClick = { focus.clearFocus(); picker = true },
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, Modifier.size(19.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(entry.model.ifBlank { stringResource(R.string.custom_setup_model_pick) }, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                    if (models.isEmpty() && entry.model.isNotBlank() && !manualModel)
                        Text(stringResource(R.string.custom_setup_selected_id, entry.model), style = MaterialTheme.typography.bodySmall)
                    if (busy == true) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(stringResource(R.string.custom_setup_fetching), style = MaterialTheme.typography.bodySmall)
                    }
                    modelResult?.let { Text(it.message, style = MaterialTheme.typography.bodySmall,
                        color = if (it.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(enabled = ready && endpoint != null && busy == null, onClick = {
                            focus.clearFocus()
                            probe(discover = true)
                        }) { Text(stringResource(R.string.custom_profile_discover)) }
                        TextButton(onClick = { manualModel = !manualModel }) {
                            Text(stringResource(if (manualModel) R.string.custom_setup_hide_manual else R.string.custom_setup_manual_model))
                        }
                    }
                    if (manualModel) {
                        OutlinedTextField(entry.model, {
                            entry = entry.copy(model = it.take(160)); connectionResult = null
                            if (busy == false) { generation++; job?.cancel(); busy = null }
                        }, label = { Text("Model ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    }
                    if (pricingProfile != null) {
                        TextButton(onClick = { showPricing = !showPricing }) {
                            Text(stringResource(R.string.adaptive_pricing))
                        }
                        if (showPricing) {
                            Text(stringResource(R.string.adaptive_pricing_hint), style = MaterialTheme.typography.bodySmall)
                            listOf(R.string.adaptive_uncached_input, R.string.telemetry_output_tokens,
                                R.string.telemetry_cache_read, R.string.telemetry_cache_write).forEachIndexed { index, label ->
                                OutlinedTextField(value = priceFields[index], onValueChange = { text ->
                                    priceFields = priceFields.toMutableList().also { it[index] = text.take(18) }
                                }, label = { Text(stringResource(label)) }, singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                            }
                            if (!priceValid) Text(stringResource(R.string.adaptive_pricing_invalid),
                                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (busy == false) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(stringResource(R.string.custom_setup_testing, formatName), style = MaterialTheme.typography.bodySmall)
                    }
                    connectionResult?.let { Text(it.message, style = MaterialTheme.typography.bodyMedium,
                        color = if (it.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) }
                    TextButton(enabled = busy == null && endpoint != null && ready && entry.model.isNotBlank(),
                        onClick = { focus.clearFocus(); probe(false) }) {
                        Text(stringResource(R.string.custom_profile_test))
                    }
                    Button(enabled = busy == null && canSave && pricingProfile != null && priceValid, onClick = {
                        val error = actions.save(finalDraft, key, headers, clearKey, clearHeaders)
                        if (error == null) {
                            pricingProfile?.let { com.orqen.harness.intelligence.CustomModelPricing.save(appContext, it, pricing) }
                            onClose()
                        } else connectionResult = CustomProfileProbe(error, false)
                    }) { Text(stringResource(R.string.custom_profile_save)) }
                }
            }
        }
    }
    if (picker) CustomModelSearchSheet(models, entry.model, onDismiss = { picker = false }, onSelect = { chosen ->
        entry = entry.copy(model = chosen)
        connectionResult = null
        picker = false
    })
}

@Composable
private fun CustomSetupStep(number: Int, title: Int, hint: Int) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(9.dp),
        modifier = Modifier.padding(top = 5.dp)) {
        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
            Text(number.toString(), Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomModelSearchSheet(models: List<DiscoveredModel>, selected: String, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val visible = remember(models, query) {
        val q = query.trim()
        models.filter { q.isBlank() || it.id.contains(q, true) || it.displayName.contains(q, true) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().heightIn(max = 535.dp).imePadding().padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(stringResource(R.string.custom_setup_model_pick), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(query, { query = it.take(160) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                label = { Text(stringResource(R.string.provider_search_models)) })
            Text(stringResource(R.string.st_models_filtered_count, visible.size, models.size),
                style = MaterialTheme.typography.labelMedium)
            if (visible.isEmpty()) Text(stringResource(R.string.custom_setup_picker_empty))
            LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(visible, key = { it.id }) { item ->
                    val chosen = selected == item.id
                    Surface(shape = MaterialTheme.shapes.medium, color = if (chosen)
                        MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
                        TextButton(onClick = { onSelect(item.id) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text(item.displayName.ifBlank { item.id }, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                if (item.displayName.isNotBlank() && item.displayName != item.id)
                                    Text(item.id, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                            }
                            if (chosen) Text("✓")
                        }
                    }
                }
            }
        }
    }
}
