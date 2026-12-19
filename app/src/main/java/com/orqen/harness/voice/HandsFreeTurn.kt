package com.orqen.harness.voice

import kotlin.math.sqrt

/** Addressing is a routing guard, not speaker verification. Never send room speech from standby. */
internal data class CallAddress(val words: String, val addressed: Boolean)
private val address = Regex("""^(?:hey\s+)?(?:orqen(?:\s+harness)?(?=$|[\s,:.!?？…])|all\s+can(?=$|[\s,:.!?？…])|ออร์เคน|ออร์เกน|ออเคน|ออเกน|ออคิวเอน|ออเค็น|โอเคน|ออแคนน่ะ|ออลแคน|ออล แคน|ออแคน|ออร์แคน|ออแค่น)[\s,:.!?？…]*""", RegexOption.IGNORE_CASE)
internal fun callAddress(raw: String): CallAddress {
    val text = raw.trim()
    val prefix = address.find(text) ?: return CallAddress(text, false)
    return CallAddress(text.substring(prefix.range.last + 1).trim(), true)
}

/** Generic/custom wake phrases must match the entire phrase and never forward commands. */
internal fun standbyCallAddress(raw: String, custom: Collection<String> = emptyList()): CallAddress? {
    val text = raw.trim()
    if (CallWakePhrases.matches(text, custom)) return CallAddress("", true)
    // Preserve the deliberate legacy Orqen-addressed request path, not a prefix match on greetings.
    val prefix = address.find(text) ?: return null
    val next = text.getOrNull(prefix.range.last + 1)
    val last = prefix.value.lastOrNull()
    if (next != null && last != null && last !in " ,:.!?？…" && !last.isWhitespace()) return null
    return CallAddress(text.substring(prefix.range.last + 1).trim(), true)
}

internal class StandbyCallWindow {
    private var deadline = 0L
    private var attempts = 0
    private var engineRecoveryUsed = false

    fun start(now: Long) {
        deadline = now + MAX_MILLIS
        attempts = 0
        engineRecoveryUsed = false
    }

    fun clear() { deadline = 0L; attempts = 0; engineRecoveryUsed = false }

    /** Recovery shares the same deadline and may only happen once per wake window. */
    fun tryRecoverEngine(now: Long): Boolean {
        if (engineRecoveryUsed || !canRetry(now)) return false
        engineRecoveryUsed = true
        return true
    }

    fun remaining(now: Long) = (deadline - now).coerceAtLeast(0L)
    fun canRetry(now: Long) = remaining(now) > 0 && attempts < MAX_ATTEMPTS

    fun open(now: Long): Boolean {
        if (!canRetry(now)) return false
        attempts++
        return true
    }

    companion object {
        const val MAX_MILLIS = 90_000L
        const val MAX_ATTEMPTS = 8
        const val RETRY_DELAY_MILLIS = 1_500L
    }
}

internal enum class SpokenCallControl { NONE, END, STANDBY, WAKE, INTERRUPT, MUTE }
internal fun callControl(text: String): SpokenCallControl = when (text.trim().lowercase().trimEnd('.', '!', ' ')) {
    "วางสาย", "วางสายครับ", "วางสายค่ะ", "จบสาย", "hang up", "end call" -> SpokenCallControl.END
    "พักสาย", "พักก่อน", "รอฉันก่อน", "pause call", "stand by" -> SpokenCallControl.STANDBY
    "คุยต่อ", "พูดต่อ", "กลับมาคุย", "resume call" -> SpokenCallControl.WAKE
    "หยุดพูด", "ขอแทรก", "ขอพูดแทรก", "หยุดก่อน", "เดี๋ยวก่อน", "เดี๋ยวก่อนครับ", "เดี๋ยวก่อนค่ะ", "stop speaking", "let me speak", "wait a second" -> SpokenCallControl.INTERRUPT
    "ปิดไมค์", "ปิดไมโครโฟน", "mute microphone", "mute mic" -> SpokenCallControl.MUTE
    else -> SpokenCallControl.NONE
}

internal class BargeInThreshold {
    private var noise = 160.0
    private var above = 0
    private var windows = 0

    fun window(samples: ShortArray, count: Int): Boolean {
        if (count <= 0 || count > samples.size) return false
        var sum = 0.0
        for (i in 0 until count) { val v = samples[i].toDouble(); sum += v * v }
        val rms = sqrt(sum / count)
        // 8 x 20 ms warm-up: avoid the start of speaker playback and AGC gain settling.
        if (++windows <= 8) { noise = .85 * noise + .15 * rms.coerceIn(70.0, 700.0); return false }
        val speechLike = rms > maxOf(900.0, noise * 3.0)
        if (!speechLike) {
            above = 0
            noise = .98 * noise + .02 * rms.coerceIn(70.0, 650.0)
        } else above++
        // Signal detection only stops playback. It never transcribes or executes a command.
        return above >= 9
    }
}

internal class SegmentedSpeech(private val limit: Int = 8_000) {
    private var joined = ""
    fun add(finalSegment: String) {
        val text = finalSegment.trim()
        if (text.isEmpty() || joined == text || joined.endsWith(" $text")) return
        joined = when {
            joined.isEmpty() -> text
            text.startsWith(joined) -> text
            else -> "$joined $text"
        }.take(limit)
    }
    fun result() = joined
}
