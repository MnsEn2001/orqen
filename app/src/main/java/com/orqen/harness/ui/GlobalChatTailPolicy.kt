package com.orqen.harness.ui

// A resize alone cannot change the tail key. Follow live messages only when
// the reader was already at the newest row, never while they browse history.
internal fun shouldFollowGlobalChatTail(
    previousTail: String?,
    newest: String?,
    firstVisibleKey: Any?,
    offsetPx: Int,
    tolerancePx: Int,
    userScrolling: Boolean,
): Boolean =
    newest != null && newest != previousTail && !userScrolling && offsetPx <= tolerancePx &&
        (previousTail == null || firstVisibleKey == previousTail || firstVisibleKey == newest)
