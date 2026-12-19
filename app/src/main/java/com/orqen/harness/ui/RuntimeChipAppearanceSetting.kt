package com.orqen.harness.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orqen.harness.R
import com.orqen.harness.runtime.RuntimeChipPreferences

@Composable
internal fun RuntimeChipAppearanceSetting() {
    val context = LocalContext.current
    val prefs = remember(context) { RuntimeChipPreferences(context) }
    var checked by remember(prefs) { mutableStateOf(prefs.showStatus) }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .toggleable(value = checked, role = Role.Switch) {
                checked = it
                prefs.showStatus = it
            }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.rt_notice_chip_status_setting), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.rt_notice_chip_status_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked, onCheckedChange = null)
    }
}
