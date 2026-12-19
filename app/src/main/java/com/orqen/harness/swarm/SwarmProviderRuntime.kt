package com.orqen.harness.swarm

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.orqen.harness.model.ProviderProtocol
import com.orqen.harness.network.openCodeInferenceRoot
import com.orqen.harness.network.resolveProviderTextRoute
import com.orqen.harness.runtime.AgentRunHost
import com.orqen.harness.runtime.InterjectionPrompt
import com.orqen.harness.runtime.PromptBudget
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Credential and wire protocol for one swarm member's provider.
 *
 * Swarm workers talk to providers over plain HTTPS. Those requests are stateless and independent,
 * which is what makes a real parallel run possible: each worker holds its own conversation, its own
 * system prompt and its own task id, and nothing is serialised behind a shared runtime process.
 */
data class SwarmApiCredential(
    val baseUrl: String,
    val apiKey: String,
    /** `anthropic`, `openai` (Chat Completions), or `openai-responses`. */
    val protocol: String,
    /**
     * Stable seed for this worker's provider session.
     *
     * OpenCode Go answers HTTP 400 ("Request is missing x-opencode-session") without it, and a
     * stable id per worker keeps server-side routing and prompt caching warm between turns.
     */
    val sessionId: String = "",
    /** With an explicit token ceiling the coordinator budgets any retry as a new request. */
    val allowTransportRetries: Boolean = true,
)

/** One provider reply plus the token usage the provider itself reported. */
data class SwarmChatReply(
    val content: String = "",
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val httpStatus: Int = 0,
    val errorMessage: String? = null,
    /** Set when the provider asked the caller to slow down (`Retry-After`). */
    val retryAfterMillis: Long? = null,
) {
    val succeeded: Boolean get() = errorMessage == null && httpStatus in 200..299 && content.isNotBlank()

    /** Authentication problems must surface, never be retried or papered over. */
    val isAuthFailure: Boolean get() = httpStatus == 401 || httpStatus == 403
}

/** Stable ids used by [SwarmMember.providerKind] for provider-backed workers. */
object SwarmProviderIds {
    const val PREFIX = "provider:"

    fun of(providerKind: String): String = PREFIX + providerKind.trim().uppercase()
    fun isProviderBacked(id: String): Boolean = id.startsWith(PREFIX, ignoreCase = true)
    fun providerName(id: String): String = id.removePrefix(PREFIX).removePrefix("provider:")

    /**
     * True when the id names an agent runtime (Claude Code, DeepSeek Harness, Antigravity)
     * rather than a plain chat-completion provider.
     *
     * The distinction matters: only a runtime session can edit files, so only a runtime-backed
     * worker may ever be reported as having changed the workspace.
     */
    fun isAgentRuntime(id: String): Boolean =
        canonical(id) in setOf(
            SwarmCapabilities.CLAUDE_CODE,
            SwarmCapabilities.DEEPSEEK_HARNESS,
            SwarmCapabilities.ANTIGRAVITY,
        )

    /**
     * Reduces every id spelling to one form.
     *
     * The same runtime reaches this class as `claude-code` (from [SwarmCapabilities]) and as
     * `provider:CLAUDE_CODE` (from [of], which is what the settings screen stores). Without a
     * canonical form those two never compare equal, and a runtime-backed worker would be
     * misreported as a plain chat completion.
     */
    fun canonical(id: String): String = id
        .trim()
        .removePrefix(PREFIX)
        .removePrefix(PREFIX.uppercase())
        .lowercase()
        .replace('_', '-')
}


/**
 * Console (formerly Zen) and Go have distinct official OpenAI-compatible text endpoints.
 * Keep route selection limited to these named presets;
 * a custom provider must never send its credential to a different host.
 */
internal fun openCodeSwarmBaseUrl(providerId: String): String? = when (SwarmProviderIds.canonical(providerId)) {
    "opencode-zen" -> "https://opencode.ai/inference/openai/v1"
    "opencode-go" -> "https://opencode.ai/inference/go/openai/v1"
    else -> null
}

internal fun swarmWireModel(member: SwarmMember): String {
    val modelId = member.model.trim()
    return when (SwarmProviderIds.canonical(member.providerKind)) {
        "opencode-zen" -> modelId.removePrefix("opencode/").removePrefix("opencode-zen/")
        "opencode-go" -> modelId.removePrefix("opencode-go/")
        else -> modelId
    }
}

private fun SwarmMember.providerFailure(
    reply: SwarmChatReply,
    fallback: String,
    credential: SwarmApiCredential,
): String {
    val reason = reply.errorMessage ?: fallback
    return if (reply.httpStatus == 404) {
        val label = providerLabel.ifBlank { SwarmProviderIds.providerName(providerKind) }
        val modelId = swarmWireModel(this)
        val isOpenCode = openCodeInferenceRoot(credential.baseUrl) != null
        val action = if (isOpenCode &&
            (modelId == "deepseek-v4-flash" || modelId == "deepseek-v4-flash-free")) {
            "DeepSeek V4 Flash was retired. Refresh the OpenCode model list and select a current model in Swarms."
        } else if (isOpenCode) "Check this model in the OpenCode model list for this key. Go and Console have different access."
        else "Refresh the provider model list, then select a model available to this account in Swarms."
        "$name · $label · $modelId: $reason $action"
    } else if (reply.httpStatus == 403 && openCodeInferenceRoot(credential.baseUrl) != null) {
        val label = providerLabel.ifBlank { SwarmProviderIds.providerName(providerKind) }
        "$name · $label · ${swarmWireModel(this)}: $reason " +
            "Check access for this key and model. Some Console free models require OpenCode."
    } else reason
}

/**
 * One chat completion, in the shape the swarm needs.
 *
 * An interface rather than a concrete class so the planner fallback and the worker paths can be
 * tested without network access, and so a different transport can be dropped in later.
 */
interface SwarmCompletionClient {
    suspend fun complete(
        credential: SwarmApiCredential,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int = 4_096,
        promptCharBudget: Int = 0,
    ): SwarmChatReply
}

/**
 * Minimal, honest chat-completion client.
 *
 * It speaks Anthropic Messages, OpenAI Chat Completions and OpenAI Responses, and reports the provider's own usage numbers. When a request fails it returns the
 * failure instead of fabricating an answer, so the coordinator can fail the task truthfully.
 */
class SwarmChatClient(
    private val timeoutMillis: Int = 180_000,
    /** Transient failures are retried; a swarm must not die on one 429 or one cold 503. */
    private val maxRetries: Int = 2,
    private val retryDelayMillis: Long = 1_200L,
) : SwarmCompletionClient {

    override suspend fun complete(
        credential: SwarmApiCredential,
        model: String,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int,
        promptCharBudget: Int,
    ): SwarmChatReply = withContext(Dispatchers.IO) {
        val expectedProtocol = when (credential.protocol.lowercase()) {
            "anthropic" -> ProviderProtocol.ANTHROPIC_GATEWAY
            "openai-responses" -> ProviderProtocol.OPENAI_RESPONSES
            else -> ProviderProtocol.OPENAI_CHAT
        }
        val route = resolveProviderTextRoute(credential.baseUrl, expectedProtocol, model)
        val base = route.baseUrl.trim().trimEnd('/')
        if (base.isBlank()) return@withContext SwarmChatReply(errorMessage = "provider base URL is empty")
        if (route.model.isBlank()) return@withContext SwarmChatReply(errorMessage = "no model selected")
        if (credential.apiKey.isBlank()) return@withContext SwarmChatReply(errorMessage = "no API key for this provider")

        val anthropic = route.protocol == ProviderProtocol.ANTHROPIC_GATEWAY
        val openAiResponses = route.protocol == ProviderProtocol.OPENAI_RESPONSES
        val url = try {
            URL(when {
                anthropic -> anthropicEndpoint(base)
                openAiResponses -> if (base.endsWith("/responses")) base else "$base/responses"
                else -> openAiEndpoint(base)
            })
        } catch (_: java.net.MalformedURLException) {
            return@withContext SwarmChatReply(errorMessage = "provider base URL is invalid")
        }
        if (url.protocol !in setOf("http", "https") || url.userInfo != null ||
            !com.orqen.harness.network.LocalNetwork.isPlainHttpAllowed(url.toString())
        ) {
            return@withContext SwarmChatReply(errorMessage = "provider endpoint must use HTTPS")
        }
        // Each worker is bounded by its own model's effective window, so one member
        // cannot spend the whole swarm's budget.
        val boundedPrompt = if (promptCharBudget > 0 && userPrompt.length > promptCharBudget) {
            userPrompt.take(promptCharBudget)
        } else {
            userPrompt
        }
        val body = when {
            anthropic -> anthropicBody(route.model, systemPrompt, boundedPrompt, maxTokens)
            openAiResponses -> openAiResponsesBody(route.model, systemPrompt, boundedPrompt, maxTokens)
            else -> openAiBody(route.model, systemPrompt, boundedPrompt, maxTokens)
        }

        var attempt = 0
        var reply = sendOnce(url, body, credential, anthropic, openAiResponses)
        while (credential.allowTransportRetries && isRetryable(reply) && attempt < maxRetries) {
            val wait = reply.retryAfterMillis ?: (retryDelayMillis * (attempt + 1))
            delay(wait.coerceIn(250L, 15_000L))
            attempt++
            reply = sendOnce(url, body, credential, anthropic, openAiResponses)
        }
        reply
    }

    /**
     * One HTTP attempt.
     *
     * Provider identity headers come from the shared transport helper, so a provider that needs a
     * session id behaves the same here as it does in the single-agent client.
     */
    private fun sendOnce(
        url: URL,
        body: String,
        credential: SwarmApiCredential,
        anthropic: Boolean,
        openAiResponses: Boolean,
    ): SwarmChatReply {
        val connection = try {
            (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 30_000
                readTimeout = timeoutMillis
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
                if (anthropic) {
                    if (openCodeInferenceRoot(url.toString()) != null) {
                        setRequestProperty("Authorization", "Bearer ${credential.apiKey}")
                    } else setRequestProperty("x-api-key", credential.apiKey)
                    setRequestProperty("anthropic-version", "2023-06-01")
                } else {
                    setRequestProperty("Authorization", "Bearer ${credential.apiKey}")
                }
                com.orqen.harness.network.providerIdentityHeaders(url.toString(), credential.sessionSeed())
                    .forEach { (name, value) -> setRequestProperty(name, value) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return SwarmChatReply(errorMessage = sanitize(error.message ?: error.javaClass.simpleName))
        }
        return try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { reader ->
                val buffer = CharArray(8_192)
                val result = StringBuilder()
                while (true) {
                    val read = reader.read(buffer)
                    if (read < 0) break
                    if (result.length + read > MAX_RESPONSE_CHARS) {
                        return SwarmChatReply(httpStatus = status, errorMessage = "provider response exceeds the swarm limit")
                    }
                    result.append(buffer, 0, read)
                }
                result.toString()
            }.orEmpty()
            if (status !in 200..299) {
                SwarmChatReply(
                    httpStatus = status,
                    errorMessage = explain(status, errorMessage(text).replace(credential.apiKey, "[REDACTED]"), url.host) +
                        if (status == 404 && openCodeInferenceRoot(url.toString()) != null) " (POST ${url.path})" else "",
                    retryAfterMillis = retryAfterOf(connection.getHeaderField("Retry-After")),
                )
            } else {
                val parsed = when {
                    anthropic -> parseAnthropic(text)
                    openAiResponses -> parseOpenAiResponses(text)
                    else -> parseOpenAi(text)
                }
                parsed.copy(httpStatus = status)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            SwarmChatReply(errorMessage = sanitize(error.message ?: error.javaClass.simpleName))
        } finally {
            connection.disconnect()
        }
    }

    private fun isRetryable(reply: SwarmChatReply): Boolean {
        if (reply.errorMessage == null || reply.isAuthFailure) return false
        return reply.httpStatus == 0 || reply.httpStatus in RETRYABLE_STATUSES
    }

    private fun retryAfterOf(header: String?): Long? {
        val seconds = header?.trim()?.toLongOrNull() ?: return null
        return (seconds * 1_000L).takeIf { it > 0 }
    }

    /**
     * Turns a provider status into a message that names the next action.
     *
     * The OpenCode Go 400 is called out by name because it is the one error a user cannot fix from
     * the settings screen — it is a transport contract, not a credential problem.
     */
    private fun explain(status: Int, providerMessage: String, host: String): String {
        val detail = sanitize(providerMessage)
        return when {
            status == 400 && detail.contains("x-opencode-session", ignoreCase = true) ->
                "OpenCode Go rejected the request because it carried no session header. " +
                    "Orqen now sends one automatically; update and retry."
            status == 401 || status == 403 ->
                "HTTP $status from $host — the provider rejected this API key for this model."
            status == 404 -> "HTTP 404 from $host — model unavailable or endpoint not found."
            status == 405 -> "HTTP 405 from $host — this endpoint does not accept chat completions."
            status == 429 -> "HTTP 429 from $host — the provider is rate limiting this key."
            status >= 500 -> "HTTP $status from $host — the provider is failing upstream."
            detail.isNotBlank() -> "HTTP $status from $host: $detail"
            else -> "HTTP $status from $host"
        }
    }

    private fun anthropicEndpoint(base: String): String =
        if (base.endsWith("/v1") || base.endsWith("/v1/messages")) {
            if (base.endsWith("/messages")) base else "$base/messages"
        } else {
            "$base/v1/messages"
        }

    private fun openAiEndpoint(base: String): String =
        if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

    private fun anthropicBody(model: String, systemPrompt: String, userPrompt: String, maxTokens: Int): String =
        JSONObject().apply {
            put("model", model)
            put("max_tokens", maxTokens)
            put("system", systemPrompt)
            put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", userPrompt)))
        }.toString()

    private fun openAiBody(model: String, systemPrompt: String, userPrompt: String, maxTokens: Int): String =
        JSONObject().apply {
            put("model", model)
            put("max_tokens", maxTokens)
            put(
                "messages",
                JSONArray().apply {
                    put(JSONObject().put("role", "system").put("content", systemPrompt))
                    put(JSONObject().put("role", "user").put("content", userPrompt))
                },
            )
        }.toString()

    private fun openAiResponsesBody(model: String, systemPrompt: String, userPrompt: String, maxTokens: Int): String =
        JSONObject().apply {
            put("model", model)
            put("instructions", systemPrompt)
            put("input", userPrompt)
            put("max_output_tokens", maxTokens)
            put("store", false)
        }.toString()

    private fun parseOpenAiResponses(text: String): SwarmChatReply {
        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: return SwarmChatReply(errorMessage = "provider returned malformed JSON")
        if (root.optString("status") in setOf("failed", "incomplete", "cancelled")) {
            return SwarmChatReply(errorMessage = "provider returned a response that did not complete")
        }
        val parts = buildList {
            val output = root.optJSONArray("output") ?: return@buildList
            for (i in 0 until output.length()) {
                val item = output.optJSONObject(i) ?: continue
                if (item.optString("type") != "message") continue
                val blocks = item.optJSONArray("content") ?: continue
                for (j in 0 until blocks.length()) {
                    val block = blocks.optJSONObject(j) ?: continue
                    if (block.optString("type") == "output_text") add(block.optString("text"))
                }
            }
        }
        val usage = root.optJSONObject("usage")
        return SwarmChatReply(
            content = parts.joinToString("\n").trim(),
            inputTokens = usage?.optLong("input_tokens") ?: 0L,
            outputTokens = usage?.optLong("output_tokens") ?: 0L,
        )
    }

    private fun parseAnthropic(text: String): SwarmChatReply {
        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: return SwarmChatReply(errorMessage = "provider returned malformed JSON")
        val content = buildString {
            root.optJSONArray("content")?.let { blocks ->
                for (index in 0 until blocks.length()) {
                    val block = blocks.optJSONObject(index) ?: continue
                    if (block.optString("type") == "text") append(block.optString("text"))
                }
            }
        }
        val usage = root.optJSONObject("usage")
        return SwarmChatReply(
            content = content.trim(),
            inputTokens = usage?.optLong("input_tokens") ?: 0L,
            outputTokens = usage?.optLong("output_tokens") ?: 0L,
        )
    }

    private fun parseOpenAi(text: String): SwarmChatReply {
        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: return SwarmChatReply(errorMessage = "provider returned malformed JSON")
        val choice = root.optJSONArray("choices")?.optJSONObject(0)
        val content = choice?.optJSONObject("message")?.optString("content").orEmpty()
            .ifBlank { choice?.optString("text").orEmpty() }
        val usage = root.optJSONObject("usage")
        return SwarmChatReply(
            content = content.trim(),
            inputTokens = usage?.optLong("prompt_tokens") ?: 0L,
            outputTokens = usage?.optLong("completion_tokens") ?: 0L,
        )
    }

    private fun errorMessage(raw: String): String {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return raw.take(300)
        root.optJSONObject("error")?.let { error ->
            return error.optString("message").ifBlank { error.optString("type") }
        }
        return root.optString("message").take(300)
    }

    /**
     * Removes credential-shaped text from anything that can reach the UI or a log.
     *
     * A provider is free to echo a request in its error body; that echo must never carry the key.
     */
    private fun sanitize(raw: String): String =
        raw
            .replace(Regex("(?i)bearer\\s+[A-Za-z0-9._\\-]+"), "Bearer [REDACTED]")
            .replace(Regex("sk-[A-Za-z0-9_\\-]{8,}"), "[REDACTED]")
            .replace(
                Regex("(?i)(x-api-key|api[_-]?key)\\s*[:=]\\s*[A-Za-z0-9._\\-]+"),
                "\$1: [REDACTED]",
            )
            .take(300)

    private companion object {
        const val MAX_RESPONSE_CHARS = 1_048_576
        /** Transient statuses worth another attempt; 401/403 are deliberately absent. */
        val RETRYABLE_STATUSES = setOf(408, 409, 425, 429, 500, 502, 503, 504)
    }
}

/** Stable session seed for this credential; falls back to the base URL when the caller had none. */
private fun SwarmApiCredential.sessionSeed(): String =
    sessionId.ifBlank { baseUrl + protocol }

/**
 * One task exactly as the lead wrote it, before ids and dependencies are normalised.
 */
internal data class RawPlanTask(
    val title: String,
    val detail: String = "",
    val id: String = "",
    val files: List<String> = emptyList(),
)

/**
 * Parses the lead agent's plan.
 *
 * The plan format is enforced as JSON, but a model that wraps it in prose or a fenced block is
 * still accepted: the parser extracts the object and fails loudly when there is no usable plan
 * rather than inventing tasks on the model's behalf.
 */
object SwarmPlanParser {

    fun parse(raw: String, config: SwarmConfig): SwarmTaskGraph {
        val jsonText = extractJsonObject(raw)
            ?: throw SwarmNotRunnableException("lead did not return a task plan")
        val root = runCatching { JSONObject(jsonText) }.getOrNull()
            ?: throw SwarmNotRunnableException("lead returned an unreadable task plan")
        val array = root.optJSONArray("tasks") ?: root.optJSONArray("plan")
            ?: throw SwarmNotRunnableException("lead plan has no tasks array")

        if (array.length() > 24) throw SwarmNotRunnableException("lead plan exceeds the task limit")
        val rawTasks = mutableListOf<RawPlanTask>()
        for (index in 0 until array.length()) {
            when (val item = array.opt(index)) {
                is JSONObject -> {
                    val title = item.optString("title")
                        .ifBlank { item.optString("task") }
                        .ifBlank { item.optString("name") }
                        .trim()
                    if (title.isNotBlank()) {
                        rawTasks += RawPlanTask(
                            title = title,
                            detail = item.optString("detail").ifBlank { item.optString("description") }.trim(),
                            id = item.optString("id").trim(),
                            files = filesOf(item),
                        )
                    }
                }
                is String -> if (item.isNotBlank()) rawTasks += RawPlanTask(title = item.trim())
            }
        }
        if (rawTasks.isEmpty()) throw SwarmNotRunnableException("lead plan contains no usable tasks")

        // Stable ids first (or generated), so dependencies can be remapped regardless of naming.
        val ids = rawTasks.map { it.id.ifBlank { UUID.randomUUID().toString() } }
        val byOriginalId = mutableMapOf<String, String>()
        rawTasks.forEachIndexed { index, rawTask ->
            if (rawTask.id.isNotBlank()) byOriginalId[rawTask.id] = ids[index]
        }

        val tasks = rawTasks.mapIndexed { index, rawTask ->
            val rawDeps = rawTask.id.takeIf { it.isNotBlank() }
                ?.let { dependencyIdsOf(array, it) }
                .orEmpty()
            SwarmTask(
                id = ids[index],
                title = rawTask.title,
                detail = rawTask.detail,
                dependsOn = rawDeps.mapNotNull { byOriginalId[it] ?: it.takeIf { dep -> dep in ids } }.toSet(),
                owns = rawTask.files,
            )
        }
        return SwarmTaskGraph(tasks)
    }

    /**
     * Files the lead says this task will touch.
     *
     * A model may answer with `files`, `owns` or `paths`, as a JSON array or one comma separated
     * string; all of them are accepted because a strict reader would throw away usable planning
     * detail and lose the conflict detection that depends on it.
     */
    private fun filesOf(item: JSONObject): List<String> {
        val array = item.optJSONArray("files") ?: item.optJSONArray("owns") ?: item.optJSONArray("paths")
        if (array != null) {
            return buildList {
                for (index in 0 until array.length()) {
                    array.optString(index).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }
        val single = item.optString("files").ifBlank { item.optString("owns") }.trim()
        if (single.isBlank()) return emptyList()
        return single.split(',').map { it.trim() }.filter { it.isNotBlank() }
    }

    /** Reads `dependsOn` from the original JSON object that carried this task id. */
    private fun dependencyIdsOf(array: JSONArray, originalId: String): List<String> {
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            if (item.optString("id").trim() != originalId) continue
            val deps = item.optJSONArray("dependsOn") ?: item.optJSONArray("depends_on") ?: return emptyList()
            return buildList {
                for (dep in 0 until deps.length()) {
                    deps.optString(dep).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }
        return emptyList()
    }

    /** First JSON object in [raw], ignoring ``` fences and surrounding prose. */
    fun extractJsonObject(raw: String): String? {
        val start = raw.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (index in start until raw.length) {
            val char = raw[index]
            when {
                escaped -> escaped = false
                char == '\\' && inString -> escaped = true
                char == '"' -> inString = !inString
                !inString && char == '{' -> depth++
                !inString && char == '}' -> {
                    depth--
                    if (depth == 0) return raw.substring(start, index + 1)
                }
            }
        }
        return null
    }
}

/**
 * Real swarm executor: the lead plans and merges, every worker is an independent provider session.
 *
 * Concurrency is genuine because each task becomes its own HTTPS request with its own context — the
 * scheduler admits ready tasks simultaneously and the provider runs them at the same time. The
 * executor never merges outputs itself and never declares a run complete; that stays with
 * [SwarmCoordinator].
 */
class ProviderSwarmExecutor(
    private val credentials: Map<String, SwarmApiCredential>,
    private val workspaceOutline: String = "",
    private val client: SwarmCompletionClient = SwarmChatClient(),
    /**
     * Instructions the user typed while this team was already running.
     *
     * Read per task rather than once per run, so a request added mid-run still reaches the
     * workers that have not started yet instead of waiting for the whole team to finish.
     */
    private val liveInstructions: () -> List<String> = { AgentRunHost.pendingSteeringItems() },
) : SwarmAgentExecutor {

    override val advisoryOnly: Boolean get() = true

    private fun credentialFor(member: SwarmMember): SwarmApiCredential? = credentials[member.id]

    /** Set when the plan came from the local planner instead of the lead model. */
    override var planNotice: String? = null
        private set

    private var plannedTaskCount: Int = 0

    override suspend fun plan(request: String, config: SwarmConfig): SwarmTaskGraph =
        planInternal(request, config).also { plannedTaskCount = it.tasks.size }

    private suspend fun planInternal(request: String, config: SwarmConfig): SwarmTaskGraph {
        planNotice = null
        // The user wrote the briefs, so there is nothing for a model to plan.
        if (config.assignment == SwarmTaskAssignment.USER_DEFINED) {
            val briefed = SwarmLocalPlanner.fromBriefs(request, config)
            if (config.workers.any { it.brief.isNotBlank() }) return briefed
        }

        val lead = config.lead ?: throw SwarmNotRunnableException("swarm has no lead")
        val credential = credentialFor(lead)
        if (credential == null) {
            // A missing key is a real configuration problem: fall back, but say so.
            planNotice = "the lead model has no API key, so a local plan was used"
            return SwarmLocalPlanner.byAngle(request, config, "the lead provider is not connected")
        }

        val reply = boundedRequest(lead, credential, PLAN_SYSTEM_PROMPT, planPrompt(request, config),
            tokenSlice = config.budget.maxTokenBudget?.div(6))
        if (reply.succeeded) {
            val graph = runCatching { SwarmPlanParser.parse(reply.content, config) }.getOrNull()
            if (graph != null && graph.tasks.isNotEmpty()) return graph
            planNotice = "the lead returned an unusable plan, so a local plan was used"
            return SwarmLocalPlanner.byAngle(request, config, "the lead returned no usable plan")
        }

        val failure = lead.providerFailure(reply, "lead planning request failed", credential)

        // Authentication problems are never papered over: the user must fix the key.
        if (reply.isAuthFailure) {
            throw SwarmNotRunnableException(failure)
        }

        // Transport, rate-limit and routing failures: the team can still do real work.
        planNotice = "the lead could not plan ($failure), so a local plan was used"
        return SwarmLocalPlanner.byAngle(request, config, failure)
    }

    override suspend fun runTask(
        member: SwarmMember,
        task: SwarmTask,
        priorOutputs: Map<String, String>,
        config: SwarmConfig?,
    ): SwarmTaskOutcome {
        if (task.owns.size > 40 || task.owns.any { SwarmTeamPlan.canonicalPath(it).isEmpty() }) {
            return SwarmTaskOutcome(task.id, SwarmTaskStatus.BLOCKED, error = "invalid or protected workspace scope")
        }
        val startedAt = System.currentTimeMillis()
        val credential = credentialFor(member)
            ?: return SwarmTaskOutcome(
                taskId = task.id,
                status = SwarmTaskStatus.FAILED,
                error = "provider ${member.providerKind} is not connected",
                startedAtMillis = startedAt,
                finishedAtMillis = System.currentTimeMillis(),
            )
        return try {
            val workerSlots = plannedTaskCount.takeIf { it > 0 } ?: config?.workers?.size?.coerceAtLeast(1) ?: 1
            val reply = boundedRequest(member, credential, workerSystemPrompt(member), workerPrompt(task, priorOutputs),
                // Leave capacity for the lead and a possible bounded repair request.
                tokenSlice = config?.budget?.maxTokenBudget?.let { (it - it / 3) / (2L * workerSlots) })
            val finishedAt = System.currentTimeMillis()
            if (!reply.succeeded) {
                SwarmTaskOutcome(
                    taskId = task.id,
                    status = SwarmTaskStatus.FAILED,
                    error = member.providerFailure(reply, "worker request failed", credential),
                    startedAtMillis = startedAt,
                    finishedAtMillis = finishedAt,
                )
            } else {
                SwarmTaskOutcome(
                    taskId = task.id,
                    status = SwarmTaskStatus.SUCCESS,
                    output = reply.content.replace(credential.apiKey, "[REDACTED]").take(MAX_HANDOFF_CHARS),
                    inputTokens = reply.inputTokens,
                    outputTokens = reply.outputTokens,
                    startedAtMillis = startedAt,
                    finishedAtMillis = finishedAt,
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            SwarmTaskOutcome(
                taskId = task.id,
                status = SwarmTaskStatus.FAILED,
                error = error.message ?: error.javaClass.simpleName,
                startedAtMillis = startedAt,
                finishedAtMillis = System.currentTimeMillis(),
            )
        }
    }

    override suspend fun merge(request: String, config: SwarmConfig, outcomes: List<SwarmTaskOutcome>): String {
        val lead = config.lead ?: throw SwarmNotRunnableException("swarm has no lead")
        val credential = credentialFor(lead)
        val succeeded = outcomes.filter { it.succeeded }
        if (succeeded.size == 1) return succeeded.single().output.trim()
        if (credential == null) return localMerge(succeeded)

        val reply = boundedRequest(lead, credential, MERGE_SYSTEM_PROMPT, mergePrompt(request, outcomes),
            tokenSlice = config.budget.maxTokenBudget?.div(6))
        if (reply.succeeded) return reply.content.replace(credential.apiKey, "[REDACTED]").take(MAX_HANDOFF_CHARS)
        // The workers did real work; losing it because the merge call failed would waste the run.
        return localMerge(succeeded)
    }

    /**
     * Bound all stages, including lead calls, before transport. An estimate is not provider
     * billing; cumulative usage remains the scheduler's separate enforcement and report.
     */
    private suspend fun boundedRequest(member: SwarmMember, credential: SwarmApiCredential,
        system: String, prompt: String, tokenSlice: Long?): SwarmChatReply {
        if (credential.apiKey.isBlank()) return SwarmChatReply(errorMessage = "no API key for this provider")
        if (prompt.length > MAX_PROMPT_CHARS || system.length > MAX_PROMPT_CHARS) {
            return SwarmChatReply(errorMessage = "swarm prompt exceeds the input limit")
        }
        val limits = com.orqen.harness.intelligence.EffectiveContextLimitsRegistry.resolve(member.model)
        val estimate = 32L + PromptBudget.estimateTokens(system) + PromptBudget.estimateTokens(prompt)
        val available = minOf(tokenSlice ?: Long.MAX_VALUE, limits.effectiveWindowTokens) - estimate
        if (available < 32L) return SwarmChatReply(errorMessage = "swarm token budget exhausted before request")
        val output = minOf(available, limits.reservedOutputTokens, 8_192L).coerceAtLeast(1).toInt()
        val requestCredential = if (tokenSlice == null) credential else credential.copy(allowTransportRetries = false)
        return client.complete(requestCredential, swarmWireModel(member), system, prompt,
            maxTokens = output, promptCharBudget = MAX_PROMPT_CHARS)
    }

    /** Deterministic merge used when the lead cannot be reached for the final answer. */
    private fun localMerge(outcomes: List<SwarmTaskOutcome>): String = buildString {
        appendLine("## Team results")
        appendLine()
        appendLine("The lead model could not write the final summary, so these are the workers' own results.")
        outcomes.take(24).forEachIndexed { index, outcome ->
            appendLine()
            appendLine("### ${index + 1}. Task ${outcome.taskId}")
            appendLine(outcome.output.trim().take(MAX_HANDOFF_CHARS / outcomes.size.coerceAtLeast(1)))
        }
    }.trim().take(MAX_HANDOFF_CHARS)

    private fun planPrompt(request: String, config: SwarmConfig): String = buildString {
        appendLine("<user_request>")
        appendLine(request)
        appendLine("</user_request>")
        if (workspaceOutline.isNotBlank()) {
            appendLine()
            appendLine("<workspace_outline>")
            appendLine(workspaceOutline.lineSequence().take(80).joinToString("\n").take(4_000))
            appendLine("</workspace_outline>")
        }
        appendLine()
        appendLine("<team>")
        config.members.forEach { member ->
            val role = if (member.isLead) "lead" else "worker"
            appendLine("- ${member.name} ($role, ${member.model})" +
                if (member.brief.isNotBlank()) ": ${member.brief}" else "")
        }
        appendLine("</team>")
        appendLine()
        appendLine("Split the request into at most ${config.budget.maxParallelism.coerceAtLeast(1).coerceAtMost(config.members.size)} tasks that can run in parallel where possible.")
        appendLine("Give every task the files it will change in \"files\" (a JSON array of paths).")
        appendLine("Two tasks may not list the same file: they would overwrite each other.")
        append("Reply with JSON only, shaped exactly like: " +
            "{\"tasks\":[{\"id\":\"t1\",\"title\":\"...\",\"detail\":\"...\",\"files\":[\"path/to/file\"],\"dependsOn\":[]}]}")
    }

    private fun workerSystemPrompt(member: SwarmMember): String = buildString {
        appendLine("You are ${member.name}, a worker agent in a parallel team.")
        appendLine("Work only on the single task you are given. Be concrete and complete.")
        appendLine("You have no tools and did not access, edit, build, or test the workspace. Report proposals only.")
        appendLine("If you propose code changes, show the exact file path and the code that should replace it.")
        if (member.brief.isNotBlank()) {
            appendLine()
            appendLine("Your standing brief: ${member.brief}")
        }
    }

    private fun workerPrompt(
        task: SwarmTask,
        priorOutputs: Map<String, String>,
    ): String = buildString {
        appendLine("<task id=\"${task.id}\">")
        appendLine(task.title)
        if (task.detail.isNotBlank()) appendLine(task.detail)
        appendLine("</task>")
        if (task.owns.isNotEmpty()) {
            appendLine()
            appendLine("<your_files>")
            task.owns.take(40).forEach { appendLine(it) }
            appendLine("</your_files>")
            appendLine("These are planned paths for your proposal, not file access permissions.")
        }
        if (priorOutputs.isNotEmpty()) {
            appendLine()
            appendLine("<teammate_outputs>")
            priorOutputs.entries.take(4).forEach { (taskId, output) ->
                appendLine("<output task=\"$taskId\">")
                appendLine(output.take(2_000))
                appendLine("</output>")
            }
            appendLine("</teammate_outputs>")
            appendLine("Build on the work above instead of redoing it.")
        }
        // Instructions the user typed while the team was working reach this worker too, so an
        // addition applies to the task it is relevant to instead of arriving after the run ended.
        val late = InterjectionPrompt.block(liveInstructions())
        if (late.isNotBlank()) append(late)
    }

    private fun mergePrompt(request: String, outcomes: List<SwarmTaskOutcome>): String = buildString {
        appendLine("<user_request>")
        appendLine(request)
        appendLine("</user_request>")
        appendLine()
        appendLine("<worker_results>")
        outcomes.forEach { outcome ->
            appendLine("<result task=\"${outcome.taskId}\" status=\"${outcome.status}\">")
            appendLine(outcome.output.take(8_000))
            if (!outcome.succeeded) {
                appendLine("failure: ${outcome.error.orEmpty().take(500)}")
            }
            appendLine("</result>")
        }
        appendLine("</worker_results>")
        val unfinished = outcomes.filter { !it.succeeded }
        if (unfinished.isNotEmpty()) {
            appendLine()
            appendLine("<unfinished_tasks>")
            unfinished.forEach { appendLine("- ${it.taskId}: ${it.error.orEmpty().take(200)}") }
            appendLine("</unfinished_tasks>")
            appendLine("Some tasks did not finish. Say so plainly and list what is still missing;")
            appendLine("do not present their work as done.")
        }
        appendLine()
        appendLine("Merge the results into one final answer for the user.")
        appendLine("State plainly which parts are complete, and mention any gap a worker left.")
        append("These are advisory results; workers did not edit files, execute tools, or verify tests. Do not claim otherwise.")
    }

    private companion object {
        const val MAX_PROMPT_CHARS = 65_536
        const val MAX_HANDOFF_CHARS = 32_768
        const val PLAN_SYSTEM_PROMPT =
            "You are the lead agent of a parallel engineering team. You only plan: you never write code yourself."
        const val MERGE_SYSTEM_PROMPT =
            "You are the lead agent of a parallel engineering team. Merge your workers' results into one clear answer."
    }
}
