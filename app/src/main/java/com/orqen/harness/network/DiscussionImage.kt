package com.orqen.harness.network

import com.orqen.harness.model.ProviderProtocol
import org.json.JSONArray
import org.json.JSONObject

/** Called only for a user-referenced image. No image content is cached in chat history. */
internal fun appendDiscussionImage(body: JSONObject, protocol: ProviderProtocol, prompt: String, jpegDataUrl: String) {
    val parts = JSONArray()
    when (protocol) {
        ProviderProtocol.OPENAI_RESPONSES -> {
            parts.put(JSONObject().put("type", "input_text").put("text", prompt))
                .put(JSONObject().put("type", "input_image").put("image_url", jpegDataUrl))
            body.put("input", JSONArray().put(JSONObject().put("role", "user").put("content", parts)))
        }
        ProviderProtocol.OPENAI_CHAT, ProviderProtocol.OPENROUTER -> {
            parts.put(JSONObject().put("type", "text").put("text", prompt))
                .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", jpegDataUrl)))
            val messages = body.getJSONArray("messages")
            messages.getJSONObject(messages.length() - 1).put("content", parts)
        }
        else -> {
            parts.put(JSONObject().put("type", "text").put("text", prompt))
                .put(JSONObject().put("type", "image").put("source", JSONObject().put("type", "base64")
                    .put("media_type", "image/jpeg").put("data", jpegDataUrl.substringAfter(','))))
            body.getJSONArray("messages").getJSONObject(0).put("content", parts)
        }
    }
}
