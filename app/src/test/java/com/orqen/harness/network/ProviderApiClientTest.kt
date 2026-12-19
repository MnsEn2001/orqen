package com.orqen.harness.network

import com.orqen.harness.model.ProviderProtocol
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderApiClientTest {
    @Test
    fun discussionUsageCountsCachedTokensOnlyOnceAndLabelsProviderData() {
        val usage = JSONObject("""{"prompt_tokens":120,"completion_tokens":35,"prompt_tokens_details":{"cached_tokens":40},"completion_tokens_details":{"reasoning_tokens":15}}""")
        val result = ProviderApiClient().discussionUsage(
            ProviderProtocol.OPENAI_CHAT, usage, "test provider", "model", "prompt", "answer", 100L,
        )
        assertEquals(80L, result.inputTokens)
        assertEquals(40L, result.cacheReadTokens)
        assertEquals(120L, result.totalPromptTokens)
        assertEquals(155L, result.totalTokens)
        assertEquals(15L, result.reasoningTokens)
        assertEquals(com.orqen.harness.intelligence.UsageDataSource.PROVIDER_REPORTED, result.dataSource)
    }

    @Test
    fun discussionUsageFallsBackToClearlyLabelledEstimates() {
        val result = ProviderApiClient().discussionUsage(
            ProviderProtocol.OPENAI_RESPONSES, JSONObject(), "test provider", "model", "12345678", "1234", 100L,
        )
        assertEquals(2L, result.inputTokens)
        assertEquals(1L, result.outputTokens)
        assertEquals(com.orqen.harness.intelligence.UsageDataSource.LOCAL_ESTIMATE, result.dataSource)
    }

    @Test
    fun customOpenCodeGoAndConsoleUseSameTierAndNativeDeepSeekRoute() {
        val client = ProviderApiClient()
        for ((base, expected) in mapOf(
            "https://opencode.ai/inference/go" to "https://opencode.ai/inference/go/openai/v1",
            "https://opencode.ai/inference/go/anthropic/v1/messages" to "https://opencode.ai/inference/go/openai/v1",
            "https://opencode.ai/inference/go/openai/v1/chat/completions" to "https://opencode.ai/inference/go/openai/v1",
            "https://opencode.ai/zen/v1" to "https://opencode.ai/inference/openai/v1",
            "https://opencode.ai/inference/anthropic/v1" to "https://opencode.ai/inference/openai/v1",
        )) {
            val model = if (expected.contains("/go/")) "opencode-go/deepseek-v4.1-flash" else "deepseek-v4.1-flash"
            val route = resolveProviderTextRoute(base, ProviderProtocol.ANTHROPIC_GATEWAY, model)
            assertEquals(expected + "/chat/completions", client.messagesEndpoint(route.baseUrl, route.protocol))
            assertEquals(ProviderProtocol.OPENAI_CHAT, route.protocol)
            assertEquals("deepseek-v4.1-flash", route.model)
        }
    }

    @Test
    fun preservesOtherModelsAndDoesNotNormalizeCustomConnectionsOrImpostorHosts() {
        val model = "custom/model-id"
        val protocol = ProviderProtocol.OPENAI_RESPONSES
        for (url in listOf(
            "https://opencode.ai.example.test/inference/go",
            "https://opencode.ai@another.test/inference/go",
            "http://opencode.ai/inference/go",
            "https://opencode.ai:8443/inference/go",
            "https://opencode.ai/inference/go?token=sample",
            "https://opencode.ai/inference/custom/my-connection",
        )) {
            assertEquals(ProviderTextRoute(url, protocol, model), resolveProviderTextRoute(url, protocol, model))
        }
        val route = resolveProviderTextRoute("https://opencode.ai/inference/go/openai/v1/responses",
            ProviderProtocol.ANTHROPIC_GATEWAY, "gpt-example")
        assertEquals(ProviderProtocol.OPENAI_RESPONSES, route.protocol)
        assertEquals("gpt-example", route.model)
    }

    @Test
    fun fullEndpointsAreNotAppendedTwiceAndCustomConsoleCatalogIsCurrent() {
        val client = ProviderApiClient()
        for ((path, protocol) in mapOf(
            "/openai/v1/chat/completions" to ProviderProtocol.OPENAI_CHAT,
            "/openai/v1/responses" to ProviderProtocol.OPENAI_RESPONSES,
            "/anthropic/v1/messages" to ProviderProtocol.ANTHROPIC_GATEWAY,
        )) {
            val endpoint = "http://localhost$path"
            assertEquals(endpoint, client.messagesEndpoint(endpoint, protocol))
        }
        assertEquals(listOf("https://opencode.ai/inference/v1/models"),
            client.modelEndpoints("https://opencode.ai/inference/openai/v1", ProviderProtocol.OPENAI_CHAT))
    }

    @Test
    fun customHeadersAreSentForModelDiscoveryAndValidation() = runBlocking {
        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            val worker = thread(isDaemon = true) {
                repeat(3) {
                    server.accept().use { socket ->
                        socket.soTimeout = 5_000
                        val input = socket.getInputStream().bufferedReader()
                        val firstLine = input.readLine()
                        val headers = generateSequence(input::readLine).takeWhile(String::isNotEmpty).toList()
                        val length = headers.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                            ?.substringAfter(':')?.trim()?.toInt() ?: 0
                        repeat(length) { input.read() }
                        val hasHeader = headers.any { it.equals("X-Tenant: qa-workspace", ignoreCase = true) }
                        val hasVersion = headers.any { it.equals("anthropic-version: 2023-06-01", ignoreCase = true) }
                        val status = if (hasHeader && hasVersion) "200 OK" else "401 Unauthorized"
                        val body = if (firstLine.startsWith("GET ")) {
                            """{"data":[{"id":"qa-model"}]}"""
                        } else {
                            """{"content":[{"type":"text","text":"OK"}]}"""
                        }
                        val response = "HTTP/1.1 $status\r\nConnection: close\r\nContent-Length: ${body.length}\r\n\r\n$body"
                        socket.getOutputStream().write(response.toByteArray())
                    }
                }
            }
            val api = ProviderApiClient()
            val baseUrl = "http://127.0.0.1:${server.localPort}"
            val headers = mapOf("X-Tenant" to "qa-workspace")
            val protocol = ProviderProtocol.ANTHROPIC_GATEWAY
            val discovery = api.discoverModels(baseUrl, "", protocol, headers)
            assertEquals(listOf("qa-model"), (discovery as ModelDiscoveryResult.Success).models.map { it.id })
            assertTrue(api.validate(baseUrl, "qa-model", "", protocol, emptyList(), customHeaders = headers)
                is ConnectionValidation.Success)
            assertTrue(api.validate(baseUrl, "qa-model", "", protocol, emptyList())
                is ConnectionValidation.Failure)
            worker.join(5_000)
        }
    }

    @Test
    fun openAiResponsesProbeUsesStructuredInputWithoutOutputCap() {
        val body = JSONObject(
            ProviderApiClient().validationBody(
                model = "muse-spark-1.3-contributor-free",
                protocol = ProviderProtocol.OPENAI_RESPONSES,
            ),
        )

        assertEquals("muse-spark-1.3-contributor-free", body.getString("model"))
        val message = body.getJSONArray("input").getJSONObject(0)
        assertEquals("user", message.getString("role"))
        val content = message.getJSONArray("content").getJSONObject(0)
        assertEquals("input_text", content.getString("type"))
        assertEquals("Hello, reply with 1 word.", content.getString("text"))
        assertEquals(false, body.has("max_output_tokens"))
    }

    @Test
    fun openRouterProbeIncludesRequestedProviderOrder() {
        val body = JSONObject(
            ProviderApiClient().validationBody(
                model = "anthropic/claude-sonnet-4.6",
                protocol = ProviderProtocol.OPENROUTER,
                openRouterProviderOrder = " anthropic, amazon-bedrock, anthropic ",
                openRouterAllowFallbacks = false,
            ),
        )

        val routing = body.getJSONObject("provider")
        assertEquals(listOf("anthropic", "amazon-bedrock"), routing.getJSONArray("order").let { array ->
            (0 until array.length()).map(array::getString)
        })
        assertFalse(routing.getBoolean("allow_fallbacks"))
        assertEquals(8, body.getInt("max_tokens"))
    }

    @Test
    fun chatAndAnthropicCompatibleProbesUseProviderSafeTokenLimit() {
        val client = ProviderApiClient()
        val chat = JSONObject(client.validationBody("chat-model", ProviderProtocol.OPENAI_CHAT))
        val anthropic = JSONObject(client.validationBody("claude-model", ProviderProtocol.ANTHROPIC))

        assertEquals(8, chat.getInt("max_tokens"))
        assertEquals(8, anthropic.getInt("max_tokens"))
    }

    @Test
    fun openCodeGoEndpointsTargetAnthropicMessages() {
        val client = ProviderApiClient()
        val base = "https://opencode.ai/inference/go/anthropic"

        assertEquals(
            "https://opencode.ai/inference/go/anthropic/v1/messages",
            client.messagesEndpoint(base, ProviderProtocol.ANTHROPIC_GATEWAY),
        )
        assertEquals(
            "https://opencode.ai/inference/go/v1/models",
            client.modelEndpoints(base, ProviderProtocol.ANTHROPIC_GATEWAY).first(),
        )
    }


    @Test
    fun openCodeConsoleUsesCurrentCatalogWithHonestClientIdentity() {
        val client = ProviderApiClient()
        val endpoints = client.modelEndpoints("https://opencode.ai/zen/v1", ProviderProtocol.OPENAI_RESPONSES)
        assertEquals(listOf("https://opencode.ai/inference/v1/models"), endpoints)
        val headers = providerIdentityHeaders(endpoints.single(), "worker")
        assertTrue(headers.getValue("User-Agent").startsWith("Orqen/"))
        assertFalse(headers.containsKey("x-opencode-session"))
    }

    @Test
    fun textCatalogExcludesNonTextModels() {
        val json = """{"data":[{"id":"code","type":"chat"},{"id":"vector","type":"embedding"},{"id":"image","type":"image"}]}"""
        assertEquals(listOf("code"), ModelResponseParser.parse(json, textOnly = true).map { it.id })
        assertEquals(setOf("code", "vector", "image"), ModelResponseParser.parse(json).map { it.id }.toSet())
    }

    @Test
    fun openCodeGoRequestsCarrySessionAndOrqenAgent() {
        val headers = openCodeGoHeaders(
            "https://opencode.ai/inference/go/anthropic/v1/messages",
            sessionId = "ses_abc123",
        )

        assertEquals("ses_abc123", headers["x-opencode-session"])
        assertTrue(headers.getValue("User-Agent").startsWith("Orqen/"))
    }

    @Test
    fun otherEndpointsGetNoOpenCodeGoHeaders() {
        assertTrue(openCodeGoHeaders("https://api.deepseek.com/anthropic/v1/messages", "ses_abc123").isEmpty())
        assertTrue(openCodeGoHeaders("https://opencode.ai/zen/v1/responses", "ses_abc123").isEmpty())
    }

    @Test
    fun openCodeGoKeysAreRedactedFromProviderErrors() {
        val message = ProviderApiClient().providerErrorMessage(
            """{"error":{"message":"invalid credential oc_sk_abc12345"}}""",
        )

        assertTrue(message!!.contains("oc_sk_••••"))
        assertFalse(message.contains("oc_sk_abc12345"))
    }
}
