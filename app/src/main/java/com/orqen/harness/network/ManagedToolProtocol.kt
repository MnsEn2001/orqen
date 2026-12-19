package com.orqen.harness.network

import com.orqen.harness.model.ProviderProtocol
import org.json.JSONArray
import org.json.JSONObject

/** Wire adapters only. All proposed actions still go through Orqen's managed tool approval loop. */
internal object ManagedToolProtocol {
    const val REPLAY = "_orqen_tool_replay"

    fun request(
        protocol: ProviderProtocol, model: String, messages: JSONArray, tools: JSONArray, nativeCompact: Boolean = false,
    ): JSONObject {
        val body = JSONObject().put("model", model)
        when (protocol) {
            ProviderProtocol.ANTHROPIC, ProviderProtocol.ANTHROPIC_GATEWAY -> {
                val input = JSONArray()
                val system = mutableListOf<String>()
                var results = JSONArray()
                fun flushResults() {
                    if (results.length() == 0) return
                    input.put(JSONObject().put("role", "user").put("content", results))
                    results = JSONArray()
                }
                messages.objects().forEach { msg ->
                    val role = msg.getString("role")
                    if (role != "tool") flushResults()
                    when (role) {
                        "system" -> system += msg.getString("content")
                        "user" -> input.put(JSONObject().put("role", role).put("content", msg.getString("content")))
                        "assistant" -> input.put(JSONObject().put("role", role)
                            .put("content", requireNotNull(msg.optJSONArray(REPLAY)) { "The provider did not return a resumable tool turn." }))
                        "tool" -> results.put(JSONObject().put("type", "tool_result")
                            .put("tool_use_id", msg.getString("tool_call_id")).put("content", msg.getString("content")))
                        else -> error("Unsupported managed message type.")
                    }
                }
                flushResults()
                body.put("system", system.joinToString("\n\n")).put("messages", input).put("max_tokens", 4096)
                body.put("tools", JSONArray(tools.objects().map { outer ->
                    val def = outer.getJSONObject("function")
                    JSONObject().put("name", def.getString("name")).put("description", def.optString("description"))
                        .put("input_schema", def.getJSONObject("parameters"))
                }.toList()))
            }
            ProviderProtocol.OPENAI_RESPONSES -> {
                val input = JSONArray()
                val system = mutableListOf<String>()
                messages.objects().forEach { msg ->
                    when (val role = msg.getString("role")) {
                        "system" -> system += msg.getString("content")
                        "user" -> input.put(JSONObject().put("role", role).put("content", msg.getString("content")))
                        "assistant" -> requireNotNull(msg.optJSONArray(REPLAY)) { "The provider did not return resumable output items." }
                            .objects().forEach(input::put)
                        "tool" -> input.put(JSONObject().put("type", "function_call_output")
                            .put("call_id", msg.getString("tool_call_id")).put("output", msg.getString("content")))
                        else -> error("Unsupported managed message type.")
                    }
                }
                var compactFrom = 0
                if (nativeCompact) {
                    for (i in 0 until input.length()) {
                        val item = input.getJSONObject(i)
                        if (item.optString("type") == "compaction" && item.optString("encrypted_content").isNotBlank()) {
                            val outputsAfter = (i + 1 until input.length()).map { input.getJSONObject(it) }
                                .filter { it.optString("type") == "function_call_output" }
                                .mapTo(hashSetOf()) { it.optString("call_id") }
                            val hasOutstanding = (0 until i).any { prior ->
                                val problem = input.getJSONObject(prior)
                                problem.optString("type") == "function_call" && problem.optString("call_id") in outputsAfter
                            }
                            if (!hasOutstanding) compactFrom = i
                        }
                    }
                }
                val currentInput = if (compactFrom == 0) input else JSONArray().also { replay ->
                    for (i in compactFrom until input.length()) replay.put(input.get(i))
                }
                body.put("instructions", system.joinToString("\n\n")).put("input", currentInput)
                    .put("store", false).put("include", JSONArray(listOf("reasoning.encrypted_content")))
                    .put("max_output_tokens", 4096)
                body.put("tools", JSONArray(tools.objects().map { outer ->
                    val def = outer.getJSONObject("function")
                    JSONObject().put("type", "function").put("name", def.getString("name"))
                        .put("description", def.optString("description"))
                        .put("parameters", def.getJSONObject("parameters")).put("strict", false)
                }.toList()))
            }
            ProviderProtocol.OPENAI_CHAT -> {
                val wire = JSONArray()
                messages.objects().forEach { msg ->
                    if (msg.optString("role") == "tool" && msg.has("_orqen_successful_read")) {
                        wire.put(JSONObject().put("role", "tool").put("tool_call_id", msg.getString("tool_call_id"))
                            .put("content", msg.getString("content")))
                    } else if (msg.has(com.orqen.harness.intelligence.ManagedCompletedHistory.NOTE)) {
                        wire.put(JSONObject().put("role", "user").put("content", msg.getString("content")))
                    } else wire.put(msg)
                }
                body.put("messages", wire).put("tools", tools)
            }
            else -> error("This account protocol cannot propose managed tool calls.")
        }
        return body
    }

    fun hitOutputLimit(protocol: ProviderProtocol, raw: JSONObject): Boolean = when (protocol) {
        ProviderProtocol.OPENAI_CHAT, ProviderProtocol.OPENROUTER ->
            raw.optJSONArray("choices")?.optJSONObject(0)?.optString("finish_reason") == "length"
        ProviderProtocol.OPENAI_RESPONSES ->
            raw.optString("status") == "incomplete" && raw.optJSONObject("incomplete_details")?.optString("reason") == "max_output_tokens"
        else -> raw.optString("stop_reason") == "max_tokens"
    }

    fun response(protocol: ProviderProtocol, raw: JSONObject): JSONObject {
        if (hitOutputLimit(protocol, raw)) return JSONObject().put("_orqen_output_limited", true)
        if (protocol == ProviderProtocol.OPENAI_CHAT) return raw
        val responses = protocol == ProviderProtocol.OPENAI_RESPONSES
        val replay = if (responses) raw.getJSONArray("output") else raw.getJSONArray("content")
        val text = mutableListOf<String>()
        val toolCalls = JSONArray()
        replay.objects().forEach { item ->
            val type = item.optString("type")
            if (responses && type == "message") {
                item.optJSONArray("content")?.objects()?.forEach { part ->
                    if (part.optString("type") == "output_text") text += part.getString("text")
                    else if (part.optString("type") == "refusal") text += part.getString("refusal")
                }
            } else if (!responses && type == "text") text += item.getString("text")
            else if ((responses && type == "function_call") || (!responses && type == "tool_use")) {
                if (responses) require(item.optString("status", "completed") == "completed") { "The tool request was incomplete." }
                val id = item.getString(if (responses) "call_id" else "id")
                val args = if (responses) item.getString("arguments") else item.getJSONObject("input").toString()
                toolCalls.put(JSONObject().put("id", id).put("type", "function")
                    .put("function", JSONObject().put("name", item.getString("name")).put("arguments", args)))
            }
        }
        val message = JSONObject().put("role", "assistant")
            .put("content", text.joinToString("\n").ifBlank { null } ?: JSONObject.NULL)
            .put(REPLAY, replay)
        if (toolCalls.length() > 0) message.put("tool_calls", toolCalls)
        return JSONObject().put("choices", JSONArray().put(JSONObject().put("message", message)))
    }

    private fun JSONArray.objects(): Sequence<JSONObject> = (0 until length()).asSequence().map { getJSONObject(it) }
}
