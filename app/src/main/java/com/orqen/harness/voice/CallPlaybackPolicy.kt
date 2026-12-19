package com.orqen.harness.voice

/** Both call types require recognized speech on speaker; amplitude alone may be TTS echo. */
internal fun allowAutomaticBargeIn(output: CallAudioOutput) = output != CallAudioOutput.SPEAKER

/** Keep the complete sanitized answer, sending bounded chunks to Android TTS. */
internal fun callPlaybackChunks(text: String, maxChars: Int): List<String> {
    require(maxChars >= 32)
    val source = text.trim()
    if (source.isEmpty()) return emptyList()
    return buildList {
        var start = 0
        while (source.length - start > maxChars) {
            val limit = start + maxChars
            val preferred = (limit - 1 downTo start + maxChars / 2).firstOrNull {
                source[it] in ".!?。！？" && (source.getOrNull(it + 1)?.isWhitespace() != false ||
                    source[it] in "。！？")
            } ?: (limit - 1 downTo start + maxChars / 2).firstOrNull { source[it].isWhitespace() }
            // Do not split a UTF-16 surrogate pair.
            val end = preferred?.plus(1) ?: if (source[limit].isLowSurrogate()) limit - 1 else limit
            add(source.substring(start, end).trim())
            start = end
            while (start < source.length && source[start].isWhitespace()) start++
        }
        if (start < source.length) add(source.substring(start))
    }
}

/** A watchdog for missing callbacks, not a limit on the whole answer.
 * Allow a conservative lower bound of 7 chars/s at normal speed plus startup. */
internal fun callChunkWatchdogMillis(characters: Int, speechRate: Float): Long {
    val rate = speechRate.takeIf { it.isFinite() && it in 0.6f..1.5f } ?: 1f
    return (20_000L + (characters.coerceIn(0, 1_100) * 1_000 / (7 * rate)).toLong())
        .coerceIn(45_000L, 290_000L)
}
