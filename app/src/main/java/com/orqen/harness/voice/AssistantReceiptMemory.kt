package com.orqen.harness.voice

import org.json.JSONArray
import org.json.JSONObject

/**
 * Tiny process-local memory of actual admissions. Contains no discussion, tool payload or
 * evidence excerpts; existing read tools remain the source of live status. Never persists
 * across restart or bypasses permissions. Scope and voice access are part of the key.
 */
internal object AssistantReceiptMemory {
    data class Key(val session: String, val owner: VoiceChatOwner, val providerIdentity: String, val access: VoiceAgentAccess)
    private data class Admission(val owner: VoiceChatOwner, val id: String, val state: String, val elapsed: Long)
    private val entries = LinkedHashMap<Key, MutableList<Admission>>(8, .75f, true)
    private const val MAX_SESSIONS = 8
    private const val MAX_ADMISSIONS = 4
    private const val TTL_MS = 30 * 60 * 1000L
    private val idPattern = Regex("[a-zA-Z0-9_-]{1,180}")

    @Synchronized
    fun remember(key: Key, owner: VoiceChatOwner, id: String, state: String, elapsed: Long) {
        if (key.access == VoiceAgentAccess.CONVERSATION ||
            key.owner !in setOf(GLOBAL_CALL, GLOBAL_TEXT) && key.owner != owner ||
            !idPattern.matches(id) || !idPattern.matches(owner.projectId) || !idPattern.matches(owner.chatId) ||
            listOf(id, owner.projectId, owner.chatId).any(::assistantHasSecretText) ||
            state !in setOf("running", "accepted", "queued")) return
        expire(elapsed)
        val list = entries.getOrPut(key) { mutableListOf() }
        list.removeAll { it.owner == owner && it.id == id }
        list += Admission(owner, id, state, elapsed)
        while (list.size > MAX_ADMISSIONS) list.removeAt(0)
        while (entries.size > MAX_SESSIONS) entries.remove(entries.keys.first())
    }

    /** Resume evidence comes only from the local coordinator's structured result. Never
     * store a model assertion or a completed/verification state as another admission. */
    fun rememberResume(key: Key, owner: VoiceChatOwner, result: AssistantResult, elapsed: Long): String? {
        if (key.access == VoiceAgentAccess.CONVERSATION ||
            key.owner !in setOf(GLOBAL_CALL, GLOBAL_TEXT) && key.owner != owner ||
            !idPattern.matches(owner.projectId) || !idPattern.matches(owner.chatId) ||
            listOf(owner.projectId, owner.chatId).any(::assistantHasSecretText)) return null
        val data = result.payload as? JSONObject ?: return null
        val state = when {
            result.status == "queued" && data.optString("state") == "waiting_to_resume" -> "queued"
            result.status == "observed" && data.optString("state") == "running" -> "running"
            result.status == "observed" && data.optString("state") == "accepted" -> "accepted"
            else -> return null
        }
        val id = data.opt("task_id") as? String ?: return null
        if (!idPattern.matches(id) || assistantHasSecretText(id)) return null
        remember(key, owner, id, state, elapsed)
        return state
    }

    @Synchronized
    fun snapshot(key: Key, elapsed: Long): String? {
        expire(elapsed)
        val list = entries[key]?.takeIf { it.isNotEmpty() } ?: return null
        return JSONArray(list.map {
            JSONObject().put("project_id", it.owner.projectId).put("chat_id", it.owner.chatId)
                .put("task_id", it.id).put("admission_at_that_time", it.state)
        }).toString()
    }

    private fun expire(elapsed: Long) {
        entries.values.forEach { list -> list.removeAll { elapsed < it.elapsed || elapsed - it.elapsed >= TTL_MS } }
        entries.entries.removeAll { it.value.isEmpty() }
    }
}
