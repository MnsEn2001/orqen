package com.orqen.harness.runtime

internal object RuntimeNoticeClock {
    fun chronometerBase(nowWallMillis: Long, nowElapsedMillis: Long, startedWallMillis: Long): Long =
        nowElapsedMillis - (nowWallMillis - startedWallMillis).coerceAtLeast(0L)

    /** Plain text for SystemUI surfaces that do not display a Chronometer. */
    fun compactElapsed(elapsedMillis: Long): String {
        val seconds = elapsedMillis.coerceAtLeast(0L) / 1000L
        val hours = seconds / 3600L
        val minutes = seconds / 60L % 60L
        val secs = (seconds % 60L).toString().padStart(2, '0')
        return when {
            hours == 0L -> "$minutes:$secs"
            hours <= 9L -> "$hours:${minutes.toString().padStart(2, '0')}:$secs"
            hours < 1000L -> "${hours}h${minutes}m"
            else -> "999h+"
        }
    }

    /** Keep the clock leading; SystemUI can truncate the rest or hide the text on narrow chips. */
    fun compactChipLabel(time: String, status: String, showStatus: Boolean, approvalLabel: String? = null): String {
        approvalLabel?.let { return it }
        return if (showStatus && status.isNotBlank()) "$time $status" else time
    }

    fun untilNextSecond(elapsedMillis: Long): Long = 1000L - elapsedMillis.coerceAtLeast(0L) % 1000L
}
