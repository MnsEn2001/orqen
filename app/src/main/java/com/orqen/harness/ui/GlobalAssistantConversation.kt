package com.orqen.harness.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.orqen.harness.R
import com.orqen.harness.voice.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.Locale

/** The root tabs are views of one typed conversation, not independent agent sessions.
 * ViewModel scope owns an admitted turn, so changing tabs never cancels or duplicates it.
 * The existing global history, provider routing, tool reviews and attachment scope are unchanged.
 */
internal class GlobalAssistantConversation(
    context: Context,
    private val scope: CoroutineScope,
    host: () -> VoiceProjectRoute,
    private val execute: suspend (String, Boolean) -> Unit = { text, thai ->
        executeGlobalTypedTurn(context.applicationContext, host(), text, thai)
    },
) {
    private val app = context.applicationContext
    private val mutable = MutableStateFlow(GlobalAssistantDraft(file = GlobalDocumentAccess.selected))
    val state = mutable.asStateFlow()
    // Home and the transcript only need admission state, not every draft keystroke.
    val busy = state.map { it.busy }.distinctUntilChanged()

    private var turn: Job? = null
    private var attachmentRevision = 0L

    fun edit(text: String) = mutable.update { it.copy(text = text.take(3500)) }

    fun attach(uri: Uri) {
        if (mutable.value.busy) return
        val revision = ++attachmentRevision
        scope.launch {
            val loaded = readGrantedAssistantText(app, uri)
            if (revision != attachmentRevision || mutable.value.busy) return@launch
            if (loaded != null) {
                GlobalDocumentAccess.selected = loaded
                mutable.update { it.copy(file = loaded) }
            }
        }
    }

    fun removeAttachment() {
        if (mutable.value.busy) return
        attachmentRevision++
        GlobalDocumentAccess.selected = null
        mutable.update { it.copy(file = null) }
    }

    /** Called on the UI dispatcher. Admission precedes asynchronous history and provider work. */
    fun send(thai: Boolean = Locale.getDefault().language == "th"): Boolean {
        val state = mutable.value
        val text = state.text.trim()
        if (state.busy || text.isBlank() || !scope.isActive) return false
        attachmentRevision++
        mutable.value = state.copy(text = "", busy = true)
        AssistantTypedTurns.running = true
        val saved = VoiceCallStart(TURN_ID, GLOBAL_TEXT, if (thai) "th-TH" else "en-US")
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                execute(text, thai)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                VoiceCallHistory.record(app, saved, false, app.getString(R.string.call_provider_failed))
            }
        }
        turn = job
        job.invokeOnCompletion {
            if (turn === job) {
                turn = null
                AssistantTypedTurns.running = false
                mutable.update { it.copy(busy = false) }
            }
        }
        job.start()
        return true
    }

    fun stop() { turn?.cancel() }

    companion object { const val TURN_ID = "typed" }
}

internal data class GlobalAssistantDraft(
    val text: String = "",
    val busy: Boolean = false,
    val file: GrantedAssistantText? = null,
)

/** Resolve the current target before the disk suspension so a later Settings visit cannot
 * silently swap the selected provider for this already-admitted request. */
private suspend fun executeGlobalTypedTurn(app: Context, route: VoiceProjectRoute, text: String, thai: Boolean) {
    val saved = VoiceCallStart(GlobalAssistantConversation.TURN_ID, GLOBAL_TEXT, if (thai) "th-TH" else "en-US")
    val local = globalAssistantLocalReply(app, GLOBAL_TEXT, route, text, thai)
    val target = if (local == null) route.target(GLOBAL_TEXT, text) else null
    val history = VoiceCallHistory.read(app, GLOBAL_TEXT).firstOrNull()?.lines.orEmpty().takeLast(36)
    VoiceCallHistory.record(app, saved, true, text)
    val job = currentCoroutineContext()[Job]
    val reply = local ?: target?.let {
        runAssistantTurn(app, saved, it, route, history, text, stillCurrent = { job?.isActive != false })
    } ?: app.getString(R.string.call_provider_failed)
    VoiceCallHistory.record(app, saved, false, reply)
}

private suspend fun readGrantedAssistantText(context: Context, uri: Uri): GrantedAssistantText? = withContext(Dispatchers.IO) {
    runCatching {
        require(uri.scheme == "content")
        val resolver = context.contentResolver
        val type = resolver.getType(uri).orEmpty()
        require(type.startsWith("text/") || type == "application/json")
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.take(120).orEmpty().ifBlank { "Document" }
        val chars = CharArray(65_536)
        val copy = resolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
            var size = 0
            while (size < chars.size) {
                val n = reader.read(chars, size, chars.size - size)
                if (n <= 0) break
                size += n
            }
            String(chars, 0, size)
        } ?: return@runCatching null
        GrantedAssistantText(name, copy.lineSequence().take(3000).toList())
    }.getOrNull()
}
