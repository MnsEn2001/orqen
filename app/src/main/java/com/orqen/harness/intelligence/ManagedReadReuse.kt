package com.orqen.harness.intelligence

import org.json.JSONArray
import org.json.JSONObject

/**
 * Project results remain verbatim in the local transcript. On the wire only an exact,
 * successful repeat of the same source read can point at an earlier full result in
 * this payload. Compaction may remove or excerpt that anchor; in that case a full
 * result is automatically sent instead. This cache is never shared across requests,
 * chats, projects, agents, or providers, and is not verification evidence.
 */
internal object ManagedReadReuse {
    fun project(messages: JSONArray, config: IntelligenceConfig = OrqenIntelligence.config): JSONArray {
        if (!config.enabled || config.level == OutputLevel.FULL || !config.deduplicateIdenticalResults) return messages
        val calls = mutableMapOf<String, String>()
        val first = mutableMapOf<Pair<String, String>, Pair<String, String>>()
        val output = JSONArray()
        var changed = false
        for (i in 0 until messages.length()) {
            val row = messages.optJSONObject(i)
            if (row == null) { output.put(messages.get(i)); continue }
            val batch = row.optJSONArray("tool_calls")
            if (batch != null) for (j in 0 until batch.length()) {
                val call = batch.optJSONObject(j) ?: continue
                val function = call.optJSONObject("function") ?: continue
                if (function.optString("name") != "read_file") continue
                val args = runCatching { JSONObject(function.getString("arguments")) }.getOrNull() ?: continue
                val id = call.optString("id")
                val path = args.optString("path")
                if (path.isNotBlank() && id.isNotBlank())
                    calls[id] = JSONArray(listOf(path, args.optInt("start_line"), args.optInt("end_line"))).toString()
            }
            val id = row.optString("tool_call_id")
            val key = calls.remove(id)
            val digest = row.optString(HASH)
            val value = row.opt("content") as? String
            if (row.optString("role") == "tool" && key != null && digest.isNotBlank() &&
                row.optBoolean("_orqen_successful_read") && value != null &&
                !value.startsWith("[Excerpt only:") && !value.startsWith("[orqen]") &&
                value.length >= config.minBytesToProcess
            ) {
                val anchor = first[key to digest]
                if (anchor != null && anchor.first != id && anchor.second == value) {
                    val stub = "[orqen] Same requested file/range and exact bytes as earlier tool result ${anchor.first} in this request. Use that full result."
                    if (stub.length < value.length) {
                        output.put(JSONObject(row.toString()).put("content", stub))
                        changed = true
                        continue
                    }
                } else if (first.size < 512) first[key to digest] = id to value
            }
            output.put(row)
        }
        return if (changed) output else messages
    }

    const val HASH = "_orqen_read_hash"
}
