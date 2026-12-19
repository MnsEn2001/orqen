package com.orqen.harness.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.intelligence.ContextLimitSettings
import com.orqen.harness.intelligence.ContextSettingsScope
import com.orqen.harness.intelligence.ContextWindowPreset
import com.orqen.harness.intelligence.EffectiveContextLimits
import com.orqen.harness.intelligence.ManagedRunTokenLimits

data class ChatContextQuickSettings(
    val key: String,
    val chatOverride: ContextLimitSettings?,
    val effective: EffectiveContextLimits,
    val managed: Boolean,
    val onSave: (ContextLimitSettings) -> Unit,
) {
    internal val editBase: ContextLimitSettings get() = chatOverride ?: ContextLimitSettings(
        autoCompact = effective.autoCompact, compactThresholdPercent = effective.compactThresholdPercent,
    )

    internal fun withPreset(preset: ContextWindowPreset): ContextLimitSettings = editBase.copy(
        preset = preset.id,
        maxContextTokens = 0L,
        customWindowTokens = if (preset == ContextWindowPreset.CUSTOM) {
            editBase.customWindowTokens.takeIf { it > 0 } ?: effective.effectiveWindowTokens
        } else 0L,
    )
}

@Composable
internal fun ChatContextControls(settings: ChatContextQuickSettings) {
    var advanced by remember(settings.key) { mutableStateOf(false) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.ctx_chat_title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(if (settings.managed) R.string.ctx_chat_managed_note else R.string.ctx_chat_native_note),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.ctx_chat_budget, formatCompactTokens(settings.effective.effectiveWindowTokens)),
                style = MaterialTheme.typography.labelMedium,
            )
            val selectedPreset = ContextWindowPreset.fromId(settings.editBase.preset)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ContextWindowPreset.entries.forEach { preset ->
                    val label = when (preset) {
                        ContextWindowPreset.AUTO -> stringResource(R.string.ctx_chat_inherit)
                        ContextWindowPreset.CUSTOM -> stringResource(R.string.ctx_chat_custom)
                        else -> preset.id.uppercase(java.util.Locale.ROOT)
                    }
                    FilterChip(
                        selected = preset == selectedPreset && (preset != ContextWindowPreset.AUTO ||
                            settings.editBase.maxContextTokens == 0L),
                        onClick = {
                            settings.onSave(settings.withPreset(preset))
                            if (preset == ContextWindowPreset.CUSTOM) advanced = true
                        },
                        label = { Text(label) },
                    )
                }
            }
            if (settings.managed) ManagedRunBudgetControls(settings)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ctx_chat_auto_compact), Modifier.weight(1f))
                Switch(
                    checked = settings.effective.autoCompact,
                    onCheckedChange = { settings.onSave(settings.editBase.copy(autoCompact = it)) },
                )
            }
            TextButton(onClick = { advanced = !advanced }) {
                Text(stringResource(if (advanced) R.string.ctx_chat_less else R.string.ctx_chat_advanced))
            }
            if (advanced) {
                ContextSettingsPanel(
                    current = settings.editBase,
                    scope = ContextSettingsScope.CHAT,
                    effective = settings.effective,
                    telemetry = null,
                    onScopeChange = {},
                    onSave = settings.onSave,
                    onReset = {},
                    onCompact = {},
                    chatInline = true,
                )
            }
            if (settings.chatOverride != null) {
                TextButton(onClick = { settings.onSave(ContextLimitSettings.DEFAULT) }) {
                    Text(stringResource(R.string.ctx_chat_reset))
                }
            }
        }
    }
}

@Composable
private fun ManagedRunBudgetControls(settings: ChatContextQuickSettings) {
    val stored = settings.chatOverride ?: ContextLimitSettings.DEFAULT
    Text(stringResource(R.string.ctx_managed_run_limit, formatCompactTokens(settings.effective.managedRunTokenLimit)),
        style = MaterialTheme.typography.labelMedium)
    Text(stringResource(R.string.ctx_managed_run_limit_note), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (listOf(0L) + ManagedRunTokenLimits.choices).forEach { limit ->
            val label = if (limit == 0L) stringResource(R.string.ctx_chat_inherit) else formatCompactTokens(limit)
            FilterChip(selected = stored.managedRunTokenLimit == limit,
                onClick = { settings.onSave(stored.copy(managedRunTokenLimit = limit)) },
                label = { Text(label) })
        }
    }
}
