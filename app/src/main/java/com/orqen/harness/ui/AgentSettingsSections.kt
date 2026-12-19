package com.orqen.harness.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orqen.harness.R
import com.orqen.harness.data.ResumePromptDefaults
import com.orqen.harness.intelligence.ContextLimitSettings
import com.orqen.harness.intelligence.ContextSettingsScope
import com.orqen.harness.intelligence.ContextWindowPreset
import com.orqen.harness.intelligence.EffectiveContextLimits
import com.orqen.harness.intelligence.SessionContextTelemetry
import java.util.Locale

/**
 * Settings → Context and usage.
 *
 * Edits the limits that Orqen actually applies: the values are persisted per
 * scope and immediately published to the telemetry registry, so the top-bar ring
 * and the request budget change with them.
 */
@Composable
fun ContextSettingsPanel(
    current: ContextLimitSettings,
    scope: ContextSettingsScope,
    effective: EffectiveContextLimits,
    telemetry: SessionContextTelemetry?,
    onScopeChange: (ContextSettingsScope) -> Unit,
    onSave: (ContextLimitSettings) -> Unit,
    onReset: () -> Unit,
    onCompact: () -> Unit,
    chatInline: Boolean = false,
) {
    var draft by remember(current, scope) { mutableStateOf(current) }
    // Preserve the typed form while editing, then clamp only on apply.
    var thresholdDraft by remember(current, scope) { mutableStateOf(current.compactThresholdPercent.toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        if (!chatInline) {
            Text(
                stringResource(R.string.ctx_scope_title),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    ContextSettingsScope.GLOBAL to R.string.ctx_scope_global,
                    ContextSettingsScope.PROVIDER to R.string.ctx_scope_provider,
                    ContextSettingsScope.MODEL to R.string.ctx_scope_model,
                    ContextSettingsScope.CHAT to R.string.ctx_scope_chat,
                ).forEach { (candidate, label) ->
                    FilterChip(
                        selected = scope == candidate,
                        onClick = { onScopeChange(candidate) },
                        label = { Text(stringResource(label), fontSize = 11.sp) },
                    )
                }
            }

            Text(
                stringResource(R.string.ctx_preset_title),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    ContextWindowPreset.AUTO to stringResource(R.string.ctx_preset_auto),
                    ContextWindowPreset.K8 to "8K",
                    ContextWindowPreset.K16 to "16K",
                    ContextWindowPreset.K32 to "32K",
                    ContextWindowPreset.K64 to "64K",
                    ContextWindowPreset.K128 to "128K",
                    ContextWindowPreset.K200 to "200K",
                    ContextWindowPreset.K256 to "256K",
                    ContextWindowPreset.K512 to "512K",
                    ContextWindowPreset.M1 to "1M",
                    ContextWindowPreset.M2 to "2M",
                    ContextWindowPreset.CUSTOM to stringResource(R.string.ctx_preset_custom),
                ).forEach { (preset, label) ->
                    FilterChip(
                        selected = ContextWindowPreset.fromId(draft.preset) == preset,
                        onClick = { draft = draft.copy(preset = preset.id) },
                        label = { Text(label, fontSize = 11.sp) },
                    )
                }
            }

        }

        if (ContextWindowPreset.fromId(draft.preset) == ContextWindowPreset.CUSTOM) {
            TokenField(
                label = stringResource(R.string.ctx_effective_window),
                value = draft.customWindowTokens,
                onValueChange = { draft = draft.copy(customWindowTokens = it) },
            )
        }

        TokenField(
            label = stringResource(R.string.ctx_max_context),
            value = draft.maxContextTokens,
            onValueChange = { draft = draft.copy(maxContextTokens = it) },
        )
        TokenField(
            label = stringResource(R.string.ctx_reserved_output),
            value = draft.reservedOutputTokens,
            onValueChange = { draft = draft.copy(reservedOutputTokens = it) },
        )
        TokenField(
            label = stringResource(R.string.ctx_max_output),
            value = draft.maxOutputTokens,
            onValueChange = { draft = draft.copy(maxOutputTokens = it) },
        )

        if (!chatInline) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.ctx_auto_compact),
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = draft.autoCompact,
                onCheckedChange = { draft = draft.copy(autoCompact = it) },
            )
        }
        OutlinedTextField(
            value = thresholdDraft,
            onValueChange = { thresholdDraft = it.filter(Char::isDigit).take(2) },
            label = { Text(stringResource(R.string.ctx_compact_threshold), fontSize = 12.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        val threshold = thresholdDraft.toIntOrNull()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { threshold?.let { onSave(draft.copy(compactThresholdPercent = it)) } },
                enabled = threshold != null && threshold in 50..98,
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(if (chatInline) R.string.ctx_chat_apply else R.string.resume_save), fontSize = 12.sp) }
            if (!chatInline) OutlinedButton(onClick = {
                onReset()
                draft = ContextLimitSettings.DEFAULT
                thresholdDraft = draft.compactThresholdPercent.toString()
            }, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.ctx_reset_default), fontSize = 12.sp)
            }
        }
        if (!chatInline) {
            OutlinedButton(onClick = onCompact, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.ctx_manual_compact), fontSize = 12.sp)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Text(
                stringResource(R.string.ctx_usage_breakdown),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            UsageRow(
                stringResource(R.string.ctx_model_window),
                effective.modelWindowTokens.toString(),
            )
            UsageRow(
                stringResource(R.string.ctx_effective_window),
                effective.effectiveWindowTokens.toString(),
            )
            UsageRow(stringResource(R.string.ctx_reserved_output), effective.reservedOutputTokens.toString())
            UsageRow(stringResource(R.string.ctx_max_output), effective.maxOutputTokens.toString())
            telemetry?.let {
                UsageRow("Used context", it.usedContextTokens.toString())
                UsageRow("Remaining", it.availableContextTokens.toString())
                UsageRow("Input tokens", it.sessionInputTokens.toString())
                UsageRow("Output tokens", it.sessionOutputTokens.toString())
                UsageRow("Cached tokens", (it.sessionCacheReadTokens + it.sessionCacheWriteTokens).toString())
                UsageRow("API requests", it.sessionRequestCount.toString())
                UsageRow("Provider", it.provider.ifBlank { "—" })
                UsageRow("Model", it.model.ifBlank { "—" })
            }

            if (effective.clampedByModel) {
                Text(
                    stringResource(R.string.ctx_clamped_note),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            // Honest statement: a CLI runtime cannot be resized by the app.
            Text(
                stringResource(R.string.ctx_budget_note),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Settings → Coding → Resume prompt. */
@Composable
fun ResumePromptPanel(
    current: String,
    isCustom: Boolean,
    chatOverride: Boolean,
    canEditChatOverride: Boolean,
    onChatScopeChange: (Boolean) -> Unit,
    onSaveGlobal: (String) -> Unit,
    onSaveChat: (String?) -> Unit,
    onReset: () -> Unit,
) {
    var text by remember(current, chatOverride) { mutableStateOf(current) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        CodingSettingsTitle(stringResource(R.string.settings_coding_resume_header))
        Text(
            stringResource(R.string.settings_coding_resume_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (canEditChatOverride) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.resume_scope_chat),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = chatOverride, onCheckedChange = onChatScopeChange)
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            minLines = 4,
            maxLines = 8,
            modifier = Modifier.fillMaxWidth(),
            label = {
                Text(
                    stringResource(
                        if (chatOverride) R.string.resume_scope_chat else R.string.resume_scope_global,
                    ),
                )
            },
            supportingText = {
                Text(
                    stringResource(if (isCustom) R.string.resume_custom_badge else R.string.resume_builtin_badge),
                    fontSize = 10.sp,
                )
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { if (chatOverride) onSaveChat(text) else onSaveGlobal(text) },
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.resume_save), fontSize = 12.sp) }
            OutlinedButton(
                onClick = {
                    text = ResumePromptDefaults.BUILT_IN
                    onReset()
                },
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.resume_reset), fontSize = 12.sp) }
        }
        if (chatOverride) {
            OutlinedButton(
                onClick = { onSaveChat(null) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.resume_scope_global), fontSize = 12.sp) }
        }
    }
}

@Composable
private fun CodingSettingsTitle(title: String) {
    Text(
        title,
        modifier = Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun TokenField(label: String, value: Long, onValueChange: (Long) -> Unit) {
    OutlinedTextField(
        value = if (value <= 0L) "" else value.toString(),
        onValueChange = { typed -> onValueChange(typed.filter(Char::isDigit).take(9).toLongOrNull() ?: 0L) },
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun UsageRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

/** Formats a token count compactly for compact UI rows. */
internal fun formatTokenCount(tokens: Long): String = when {
    tokens >= 1_000_000L -> String.format(Locale.ROOT, "%.1fM", tokens / 1_000_000.0)
    tokens >= 1_000L -> String.format(Locale.ROOT, "%.0fK", tokens / 1_000.0)
    else -> tokens.toString()
}
