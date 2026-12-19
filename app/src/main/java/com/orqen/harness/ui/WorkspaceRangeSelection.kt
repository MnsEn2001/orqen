package com.orqen.harness.ui

import com.orqen.harness.runtime.WorkspaceTransfer

/** Only ranges between rows in the current visible tree; selecting a folder covers its subtree. */
internal class WorkspaceRangeSelection(ordered: List<String>, private val initial: Set<String>) {
    private val rows = ordered.filter(WorkspaceTransfer::allowed)
    private val indices = rows.withIndex().associate { it.value to it.index }

    fun selectable(path: String): Boolean = path in indices
    fun allShown(): Set<String> = WorkspaceTransfer.topLevel(initial + rows)

    fun range(first: String, last: String): Set<String>? {
        val a = indices[first] ?: return null
        val b = indices[last] ?: return null
        return WorkspaceTransfer.topLevel(initial + rows.subList(minOf(a, b), maxOf(a, b) + 1))
    }
}
