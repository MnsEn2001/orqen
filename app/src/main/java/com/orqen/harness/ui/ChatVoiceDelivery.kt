package com.orqen.harness.ui

/** Only a final result from the active foreground utterance can enter the composer. */
internal class VoiceCaptureGate {
    private var generation = 0L
    var active: Long? = null
        private set

    fun begin(): Long = (++generation).also { active = it }
    fun cancel() { active = null }
    fun finish(ticket: Long): Boolean {
        if (active != ticket) return false
        cancel()
        return true
    }
}

internal data class VoiceComposerResult(val text: String, val sendNow: Boolean)

internal fun prepareVoiceComposerResult(
    transcript: String, draft: String, autoSend: Boolean, hasPendingRequest: Boolean,
): VoiceComposerResult? {
    val words = transcript.trim()
    if (words.isEmpty() || words.length > 8_000 || words == "/") return null
    return if (draft.isBlank() && !hasPendingRequest && autoSend) VoiceComposerResult(words, sendNow = true)
    else VoiceComposerResult(listOf(draft.trimEnd(), words).filter(String::isNotBlank).joinToString("\n"),
        sendNow = false)
}

internal data class VoiceReplyWatch(val prompt: String, val earlierIds: Set<String>, val locale: String) {
    fun reply(messages: List<com.orqen.harness.model.ChatMessage>): com.orqen.harness.model.ChatMessage? {
        val next = messages.filterNot { it.superseded || it.id in earlierIds }
        if (next.lastOrNull { it.fromUser }?.text?.trim() != prompt.trim()) return null
        val newestUser = next.indexOfLast { it.fromUser }
        if (next.count { it.fromUser } != 1) return null
        return next.drop(newestUser + 1).lastOrNull { it.completedAt != null && it.canSpeakReply() }
    }

    fun supersededByNewRequest(messages: List<com.orqen.harness.model.ChatMessage>): Boolean =
        messages.count { it.fromUser && !it.superseded && it.id !in earlierIds } > 1
}

internal fun com.orqen.harness.model.ChatMessage.canSpeakReply(): Boolean =
    !fromUser && !superseded && workItems.isEmpty() && text.isNotBlank() && !ChatTranscriptExport.isWelcome(this)

internal fun voiceReplyPlainText(raw: String, maxChars: Int = 2400): String {
    if (com.orqen.harness.voice.hasLeakedToolMarkup(raw)) return ""
    val prose = StringBuilder()
    var fence: String? = null
    for (line in raw.lineSequence()) {
        val trim = line.trimStart()
        val marker = listOf("```", "~~~").firstOrNull(trim::startsWith)
        if (marker != null) {
            if (fence == marker) fence = null else if (fence == null) fence = marker
        } else if (fence == null && !line.startsWith("    ") && !line.startsWith('\t')) {
            prose.appendLine(line)
        }
        if (prose.length > 12_000) break
    }
    // The log redactor always truncates to 600 characters. Keep that
    // existing compact mode, but preserve the whole bounded call answer while
    // using the same secret matching before any text reaches the speaker.
    val redacted = if (maxChars <= 2400) com.orqen.harness.runtime.redactSecrets(prose.toString())
        else com.orqen.harness.runtime.redactPersistedText(prose.toString(), 12_000)
    return redacted
        .replace(Regex("""!?\[([^\]\n]{1,200})]\([^)\n]+\)"""), "$1")
        .replace(Regex("""(?i)\b(?:https?://|sandbox:|res://)\S+"""), "")
        .replace(Regex("""(?m)^\s*(?:#{1,6}|>|[-*])\s+"""), "")
        .replace(Regex("""[`*_]"""), "")
        .replace(Regex("""\s+"""), " ")
        .trim().take(maxChars)
}

internal data class ChatVoiceUtterance(val text: String, val locale: String, val id: String = java.util.UUID.randomUUID().toString())
