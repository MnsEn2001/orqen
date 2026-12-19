package com.orqen.harness.network

import com.orqen.harness.model.ProviderProtocol
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DiscussionImageTest {
    @Test fun onlyUserContentIsChangedForImagePost() {
        val schema = JSONObject().put("messages", JSONArray().put(JSONObject().put("role", "system").put("content", "s"))
            .put(JSONObject().put("role", "user").put("content", "request")))
        appendDiscussionImage(schema, ProviderProtocol.OPENAI_CHAT, "request", "data:image/jpeg;base64,YQ==")
        val messages = schema.getJSONArray("messages")
        assertEquals("s", messages.getJSONObject(0).getString("content"))
        val user = messages.getJSONObject(1).getJSONArray("content")
        assertEquals("request", user.getJSONObject(0).getString("text"))
        assertEquals("data:image/jpeg;base64,YQ==", user.getJSONObject(1).getJSONObject("image_url").getString("url"))
    }
    @Test fun responsesUsesTypedUserInput() {
        val schema = JSONObject().put("instructions", "unchanged")
        appendDiscussionImage(schema, ProviderProtocol.OPENAI_RESPONSES, "request", "data:image/jpeg;base64,YQ==")
        val parts = schema.getJSONArray("input").getJSONObject(0).getJSONArray("content")
        assertEquals("input_text", parts.getJSONObject(0).getString("type"))
        assertEquals("input_image", parts.getJSONObject(1).getString("type"))
        assertEquals("unchanged", schema.getString("instructions"))
    }
    @Test fun anthropicUsesBase64WithoutDataUrlPrefix() {
        val schema = JSONObject().put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "request")))
        val protocol = ProviderProtocol.entries.first { it.name.contains("ANTHROPIC") }
        appendDiscussionImage(schema, protocol, "request", "data:image/jpeg;base64,YQ==")
        val source = schema.getJSONArray("messages").getJSONObject(0).getJSONArray("content").getJSONObject(1)
            .getJSONObject("source")
        assertEquals("YQ==", source.getString("data"))
        assertEquals("image/jpeg", source.getString("media_type"))
    }
}
