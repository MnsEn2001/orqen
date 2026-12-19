package com.orqen.harness.ui

import com.orqen.harness.model.ProviderProtocol
import com.orqen.harness.network.DiscoveredModel
import com.orqen.harness.network.GatewayProblem
import com.orqen.harness.network.ProviderApiClient
import com.orqen.harness.network.customGatewayFailure
import com.orqen.harness.network.recognizesCompletion
import org.junit.Assert.*
import org.junit.Test

class CustomSetupInputTest {
    @Test fun apexiePrefersChatAndUsesOneCorrectModelsPath() {
        val apexie = parseCustomEndpointInput("https://api.apexie.online/v1")
        assertEquals(CustomEndpointInput("https://api.apexie.online/v1", "openai-completions"), apexie)
        val client = ProviderApiClient()
        assertEquals("https://api.apexie.online/v1/models", client.customModelsEndpoint(apexie!!.baseUrl, ProviderProtocol.OPENAI_CHAT))
        assertEquals("https://api.apexie.online/v1/chat/completions", client.messagesEndpoint(apexie.baseUrl, ProviderProtocol.OPENAI_CHAT))
    }

    @Test fun pastedRoutesAndUnfamiliarHostsKeepTheirOriginalPathAndPort() {
        assertEquals(CustomEndpointInput("https://gateway.example.org:8443/inference/v1", "openai-responses"),
            parseCustomEndpointInput("https://gateway.example.org:8443/inference/v1/responses"))
        assertEquals(CustomEndpointInput("https://gateway.example.org/vendor/v1", "anthropic-messages"),
            parseCustomEndpointInput("gateway.example.org/vendor/v1/messages"))
        assertEquals(CustomEndpointInput("http://192.168.1.7:6020/v1", "openai-completions"),
            parseCustomEndpointInput("http://192.168.1.7:6020/v1/chat/completions"))
        assertEquals("https://gateway.example.org/vendor/v1/models",
            ProviderApiClient().customModelsEndpoint("https://gateway.example.org/vendor/v1", ProviderProtocol.ANTHROPIC))
        assertNull(parseCustomEndpointInput("https://key@gateway.example.org/v1"))
        assertNull(parseCustomEndpointInput("https://gateway.example.org/v1?token=redacted"))
        assertNull(parseCustomEndpointInput("http://gateway.example.org/v1"))
    }

    @Test fun autoDiscoveryWaitsForValidUrlAndCommittedCredentials() {
        val endpoint = parseCustomEndpointInput("https://gateway.example.org/v1")
        assertFalse(shouldLoadCustomModels(endpoint, credentialsReady = false, urlEditing = false, secretEditing = false))
        assertFalse(shouldLoadCustomModels(endpoint, credentialsReady = true, urlEditing = true, secretEditing = false))
        assertFalse(shouldLoadCustomModels(endpoint, credentialsReady = true, urlEditing = false, secretEditing = true))
        assertTrue(shouldLoadCustomModels(endpoint, credentialsReady = true, urlEditing = false, secretEditing = false))
        val model = DiscoveredModel("org/provider:model-v1", "Example")
        assertEquals(model.id, selectOnlyAvailableModel("", listOf(model)))
        assertEquals("", selectOnlyAvailableModel("", listOf(model, DiscoveredModel("another"))))
        assertEquals("my-typed-model", selectOnlyAvailableModel("my-typed-model", listOf(model)))
    }

    @Test fun safeDiagnosticsDistinguishKeyModelProtocolAndServer() {
        assertEquals(GatewayProblem.AUTHENTICATION, customGatewayFailure(401, """{"error":{"message":"synthetic-secret"}}""", false))
        assertEquals(GatewayProblem.ACCESS, customGatewayFailure(403, "", false))
        assertEquals(GatewayProblem.MODELS_UNAVAILABLE, customGatewayFailure(404, "", true))
        assertEquals(GatewayProblem.MODEL, customGatewayFailure(404, """{"error":{"code":"model_not_found"}}""", false))
        assertEquals(GatewayProblem.ENDPOINT, customGatewayFailure(404, "", false))
        assertEquals(GatewayProblem.FORMAT, customGatewayFailure(422, "", false))
        assertEquals(GatewayProblem.REDIRECT, customGatewayFailure(307, "", true))
        assertEquals(GatewayProblem.RATE_LIMIT, customGatewayFailure(429, "", true))
    }

    @Test fun dashboardHtmlAndErrorJsonDoNotCountAsModelReplies() {
        assertFalse(recognizesCompletion("<html>Login</html>", ProviderProtocol.OPENAI_CHAT))
        assertFalse(recognizesCompletion("""{"error":{"message":"bad key"},"choices":[]}""", ProviderProtocol.OPENAI_CHAT))
        assertTrue(recognizesCompletion("""{"choices":[{"message":{"role":"assistant","content":"ok"}}]}""",
            ProviderProtocol.OPENAI_CHAT))
        assertTrue(recognizesCompletion("""{"content":[{"type":"text","text":"ok"}]}""",
            ProviderProtocol.ANTHROPIC_GATEWAY))
        assertFalse(recognizesCompletion("""{"status":"failed","output":[{}]}""", ProviderProtocol.OPENAI_RESPONSES))
    }
}
