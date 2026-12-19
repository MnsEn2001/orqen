package com.orqen.harness.data

import android.content.Context
import org.json.JSONObject

/** One optional, private note per completed turn. No extra request to the provider. */
internal object AutomaticMemory {
    internal const val MARKER = "[orqen_memory_v1]"
    private const val PROPERTY = "auto_capture"
    const val MAX_METADATA = 1_200

    fun enabled(context: Context): Boolean =
        context.getSharedPreferences("central-memory-controls", Context.MODE_PRIVATE).getBoolean(PROPERTY, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences("central-memory-controls", Context.MODE_PRIVATE).edit()
            .putBoolean(PROPERTY, enabled).apply()
    }

    val instruction = """
        Private local memory, only after your final visible answer: usually omit. If one durable new lesson matters, analyze the situation, what was actually changed or decided, and the result or what is still unverified. Use your own words in the selected reply language. Never paste user text, chat excerpts, code, logs, secrets, personal or sensitive information, or previous memory. If you cannot distinguish the three fields, omit. Never invent a cause or verification. Append at most one separate final line: $MARKER{"kind":"EXPERIENCE","title":"short topic","situation":"what prompted the work","action":"what was actually done or decided","outcome":"observed result or what remains unknown"} (kind: FIX, PREFERENCE, KNOWLEDGE, DECISION, EXPERIENCE).
    """.trimIndent()

    fun split(raw: String): Pair<String, String?> {
        val start = markerIndex(raw)
        if (start < 0) return raw to null
        return raw.substring(0, start).trimEnd() to raw.substring(start + MARKER.length).take(MAX_METADATA + 1)
    }

    private val markerLine = Regex("(?m)^" + Regex.escape(MARKER))

    internal fun markerIndex(text: String): Int = markerLine.find(text)?.range?.first ?: -1

    // Extra defense beyond the regular memory sanitizer: automatically chosen notes don't retain
    // common identifiable data or sensitive personal topics, even when a model tries to emit them.
    private val sensitive = Regex(
        """(?i)(?:[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}|(?:\d[- ().]*){10,}|medical diagnosis|credit card|passport number|bank account|เลขบัตร|เลขบัญชี|รหัสผ่าน|ข้อมูลสุขภาพ|เบอร์โทร)""",
    )

    fun note(payload: String?, projectId: String, latestUserText: String = ""): MemoryNote? {
        val body = payload?.trim().orEmpty()
        if (body.length !in 2..MAX_METADATA || '\n' in body || !body.startsWith('{') || !body.endsWith('}')) return null
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        if (json.keys().asSequence().toSet() != setOf("kind", "title", "situation", "action", "outcome")) return null
        val kind = MemoryKind.entries.firstOrNull { it.name == json.optString("kind") && it in allowed } ?: return null
        val title = json.opt("title") as? String ?: return null
        val fields = listOf("situation", "action", "outcome").map { json.opt(it) as? String ?: return null }
        val normalized = fields.map(CentralMemoryPolicy::normalize)
        val user = CentralMemoryPolicy.normalize(latestUserText.take(4_000))
        if (title.length !in 4..96 || fields.any { it.length !in 12..210 } || normalized.distinct().size != fields.size ||
            normalized.drop(1).any { it.length >= 24 && it in user } ||
            (fields + title).any { sensitive.containsMatchIn(it) || '`' in it || "://" in it || MARKER in it }) return null
        // Model proposals are always claims, never verification, and start private.
        val analysis = MemoryAnalysis(fields[0], fields[1], fields[2])
        return CentralMemoryPolicy.clean(MemoryNote(
            kind = kind, title = title, details = analysis.summary(), scope = CentralMemoryPolicy.hash(projectId),
            origin = MemoryOrigin.AI, allowAi = false, analysis = analysis,
        ))
    }

    private val allowed = setOf(MemoryKind.FIX, MemoryKind.PREFERENCE, MemoryKind.KNOWLEDGE, MemoryKind.DECISION, MemoryKind.EXPERIENCE)
}

/** Hide the optional trailing metadata even if the provider splits its marker between packets. */
internal class AutomaticMemoryStream {
    private var pending = ""
    private var payload: String? = null
    private var lineStart = true

    fun push(text: String): String {
        payload?.let { extra ->
            payload = (extra + text.take(AutomaticMemory.MAX_METADATA + 1)).take(AutomaticMemory.MAX_METADATA + 1)
            return ""
        }
        val merged = pending + text
        val withBoundary = if (lineStart) merged else "x$merged"
        val marker = AutomaticMemory.markerIndex(withBoundary).let { if (it >= 0 && !lineStart) it - 1 else it }
        if (marker >= 0) {
            payload = merged.substring(marker + AutomaticMemory.MARKER.length).take(AutomaticMemory.MAX_METADATA + 1)
            pending = ""
            return merged.take(marker)
        }
        val finalLineStart = merged.lastIndexOf('\n') + 1
        val tail = merged.substring(finalLineStart)
        if ((finalLineStart > 0 || lineStart) && tail.isNotEmpty() && AutomaticMemory.MARKER.startsWith(tail)) {
            pending = tail
            lineStart = true
            return merged.take(finalLineStart)
        }
        pending = ""
        if (merged.isNotEmpty()) lineStart = merged.last() == '\n'
        return merged
    }

    fun finish(): Pair<String, String?> = (pending to payload).also { reset() }
    fun reset() { pending = ""; payload = null; lineStart = true }
}
