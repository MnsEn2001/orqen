package com.orqen.harness.swarm

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the swarm paths that used to fail silently or block the user:
 * provider identity headers (OpenCode Go rejects requests without one), the local planner
 * fallback, and merge degradation when the lead cannot answer.
 */
class SwarmPlanningTest {

    private fun team(
        assignment: SwarmTaskAssignment = SwarmTaskAssignment.LEAD_PLANNED,
        briefs: List<String> = listOf("", ""),
    ): SwarmConfig {
        val lead = SwarmMember(
            id = "lead-1",
            role = SwarmRole.LEAD,
            name = "Lead",
            providerLabel = "OpenCode Go",
            providerKind = SwarmProviderIds.of("OPENCODE_GO"),
            model = "deepseek-v4.1-flash",
        )
        val workers = briefs.mapIndexed { index, brief ->
            SwarmMember(
                id = "worker-$index",
                role = SwarmRole.WORKER,
                name = "Worker ${index + 1}",
                providerLabel = "OpenCode Go",
                providerKind = SwarmProviderIds.of("OPENCODE_GO"),
                model = "deepseek-v4.1-flash",
                brief = brief,
            )
        }
        return SwarmConfig(
            chatId = "chat-1",
            enabled = true,
            assignment = assignment,
            members = listOf(lead) + workers,
            leadMemberId = lead.id,
        )
    }

    private fun credentials(): Map<String, SwarmApiCredential> = team().members.associate { member ->
        member.id to SwarmApiCredential(
            baseUrl = "https://opencode.ai/inference/go/openai/v1",
            apiKey = "test-key",
            protocol = "openai",
            sessionId = "ses_${member.id}",
        )
    }

    /** Records whether the model was called, and returns whatever the test asks for. */
    private class FakeClient(private val reply: SwarmChatReply) : SwarmCompletionClient {
        var calls = 0
        val requests = mutableListOf<Pair<String, String>>()
        override suspend fun complete(
            credential: SwarmApiCredential,
            model: String,
            systemPrompt: String,
            userPrompt: String,
            maxTokens: Int,
            promptCharBudget: Int,
        ): SwarmChatReply {
            calls++
            requests += credential.sessionId to model
            return reply
        }
    }

    // --- provider identity headers ------------------------------------------------------

    @Test
    fun `opencode go endpoint carries a stable session header`() {
        val headers = com.orqen.harness.network.providerIdentityHeaders(
            "https://opencode.ai/inference/go/anthropic/v1/messages",
            "abc123",
        )
        assertEquals("ses_abc123", headers["x-opencode-session"])
    }

    @Test
    fun `session id is url safe`() {
        val headers = com.orqen.harness.network.providerIdentityHeaders(
            "https://opencode.ai/inference/go/anthropic/v1/messages",
            "chat-1/worker-0",
        )
        assertEquals("ses_chat1worker0", headers["x-opencode-session"])
    }

    @Test
    fun `unrelated providers get no identity headers`() {
        val headers = com.orqen.harness.network.providerIdentityHeaders(
            "https://api.anthropic.com/v1/messages",
            "abc123",
        )
        assertTrue(headers.isEmpty())
    }

    @Test
    fun `opencode zen keeps its client session header`() {
        val headers = com.orqen.harness.network.providerIdentityHeaders(
            "https://opencode.ai/zen/v1/chat/completions",
            "abc123",
        )
        assertEquals("session-abc123", headers["x-session-id"])
    }

    // --- local planner -----------------------------------------------------------------

    @Test
    fun `fallback planner gives every worker its own task`() {
        val graph = SwarmLocalPlanner.byAngle("Build the feature", team(), "the lead was unreachable")
        assertEquals(2, graph.tasks.size)
        assertEquals(setOf("worker-0", "worker-1"), graph.tasks.mapNotNull { it.assignedMemberId }.toSet())
        // No dependencies means the whole team runs in one parallel wave.
        assertTrue(graph.tasks.all { it.dependsOn.isEmpty() })
        assertEquals(1, graph.waves().size)
    }

    @Test
    fun `fallback planner keeps each worker brief`() {
        val config = team(briefs = listOf("Write the tests", "Review the build"))
        val graph = SwarmLocalPlanner.fromBriefs("Ship it", config)
        assertEquals(2, graph.tasks.size)
        assertTrue(graph.tasks[0].title.contains("tests"))
        assertTrue(graph.tasks[1].title.contains("build"))
    }

    @Test
    fun `briefs without any text fall back to angles`() {
        val graph = SwarmLocalPlanner.fromBriefs("Ship it", team(briefs = listOf("", "")))
        assertEquals(2, graph.tasks.size)
    }

    // --- executor fallback -------------------------------------------------------------

    @Test
    fun `transport failure falls back to a local plan and says so`() = runBlocking {
        val client = FakeClient(
            SwarmChatReply(httpStatus = 400, errorMessage = "HTTP 400 from opencode.ai"),
        )
        val executor = ProviderSwarmExecutor(credentials(), client = client)
        val graph = executor.plan("Add a feature", team())

        assertEquals(1, client.calls)
        assertTrue(graph.tasks.isNotEmpty())
        assertNotNull("a fallback plan must be announced", executor.planNotice)
    }

    @Test
    fun `auth failure is surfaced instead of hidden behind a fallback`() = runBlocking {
        val client = FakeClient(
            SwarmChatReply(httpStatus = 401, errorMessage = "HTTP 401 from the provider"),
        )
        val executor = ProviderSwarmExecutor(credentials(), client = client)
        val error = runCatching { executor.plan("Add a feature", team()) }.exceptionOrNull()
        assertTrue(error is SwarmNotRunnableException)
        assertTrue(error?.message.orEmpty().contains("401"))
    }

    @Test
    fun `user defined briefs skip the model entirely`() = runBlocking {
        val client = FakeClient(SwarmChatReply(httpStatus = 500, errorMessage = "must not be called"))
        val executor = ProviderSwarmExecutor(credentials(), client = client)
        val graph = executor.plan(
            "Add the feature",
            team(assignment = SwarmTaskAssignment.USER_DEFINED, briefs = listOf("Do the first half", "Do the second half")),
        )

        assertEquals(0, client.calls)
        assertEquals(2, graph.tasks.size)
        assertNull(executor.planNotice)
    }

    @Test
    fun `missing lead key still produces a runnable plan`() = runBlocking {
        val executor = ProviderSwarmExecutor(emptyMap(), client = FakeClient(SwarmChatReply()))
        val graph = executor.plan("Add a feature", team())
        assertTrue(graph.tasks.isNotEmpty())
        assertNotNull(executor.planNotice)
    }


    @Test
    fun `go and console target documented separate routes without changing providers or models`() {
        assertEquals("https://opencode.ai/inference/go/openai/v1",
            openCodeSwarmBaseUrl(SwarmProviderIds.of("OPENCODE_GO")))
        assertEquals("https://opencode.ai/inference/openai/v1",
            openCodeSwarmBaseUrl(SwarmProviderIds.of("OPENCODE_ZEN")))
        assertNull(openCodeSwarmBaseUrl(SwarmProviderIds.of("CUSTOM")))
        val worker = team().workers.first()
        assertEquals("deepseek-v4.1-flash", swarmWireModel(worker.copy(model = "opencode-go/deepseek-v4.1-flash")))
        assertEquals("opencode/deepseek-v4.1-flash", swarmWireModel(worker.copy(model = "opencode/deepseek-v4.1-flash")))
    }

    @Test
    fun `workers on same provider use distinct sessions and send the selected model id`() = runBlocking {
        val config = team()
        val client = FakeClient(SwarmChatReply(httpStatus = 200, content = "worker reply"))
        val executor = ProviderSwarmExecutor(credentials(), client = client)
        config.workers.forEach { member ->
            val outcome = executor.runTask(member.copy(model = "opencode-go/deepseek-v4.1-flash"),
                SwarmTask(id = member.id, title = "Worker task"), emptyMap())
            assertTrue(outcome.succeeded)
        }
        assertEquals(listOf("ses_worker-0", "ses_worker-1"), client.requests.map { it.first })
        assertEquals(listOf("deepseek-v4.1-flash", "deepseek-v4.1-flash"), client.requests.map { it.second })
    }

    @Test
    fun `retired OpenCode model returns a specific error and is not silently replaced`() = runBlocking {
        val client = FakeClient(SwarmChatReply(httpStatus = 404, errorMessage = "HTTP 404 from opencode.ai"))
        val executor = ProviderSwarmExecutor(credentials(), client = client)
        val member = team().workers.first().copy(model = "opencode-go/deepseek-v4-flash")
        val outcome = executor.runTask(member, SwarmTask(id = "t", title = "Worker task"), emptyMap())
        assertFalse(outcome.succeeded)
        val error = outcome.error.orEmpty()
        assertTrue(error.contains("Worker 1 · OpenCode Go · deepseek-v4-flash"))
        assertTrue(error.contains("was retired"))
        assertEquals(listOf("deepseek-v4-flash"), client.requests.map { it.second })
    }

    @Test
    fun `responses transport sends a stateless request and parses only answer text`() = runBlocking {
        val listener = java.net.InetAddress.getByName("127.0.0.1")
        java.net.ServerSocket(0, 1, listener).use { server ->
            server.soTimeout = 5_000
            val request = java.util.concurrent.CompletableFuture<Pair<String, org.json.JSONObject>>()
            val responder = kotlin.concurrent.thread(isDaemon = true) {
                runCatching {
                    server.accept().use { socket ->
                        socket.soTimeout = 5_000
                        val input = socket.getInputStream().bufferedReader()
                        val requestLine = input.readLine()
                        val headers = generateSequence { input.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                        val length = headers.first { it.startsWith("Content-Length:", ignoreCase = true) }
                            .substringAfter(':').trim().toInt()
                        val payload = buildString { repeat(length) { append(input.read().toChar()) } }
                        request.complete(requestLine to org.json.JSONObject(payload))
                        val reply = """{"status":"completed","output":[{"type":"reasoning"},{"type":"message","content":[{"type":"output_text","text":"Team result"}]}],"usage":{"input_tokens":120,"output_tokens":9}}"""
                        socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: ${reply.length}\r\n\r\n$reply").toByteArray())
                    }
                }.onFailure { request.completeExceptionally(it) }
            }
            val client = SwarmChatClient(timeoutMillis = 5_000, maxRetries = 0)
            val reply = client.complete(
                SwarmApiCredential("http://127.0.0.1:${server.localPort}/openai/v1", "test-key", "openai-responses"),
                "gpt-6.2-sol", "Work on the test", "Write one test", maxTokens = 400,
            )
            val (line, payload) = request.get(5, java.util.concurrent.TimeUnit.SECONDS)
            assertEquals("POST /openai/v1/responses HTTP/1.1", line)
            assertEquals("gpt-6.2-sol", payload.getString("model"))
            assertEquals("Write one test", payload.getString("input"))
            assertEquals(400, payload.getInt("max_output_tokens"))
            assertFalse(payload.getBoolean("store"))
            assertTrue(reply.succeeded)
            assertEquals("Team result", reply.content)
            assertEquals(120L, reply.inputTokens)
            assertEquals(9L, reply.outputTokens)
            responder.join(5_000)
        }
    }

    @Test
    fun `saved custom Chat Completions URL sends exactly one POST using bearer auth`() = runBlocking {
        java.net.ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 5_000
            val request = java.util.concurrent.CompletableFuture<Pair<List<String>, org.json.JSONObject>>()
            val responder = kotlin.concurrent.thread(isDaemon = true) {
                runCatching {
                    server.accept().use { socket ->
                        socket.soTimeout = 5_000
                        val input = socket.getInputStream().bufferedReader()
                        val headers = generateSequence(input::readLine).takeWhile(String::isNotEmpty).toList()
                        val length = headers.first { it.startsWith("Content-Length:", ignoreCase = true) }
                            .substringAfter(':').trim().toInt()
                        val payload = buildString { repeat(length) { append(input.read().toChar()) } }
                        request.complete(headers to org.json.JSONObject(payload))
                        val reply = """{"choices":[{"message":{"content":"OK"}}]}"""
                        socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: ${reply.length}\r\n\r\n$reply").toByteArray())
                    }
                }.onFailure { request.completeExceptionally(it) }
            }
            val client = SwarmChatClient(timeoutMillis = 5_000, maxRetries = 0)
            val cred = SwarmApiCredential("http://127.0.0.1:${server.localPort}/api/v1/chat/completions", "fixture-key", "openai")
            val reply = client.complete(cred, "deepseek-v4.1-flash", "system", "prompt")
            val (headers, body) = request.get(5, java.util.concurrent.TimeUnit.SECONDS)
            assertEquals("POST /api/v1/chat/completions HTTP/1.1", headers.first())
            assertTrue(headers.any { it.equals("Authorization: Bearer fixture-key", ignoreCase = true) })
            assertFalse(headers.any { it.startsWith("x-api-key:", ignoreCase = true) })
            assertEquals("deepseek-v4.1-flash", body.getString("model"))
            assertTrue(reply.succeeded)
            responder.join(5_000)
        }
    }

    @Test
    fun `text-only worker claims cannot become a workspace completion`() = runBlocking {
        val client = FakeClient(SwarmChatReply(content = "I edited the workspace and tests passed.", httpStatus = 200))
        val config = team(SwarmTaskAssignment.USER_DEFINED, listOf("Review the plan", ""))
        val executor = ProviderSwarmExecutor(credentials(), client = client, liveInstructions = { emptyList() })
        val result = SwarmCoordinator(config, executor).run("Review feature")
        assertEquals(SwarmRunStatus.COMPLETED, result.status)
        assertEquals("advice-ready", result.phaseLabel)
        assertTrue(result.leadSummary.startsWith("Team proposals only. Workers did not edit files or run tests."))
    }

    @Test
    fun `tiny task token budget prevents any provider request`() = runBlocking {
        val client = FakeClient(SwarmChatReply(content = "not called", httpStatus = 200))
        val config = team().copy(budget = SwarmBudget(maxTokenBudget = 80))
        val executor = ProviderSwarmExecutor(credentials(), client = client, liveInstructions = { emptyList() })
        val result = executor.runTask(config.workers.first(), SwarmTask(title = "Review change"), emptyMap(), config)
        assertEquals(SwarmTaskStatus.FAILED, result.status)
        assertTrue(result.error.orEmpty().contains("token budget"))
        assertEquals(0, client.calls)
    }

    // --- merge degradation -------------------------------------------------------------

    @Test
    fun `merge keeps worker results when the lead call fails`() = runBlocking {
        val client = FakeClient(SwarmChatReply(httpStatus = 503, errorMessage = "HTTP 503 from the provider"))
        val executor = ProviderSwarmExecutor(credentials(), client = client)
        val merged = executor.merge(
            "Add a feature",
            team(),
            listOf(
                SwarmTaskOutcome(taskId = "worker-0", status = SwarmTaskStatus.SUCCESS, output = "first finding"),
                SwarmTaskOutcome(taskId = "worker-1", status = SwarmTaskStatus.SUCCESS, output = "second finding"),
            ),
        )
        assertTrue(merged.contains("first finding"))
        assertTrue(merged.contains("second finding"))
    }

    // --- coordinator notice ------------------------------------------------------------

    @Test
    fun `coordinator publishes the planner notice`() = runBlocking {
        val config = team()
        val executor = object : SwarmAgentExecutor {
            override val planNotice: String? = "local plan used"
            override suspend fun plan(request: String, config: SwarmConfig): SwarmTaskGraph =
                SwarmLocalPlanner.byAngle(request, config, "test")
            override suspend fun runTask(
                member: SwarmMember,
                task: SwarmTask,
                priorOutputs: Map<String, String>,
                config: SwarmConfig?,
            ): SwarmTaskOutcome = SwarmTaskOutcome(taskId = task.id, status = SwarmTaskStatus.SUCCESS, output = "done")
            override suspend fun merge(
                request: String,
                config: SwarmConfig,
                outcomes: List<SwarmTaskOutcome>,
            ): String = "merged"
        }
        val run = SwarmCoordinator(config, executor).run("Add a feature")

        assertEquals(SwarmRunStatus.COMPLETED, run.status)
        assertEquals("local plan used", run.plannerNotice)
        // The two workers ran; the lead only plans and merges, so it never takes a task.
        assertEquals(2, run.workers.count { it.value.status == SwarmWorkerStatus.COMPLETED })
        assertEquals(2, run.taskGraph.tasks.size)
    }

    // --- reply classification ----------------------------------------------------------

    @Test
    fun `auth failures are classified and never treated as retryable success`() {
        val reply = SwarmChatReply(httpStatus = 403, errorMessage = "HTTP 403")
        assertTrue(reply.isAuthFailure)
        assertFalse(reply.succeeded)
    }
}
