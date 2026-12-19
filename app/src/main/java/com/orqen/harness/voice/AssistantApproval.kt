package com.orqen.harness.voice

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

internal data class AssistantReview(val id: String, val owner: VoiceChatOwner, val turn: String,
    val title: String, val details: String)

/** One foreground review. Old approvals cannot accept another turn, session, or project. */
internal object AssistantApproval {
    private val pending = MutableStateFlow<AssistantReview?>(null)
    val state = pending.asStateFlow()
    private var completion: CompletableDeferred<Boolean>? = null

    suspend fun review(owner: VoiceChatOwner, turn: String, title: String, details: String): Boolean {
        if (pending.value != null) return false
        val item = AssistantReview(UUID.randomUUID().toString(), owner, turn, title, assistantSafeText(details).take(5000))
        val result = CompletableDeferred<Boolean>()
        completion = result
        pending.value = item
        try { return withTimeoutOrNull(22_000) { result.await() } == true }
        finally {
            if (pending.value == item) {
                completion = null
                pending.value = null
            }
        }
    }

    fun decide(id: String, allow: Boolean) {
        if (pending.value?.id == id) completion?.complete(allow)
    }
}
