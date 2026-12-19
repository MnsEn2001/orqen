package com.orqen.harness.voice

/** An acoustic hit opens only local recognition. It never interrupts or forwards speech alone. */
internal class SpeakerBargeEvidence(reply: String) {
    private var echo = normalizedBargeText(reply)
    private var previousNovel = ""
    var confirmed = ""
        private set

    fun updatePlayback(text: String) { echo = normalizedBargeText(text) }

    fun inspect(raw: String, final: Boolean): String? {
        val words = raw.trim().take(8_000)
        val candidate = normalizedBargeText(words).take(360)
        // Thai has no required spaces. Compare normalized letters rather than word counts.
        val knownControl = callControl(callAddress(words).words) != SpokenCallControl.NONE
        val overlap = if (candidate.length >= 3 && echo.length >= 3)
            candidate.windowed(3).let { groups -> groups.count { echo.contains(it) }.toDouble() / groups.size }
        else 0.0
        if (candidate.isEmpty() || candidate.length < 4 && !knownControl ||
            echo.contains(candidate) || candidate.length >= 6 && overlap >= .8) {
            if (confirmed.isEmpty()) previousNovel = ""
            return null
        }
        val stable = previousNovel.isNotEmpty() &&
            (candidate.startsWith(previousNovel) || previousNovel.startsWith(candidate))
        previousNovel = candidate
        // A long, strongly novel partial can stop playback without waiting for a
        // second callback. It is NOT a final request and is never submitted by itself.
        val clearlyNew = candidate.length >= 14 && overlap <= .22
        if (!final && !knownControl && !stable && !clearlyNew) return null
        if (final) confirmed = words
        return words
    }
}

private fun normalizedBargeText(value: String) = value.lowercase().filter(Char::isLetterOrDigit)

internal class SpeakerSpeechWindow {
    private var warm = 0
    private var noise = 105.0
    private var recent = 0

    fun sample(frame: ShortArray): Boolean {
        if (frame.isEmpty()) return false
        val rms = kotlin.math.sqrt(frame.sumOf { it.toDouble() * it } / frame.size)
        if (warm++ < 4) {
            noise = .9 * noise + .1 * rms.coerceIn(45.0, 420.0)
            return false
        }
        val speech = rms > maxOf(175.0, noise * 1.9 + 18.0)
        recent = ((recent shl 1) or if (speech) 1 else 0) and 31
        if (!speech) noise = .96 * noise + .04 * rms.coerceIn(45.0, 600.0)
        // About 60 ms of voice in 100 ms; intervening unvoiced sounds do not reset it.
        return speech && recent.countOneBits() >= 3
    }

    fun resetCandidate() { recent = 0 }
}

internal class SpeakerBargeAttemptBudget {
    private val started = ArrayDeque<Long>()
    private var next = 0L

    fun available(now: Long): Boolean {
        while (started.firstOrNull()?.let { now - it >= 30_000L } == true) started.removeFirst()
        return now >= next && started.size < 8
    }

    fun started(now: Long) { started.addLast(now) }
    fun finished(now: Long) { next = now + 650L }
}
