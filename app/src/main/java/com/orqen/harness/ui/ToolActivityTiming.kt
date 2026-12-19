package com.orqen.harness.ui

import com.orqen.harness.model.ActivityItem

/** Bridges without a call ID cannot distinguish overlapping calls of the same name. */
internal fun matchingToolActivity(items: List<ActivityItem>, sessionId: String, toolName: String): Int {
    var match = -1
    for ((index, item) in items.withIndex()) {
        if (item.toolSessionId != sessionId || item.toolStartedElapsedMillis == null ||
            item.title != "Running $toolName") continue
        if (match >= 0) return -1
        match = index
    }
    return match
}

internal fun elapsedToolMillis(start: Long?, finish: Long?): Long? =
    if (start != null && finish != null && start >= 0L && finish >= start) finish - start else null
