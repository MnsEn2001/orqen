package com.orqen.harness.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.orqen.harness.R

private fun ProjectAccountFilter.Order.label(): Int = when (this) {
    ProjectAccountFilter.Order.RECENT -> R.string.projects_account_sort_recent
    ProjectAccountFilter.Order.OLDEST -> R.string.projects_account_sort_oldest
    ProjectAccountFilter.Order.NAME -> R.string.projects_account_sort_name
}

@Composable
private fun ProjectAccountFilter.Bucket.label(): String =
    login?.let { "@$it" } ?: stringResource(R.string.projects_account_unassigned)

@Composable
internal fun ProjectAccountFilterHeader(
    accountFilter: ProjectAccountFilter,
    accountKey: String?,
    order: ProjectAccountFilter.Order,
    onAccount: (String?) -> Unit,
    onOrder: (ProjectAccountFilter.Order) -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    val selected = accountFilter.buckets.firstOrNull { it.key == accountKey }
    val all = stringResource(R.string.projects_account_all)
    val countLabel = stringResource(
        R.string.projects_account_filter_count, selected?.label() ?: all, selected?.count ?: accountFilter.allCount,
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.projects_your_projects),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(countLabel, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            IconButton(onClick = { show = true }) {
                Icon(
                    Icons.Default.FilterList,
                    contentDescription = stringResource(R.string.projects_account_filter),
                    tint = if (accountKey != null || order != ProjectAccountFilter.Order.RECENT)
                        MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = show,
                onDismissRequest = { show = false },
                modifier = Modifier.widthIn(min = 216.dp).heightIn(max = 430.dp),
            ) {
                FilterSectionLabel(R.string.projects_account_filter_heading)
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.projects_account_filter_count, all, accountFilter.allCount)) },
                    trailingIcon = { if (selected == null) Icon(Icons.Default.Check, null) },
                    onClick = { show = false; onAccount(null) },
                )
                accountFilter.buckets.forEach { bucket ->
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.projects_account_filter_count, bucket.label(), bucket.count)) },
                        trailingIcon = { if (bucket.key == accountKey) Icon(Icons.Default.Check, null) },
                        onClick = { show = false; onAccount(bucket.key) },
                    )
                }
                HorizontalDivider()
                FilterSectionLabel(R.string.projects_account_sort_heading)
                ProjectAccountFilter.Order.entries.forEach { candidate ->
                    DropdownMenuItem(
                        text = { Text(stringResource(candidate.label())) },
                        trailingIcon = { if (candidate == order) Icon(Icons.Default.Check, null) },
                        onClick = { show = false; onOrder(candidate) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterSectionLabel(res: Int) {
    Text(stringResource(res), Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun ProjectGitHubAccountLabel(login: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val tint = if (login != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        Icon(painterResource(R.drawable.ic_github_mark), null, Modifier.size(12.dp), tint = tint)
        Text(
            login?.let { stringResource(R.string.projects_account_linked, it) }
                ?: stringResource(R.string.projects_account_unassigned),
            color = tint, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
