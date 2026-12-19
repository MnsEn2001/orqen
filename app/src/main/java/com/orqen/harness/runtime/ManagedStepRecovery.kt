package com.orqen.harness.runtime

import com.orqen.harness.intelligence.ManagedCompletedHistory
import com.orqen.harness.network.ManagedContextLimit
import org.json.JSONArray
import org.json.JSONObject

/** Recovery changes only the model's view, never the task, permissions, or tool ledger. */
internal object ManagedStepRecovery {
    fun request(messages: JSONArray, journal: ManagedWorkJournal?, cutoffs: Int): JSONArray {
        if (cutoffs == 0) return messages
        val next = journal?.continuationHint().orEmpty()
        return JSONArray().apply {
            for (i in 0 until messages.length()) put(messages.get(i))
            put(JSONObject().put("role", "user").put("content",
                "Continue from the last completed tool result. The cut-off reply did not execute. " +
                    "Do not repeat completed operations or scan the project again. Do at most one small action: " +
                    "use a narrow exact edit, create a tiny valid scaffold, or read a specific line range if necessary. " +
                    "Use copy_file for imported JSON. Keep the final summary brief and do not paste source code. " +
                    if (cutoffs >= 2) "Use the smallest useful next action, not a full-file rewrite or a batch.\n$next" else ""))
        }
    }

    fun shrinkAfterCutoff(messages: JSONArray, cutoffs: Int): JSONArray = when (cutoffs) {
        3 -> compact(messages, keepLatest = true)
        4 -> compact(messages, keepLatest = false)
        else -> messages
    }

    suspend fun withContextRetry(
        messages: JSONArray,
        emit: suspend () -> Unit,
        exchange: suspend (JSONArray) -> JSONObject,
    ): JSONObject = try {
        exchange(messages)
    } catch (limit: ManagedContextLimit) {
        // Local preflight rejected the request. Retry at most once without completed history.
        // Never shorten a user instruction or resend a truncated tool proposal.
        val compacted = compact(messages, keepLatest = false)
        if (compacted.toString().length >= messages.toString().length) throw limit
        emit()
        exchange(compacted)
    }

    private fun compact(messages: JSONArray, keepLatest: Boolean): JSONArray {
        val excerpted = ManagedCompletedHistory.boundRecentReads(messages)
        return ManagedCompletedHistory.project(excerpted, keepLatest = keepLatest) {
            // Recovery deliberately drops eligible completed pairs, not just enough for a normal request.
            false
        }.let { if (it.toString().length < messages.toString().length) it else messages }
    }
}
