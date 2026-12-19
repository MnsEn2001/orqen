package com.orqen.harness.ui

/** Presentation only. A committed answer's text is never sliced or copied into a second message. */
internal object ChatAnswerReveal {
    const val STEP_MILLIS = 34L
    const val MAX_MILLIS = 620L

    /** Reveal only a new tail after an existing anchor, never preloaded history or a live answer. */
    fun shouldStart(
        previousIds: List<String>?,
        currentIds: List<String>,
        candidateId: String?,
        previousLiveId: String?,
        enabled: Boolean,
    ): Boolean {
        if (!enabled || candidateId == null || candidateId == previousLiveId || previousIds.isNullOrEmpty()) return false
        if (previousIds.size >= currentIds.size || currentIds.indexOf(candidateId) < previousIds.size) return false
        return previousIds.indices.all { previousIds[it] == currentIds[it] }
    }

    /** At the cap everything is drawn together, so huge answers never dribble out for seconds. */
    fun visibleLines(elapsedMillis: Long): Int =
        if (elapsedMillis >= MAX_MILLIS) Int.MAX_VALUE else (elapsedMillis.coerceAtLeast(0L) / STEP_MILLIS).toInt() + 1
}
