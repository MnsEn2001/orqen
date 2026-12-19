package com.orqen.harness.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.ui.theme.AccentPalette
import com.orqen.harness.ui.theme.rgb

data class AppearancePaletteState(val palette: AccentPalette?, val save: (AccentPalette?) -> Unit)

val LocalAppearancePalette = staticCompositionLocalOf { AppearancePaletteState(null) {} }

private val appearancePresets = listOf(
    R.string.palette_default to null,
    R.string.palette_matcha to AccentPalette(0x557748, 0xA6B672),
    R.string.palette_lavender to AccentPalette(0x775AC0, 0xAD79AD),
    R.string.palette_ocean to AccentPalette(0x187D91, 0x627ABC),
    R.string.palette_peach to AccentPalette(0xC15B49, 0xB17A3D),
    R.string.palette_coffee to AccentPalette(0x8C5D44, 0x7C7454),
)

@Composable
internal fun AppearancePaletteSettings() {
    val state = LocalAppearancePalette.current
    var custom by rememberSaveable { mutableStateOf(false) }
    var primaryHex by rememberSaveable { mutableStateOf("") }
    var secondaryHex by rememberSaveable { mutableStateOf("") }
    var editingSecondary by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.palette_description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    appearancePresets.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { (id, palette) ->
                val selected = palette == state.palette
                Surface(
                    onClick = { state.save(palette) },
                    modifier = Modifier.weight(1f).heightIn(min = 58.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PaletteSwatches(palette ?: AccentPalette(0x10B981, 0x6EE7B7), Modifier.width(54.dp))
                        Text(
                            (if (selected) "✓ " else "") + stringResource(id),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
    OutlinedButton(onClick = {
        primaryHex = "#" + AccentPalette.formatRgb(state.palette?.primary ?: 0x10B981)
        secondaryHex = "#" + AccentPalette.formatRgb(state.palette?.secondary ?: 0x6EE7B7)
        editingSecondary = false
        custom = true
    }) { Text(stringResource(R.string.palette_custom)) }
    if (custom) {
        val primary = AccentPalette.parseRgb(primaryHex)
        val secondary = AccentPalette.parseRgb(secondaryHex)
        AlertDialog(
            onDismissRequest = { custom = false },
            title = { Text(stringResource(R.string.palette_custom)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!editingSecondary, { editingSecondary = false },
                            label = { Text(stringResource(R.string.palette_primary)) })
                        FilterChip(editingSecondary, { editingSecondary = true },
                            label = { Text(stringResource(R.string.palette_secondary)) })
                    }
                    val hex = if (editingSecondary) secondaryHex else primaryHex
                    val selectedRgb = (if (editingSecondary) secondary else primary) ?: 0x10B981
                    fun updateHex(value: String) {
                        if (editingSecondary) secondaryHex = value else primaryHex = value
                    }
                    // Choose a color visually, with a hex input for exact brand matches.
                    listOf(R.string.palette_red to 16, R.string.palette_green to 8, R.string.palette_blue to 0)
                        .forEach { (label, shift) ->
                            val component = (selectedRgb shr shift) and 255
                            val sliderLabel = stringResource(label)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(label), Modifier.width(40.dp), style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = component.toFloat(),
                                    onValueChange = { value ->
                                        val next = (selectedRgb and (255 shl shift).inv()) or (value.toInt().coerceIn(0, 255) shl shift)
                                        updateHex("#%06X".format(next))
                                    },
                                    valueRange = 0f..255f,
                                    modifier = Modifier.weight(1f).semantics { contentDescription = sliderLabel },
                                )
                            }
                        }
                    OutlinedTextField(hex, { if (it.length <= 7) updateHex(it) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true, isError = AccentPalette.parseRgb(hex) == null,
                        label = { Text(stringResource(R.string.palette_hex)) }, placeholder = { Text("#10B981") })
                    if (primary != null && secondary != null) PaletteSwatches(AccentPalette(primary, secondary))
                    else Text(stringResource(R.string.palette_hex_help), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = primary != null && secondary != null,
                    onClick = {
                        if (primary != null && secondary != null) {
                            state.save(AccentPalette(primary, secondary))
                            custom = false
                        }
                    },
                ) { Text(stringResource(R.string.palette_apply)) }
            },
            dismissButton = { TextButton(onClick = { custom = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}

@Composable
private fun PaletteSwatches(palette: AccentPalette, modifier: Modifier = Modifier) {
    Row(modifier.height(12.dp).clip(RoundedCornerShape(6.dp)), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).fillMaxHeight().background(rgb(palette.primary ?: 0x10B981)))
        Box(Modifier.weight(1f).fillMaxHeight().background(rgb(palette.secondary ?: 0x6EE7B7)))
    }
}
