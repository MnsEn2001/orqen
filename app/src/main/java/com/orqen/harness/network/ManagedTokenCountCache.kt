package com.orqen.harness.network

import java.security.MessageDigest

/** Reuse only the exact preflight count within the same managed session. No raw prompt,
 * provider credential, or response is kept. The normal path performs no count calls.
 * Failed counts get a short cooldown so network retries don't hammer the count endpoint. */
internal class ManagedTokenCountCache(
    private val clockMillis: () -> Long = { System.nanoTime() / 1_000_000L },
    private val maxEntries: Int = 64,
) {
    private data class Entry(val inputTokens: Long?, val expiresAt: Long)
    private val entries = LinkedHashMap<String, Entry>(16, 0.75f, true)

    suspend fun count(sessionId: String, endpoint: String, counterPayload: String, network: suspend () -> Long?): Long? {
        if (sessionId.isBlank()) return network()
        val digest = MessageDigest.getInstance("SHA-256").digest(counterPayload.toByteArray(Charsets.UTF_8))
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        val key = "$sessionId\u0000$endpoint\u0000$digest"
        synchronized(entries) {
            val cached = entries[key]
            if (cached != null && clockMillis() < cached.expiresAt) return cached.inputTokens
            entries.remove(key)
        }
        val actual = network()?.takeIf { it >= 0L }
        synchronized(entries) {
            entries[key] = Entry(actual, clockMillis() + if (actual == null) 5_000L else 180_000L)
            while (entries.size > maxEntries.coerceAtLeast(0)) entries.remove(entries.keys.first())
        }
        return actual
    }
}
