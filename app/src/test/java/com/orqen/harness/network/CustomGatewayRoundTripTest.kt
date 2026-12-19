package com.orqen.harness.network

import com.orqen.harness.model.ProviderProtocol
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CustomGatewayRoundTripTest {
    @Test fun modelCatalogAndChatUseTheConfiguredPrefixAndSameEndpointKey() {
        ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 6000
            val executor = Executors.newSingleThreadExecutor()
            val traffic = executor.submit<List<Pair<String, String>>> {
                (0..2).map { index ->
                    server.accept().use { socket ->
                        socket.soTimeout = 6000
                        val input = socket.getInputStream().bufferedReader()
                        val request = input.readLine()
                        val headers = generateSequence(input::readLine).takeWhile(String::isNotEmpty).toList()
                        val length = headers.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                            ?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
                        repeat(length) { check(input.read() >= 0) } // Fixture JSON is ASCII.
                        val auth = headers.firstOrNull { it.startsWith("Authorization:", ignoreCase = true) }.orEmpty()
                        val data = when (index) {
                            0 -> """{"data":[{"id":"example/model"}]}"""
                            1 -> """{"choices":[{"message":{"role":"assistant","content":"ok"}}]}"""
                            else -> """{"error":{"message":"secret-looking-response"}}"""
                        }.toByteArray()
                        val status = if (index == 2) "401 Unauthorized" else "200 OK"
                        socket.getOutputStream().apply {
                            write("HTTP/1.1 $status\r\nContent-Type: application/json\r\nContent-Length: ${data.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            write(data); flush()
                        }
                        request to auth
                    }
                }
            }
            try {
                val base = "http://127.0.0.1:${server.localPort}/gateway/v1"
                val client = ProviderApiClient()
                runBlocking {
                    val list = client.probeCustomGateway(base, "", "example-fixture-key", ProviderProtocol.OPENAI_CHAT,
                        emptyMap(), modelsOnly = true)
                    assertEquals(listOf("example/model"), (list as CustomGatewayProbe.Models).items.map { it.id })
                    val chat = client.probeCustomGateway(base, "example/model", "example-fixture-key", ProviderProtocol.OPENAI_CHAT,
                        emptyMap(), modelsOnly = false)
                    assertEquals(CustomGatewayProbe.Connected, chat)
                    val denied = client.probeCustomGateway(base, "", "another-fixture-key", ProviderProtocol.OPENAI_CHAT,
                        emptyMap(), modelsOnly = true)
                    assertEquals(CustomGatewayProbe.Failure(GatewayProblem.AUTHENTICATION, 401), denied)
                    assertFalse(denied.toString().contains("secret-looking-response"))
                }
                val requests = traffic.get(8, TimeUnit.SECONDS)
                assertEquals("GET /gateway/v1/models HTTP/1.1", requests[0].first)
                assertEquals("POST /gateway/v1/chat/completions HTTP/1.1", requests[1].first)
                assertEquals("GET /gateway/v1/models HTTP/1.1", requests[2].first)
                assertEquals("Authorization: Bearer example-fixture-key", requests[0].second)
                assertEquals("Authorization: Bearer example-fixture-key", requests[1].second)
                assertEquals("Authorization: Bearer another-fixture-key", requests[2].second)
            } finally {
                executor.shutdownNow()
            }
        }
    }
}
