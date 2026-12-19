package com.orqen.harness.network

import com.orqen.harness.model.AgentKind
import com.orqen.harness.model.ProviderKind
import com.orqen.harness.model.ProviderProfile
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Local HTTP integration: both connections overlap, with different endpoint, key and context. */
class IndependentProviderGatewayTest {
    @Test fun twoManagedRequestsKeepTheirDestinationAndContext() {
        val loopback = InetAddress.getByName("127.0.0.1")
        val bothArrived = CountDownLatch(2)
        val tasks = Executors.newFixedThreadPool(2)
        ServerSocket(0, 1, loopback).use { left ->
            ServerSocket(0, 1, loopback).use { right ->
                fun receive(server: ServerSocket, name: String) = tasks.submit<Triple<String, String, String>> {
                    server.soTimeout = 6000
                    server.accept().use { socket ->
                        socket.soTimeout = 6000
                        val input = socket.getInputStream().bufferedReader()
                        val request = input.readLine()
                        val headers = generateSequence(input::readLine).takeWhile(String::isNotEmpty).toList()
                        val length = headers.first { it.startsWith("Content-Length:", true) }.substringAfter(':').trim().toInt()
                        val body = CharArray(length).also { out ->
                            var offset = 0
                            while (offset < out.size) {
                                val count = input.read(out, offset, out.size - offset)
                                check(count > 0); offset += count
                            }
                        }.concatToString()
                        bothArrived.countDown()
                        check(bothArrived.await(5, TimeUnit.SECONDS))
                        val response = """{"choices":[{"message":{"role":"assistant","content":"reply $name"}}]}""".toByteArray()
                        socket.getOutputStream().apply {
                            write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${response.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            write(response); flush()
                        }
                        Triple(request, headers.first { it.startsWith("Authorization:", true) }, body)
                    }
                }
                val leftTraffic = receive(left, "alpha")
                val rightTraffic = receive(right, "bravo")
                try {
                    val api = ProviderApiClient()
                    suspend fun send(server: ServerSocket, name: String) {
                        val url = "http://127.0.0.1:${server.localPort}/$name/v1"
                        val profile = ProviderProfile(ProviderKind.CUSTOM, baseUrl = url, model = "model-$name",
                            hasSecret = true, customProfileId = "profile-$name", customEngine = AgentKind.DEEPSEEK_HARNESS)
                        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", "project $name"))
                        api.managedChat(profile, url, profile.model, "test-key-$name", messages, JSONArray(), "run-$name")
                    }
                    runBlocking {
                        val a = async { send(left, "alpha") }
                        val b = async { send(right, "bravo") }
                        a.await(); b.await()
                    }
                    for ((name, other, result) in listOf(Triple("alpha", "bravo", leftTraffic), Triple("bravo", "alpha", rightTraffic))) {
                        val (line, auth, body) = result.get(6, TimeUnit.SECONDS)
                        assertEquals("POST /$name/v1/chat/completions HTTP/1.1", line)
                        assertEquals("Authorization: Bearer test-key-$name", auth)
                        assertEquals("model-$name", JSONObject(body).getString("model"))
                        assertTrue(body.contains("project $name"))
                        assertFalse(body.contains(other))
                    }
                } finally { tasks.shutdownNow() }
            }
        }
    }
    @Test fun managedTransportDistinguishesRateCooldownFromAccountQuotaWithoutExposingErrorBody() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val executor = Executors.newSingleThreadExecutor()
        val requests = executor.submit<Int> {
            server.soTimeout = 6000
            repeat(2) { n ->
                server.accept().use { socket ->
                    socket.soTimeout = 6000
                    val input = socket.getInputStream().bufferedReader()
                    check(input.readLine() == "POST /v1/chat/completions HTTP/1.1")
                    val headers = generateSequence(input::readLine).takeWhile(String::isNotEmpty).toList()
                    val length = headers.first { it.startsWith("Content-Length:", true) }.substringAfter(':').trim().toInt()
                    repeat(length) { check(input.read() >= 0) }
                    val body = if (n == 0) """{"error":{"type":"rate_limit_error","message":"PRIVATE_ECHO"}}"""
                        else """{"error":{"code":"insufficient_quota","message":"PRIVATE_ECHO"}}"""
                    val raw = body.toByteArray()
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 429 Too Many Requests\r\nContent-Type: application/json\r\nRetry-After: 125\r\nContent-Length: ${raw.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        write(raw)
                        flush()
                    }
                }
            }
            2
        }
        try {
            val api = ProviderApiClient()
            val url = "http://127.0.0.1:${server.localPort}/v1"
            val profile = ProviderProfile(ProviderKind.CUSTOM, baseUrl = url, model = "fixture",
                hasSecret = true, customProfileId = "fixture", customEngine = AgentKind.DEEPSEEK_HARNESS)
            suspend fun fail(): ManagedProviderFailure {
                val messages = JSONArray().put(JSONObject().put("role", "user").put("content", "fixture"))
                val result = runCatching { api.managedChat(profile, url, profile.model, "fixture-key", messages, JSONArray(), "run") }
                val error = result.exceptionOrNull() as ManagedProviderFailure
                assertFalse(error.message.orEmpty().contains("PRIVATE_ECHO"))
                return error
            }
            val throttled = fail()
            assertTrue(throttled.rateLimited)
            assertEquals(125_000L, throttled.retryAfterMillis)
            val exhausted = fail()
            assertFalse(exhausted.rateLimited)
            assertFalse(exhausted.retryable)
            assertTrue(exhausted.message.orEmpty().contains("billing"))
            assertEquals(2, requests.get(6, TimeUnit.SECONDS))
        } finally {
            server.close()
            executor.shutdownNow()
        }
    }
}
