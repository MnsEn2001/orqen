package com.orqen.harness.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orqen.harness.R

@Composable
internal fun ProjectIdeaChecklist(
    offerId: String,
    offer: ProjectIdeaPicker.Offer,
    onConfirm: (String, Set<Int>, String) -> Unit,
) {
    var checked by rememberSaveable(offerId) { mutableStateOf(arrayListOf<Int>()) }
    var additional by rememberSaveable(offerId) { mutableStateOf("") }
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).testTag("project-idea-checklist"),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        offer.choices.forEachIndexed { index, choice ->
            val selected = index in checked
            Row(
                Modifier.fillMaxWidth().heightIn(min = 46.dp)
                    .toggleable(value = selected, role = Role.Checkbox) { next ->
                        checked = ArrayList(if (next) checked + index else checked - index)
                    }.padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = selected, onCheckedChange = null)
                Text(choice.label, style = MaterialTheme.typography.bodyMedium)
            }
        }
        OutlinedTextField(
            value = additional,
            onValueChange = { additional = it.take(2_000) },
            label = { Text(stringResource(R.string.idea_additional)) },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onConfirm(offerId, checked.toSet(), additional) },
            enabled = checked.isNotEmpty() || additional.isNotBlank(),
            modifier = Modifier.align(Alignment.End).padding(top = 5.dp),
        ) { Text(stringResource(R.string.idea_confirm)) }
    }
}
