package com.orqen.harness.network

import com.orqen.harness.intelligence.OrqenIntelligence

import android.content.Context
import com.orqen.harness.R
import com.orqen.harness.model.ProviderProfile
import com.orqen.harness.model.parseCustomProviderHeaders
import com.orqen.harness.model.ProviderProtocol
import com.orqen.harness.model.selectionId
import com.orqen.harness.model.connectionLabel
import com.orqen.harness.intelligence.TokenEstimator
import com.orqen.harness.intelligence.TurnTelemetry
import com.orqen.harness.intelligence.UsageDataSource
import com.orqen.harness.ui.AppStrings
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class DiscoveredModel(val id: String, val displayName: String = id, val isFree: Boolean = false)

sealed interface ModelDiscoveryResult {
    data class Success(val models: List<DiscoveredModel>, val endpoint: String) : ModelDiscoveryResult
    data class Failure(val message: String, val providerMessage: String? = null) : ModelDiscoveryResult
}

sealed interface ConnectionValidation {
    data class Success(val message: String) : ConnectionValidation
    data class Failure(
        val message: String,
        val providerMessage: String? = null,
        val label: String = "Failed",
    ) : ConnectionValidation
}

data class DiscussionReply(val text: String, val usage: TurnTelemetry? = null)

/**
 * [context] is optional so existing call sites keep compiling; pass the application
 * context to return user-facing messages in the language picked inside the app.
 */
class ProviderApiClient(private val context: Context? = null) {
    private fun text(@androidx.annotation.StringRes id: Int, fallback: String, vararg args: Any): String =
        context?.let { AppStrings.get(it, id, *args) } ?: fallback

    suspend fun discoverModels(
        baseUrl: String,
        apiKey: String,
        protocol: ProviderProtocol,
        customHeaders: Map<String, String> = emptyMap(),
    ): ModelDiscoveryResult = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) {
            return@withContext ModelDiscoveryResult.Failure(text(R.string.rt_api_enter_base_url, "Enter a base URL first."))
        }

        var authError = false
        var lastMessage = text(
            R.string.rt_api_no_model_list,
            "This provider did not expose a model list. You can enter a custom model name.",
        )
        var lastProviderMessage: String? = null
        for (endpoint in modelEndpoints(baseUrl, protocol)) {
            // OpenRouter's complete catalog is public. Fetch it anonymously even when
            // OpenRouter is configured through Custom API so an account-scoped key does
            // not reduce discovery to the models allowed by that key's preferences.
            // The saved key is still used for validation and all inference requests.
            val discoveryKey = if (isOpenRouterCatalogEndpoint(endpoint)) "" else apiKey
            val response = request(endpoint, "GET", discoveryKey, protocol = protocol, customHeaders = customHeaders)
            when {
                response.code == 401 || response.code == 403 -> {
                    authError = true
                    lastProviderMessage = providerErrorMessage(response.body)
                }
                response.code in 200..299 -> {
                    val models = chatCapableModels(ModelResponseParser.parse(response.body, textOnly = isOpenCodeInferenceCatalog(endpoint)), endpoint)
                    if (models.isNotEmpty()) return@withContext ModelDiscoveryResult.Success(models, endpoint)
                    lastMessage = text(
                        R.string.rt_api_empty_model_list,
                        "The provider replied, but its model list was empty or unsupported.",
                    )
                }
                response.code > 0 && response.code != 404 -> {
                    lastMessage = friendlyHttpError(response.code)
                    lastProviderMessage = providerErrorMessage(response.body)
                }
                response.error != null -> lastMessage = response.error
            }
        }
        ModelDiscoveryResult.Failure(
            if (authError) {
                text(R.string.rt_api_check_saved_key, "Check the saved API key, then try refreshing again.")
            } else {
                lastMessage
            },
            lastProviderMessage,
        )
    }

    /** One explicit configured route only. A Custom key never follows a redirect or guessed base path. */
    internal suspend fun probeCustomGateway(
        baseUrl: String, model: String, apiKey: String, protocol: ProviderProtocol,
        customHeaders: Map<String, String>, modelsOnly: Boolean,
    ): CustomGatewayProbe = withContext(Dispatchers.IO) {
        val route = resolveProviderTextRoute(baseUrl, protocol, model)
        val target = if (modelsOnly) customModelsEndpoint(route.baseUrl, route.protocol)
            else messagesEndpoint(route.baseUrl, route.protocol)
        val body = if (modelsOnly) null else validationBody(route.model, route.protocol, "", true)
        val response = request(target, if (modelsOnly) "GET" else "POST", apiKey, body, route.protocol,
            readTimeoutMs = if (modelsOnly) 18_000 else 45_000, customHeaders = customHeaders)
        if (response.code == 0) {
            return@withContext CustomGatewayProbe.Failure(response.transportIssue ?: GatewayProblem.NETWORK)
        }
        if (response.code !in 200..299) {
            return@withContext CustomGatewayProbe.Failure(
                customGatewayFailure(response.code, response.body, modelsOnly), response.code)
        }
        if (!modelsOnly) {
            return@withContext if (recognizesCompletion(response.body, route.protocol)) CustomGatewayProbe.Connected
                else CustomGatewayProbe.Failure(GatewayProblem.UNEXPECTED_RESPONSE, response.code)
        }
        val models = chatCapableModels(
            ModelResponseParser.parse(response.body, textOnly = isOpenCodeInferenceCatalog(target)), target
        )
        if (models.isEmpty()) CustomGatewayProbe.Failure(GatewayProblem.EMPTY_MODELS, response.code)
        else CustomGatewayProbe.Models(models.distinctBy(DiscoveredModel::id))
    }

    internal fun customModelsEndpoint(baseUrl: String, protocol: ProviderProtocol): String {
        val root = baseUrl.trim().trimEnd('/')
        return when (protocol) {
            ProviderProtocol.OPENAI_CHAT, ProviderProtocol.OPENAI_RESPONSES, ProviderProtocol.OPENROUTER -> "$root/models"
            else -> messagesEndpoint(root, protocol).removeSuffix("/messages") + "/models"
        }
    }

    /**
     * NVIDIA's /models lists embedding, reranking, image, speech and safety models alongside chat
     * models, but the coding agents can only use /chat/completions. Hide the ones that cannot work.
     */
    private fun chatCapableModels(models: List<DiscoveredModel>, endpoint: String): List<DiscoveredModel> {
        if (!endpoint.contains("integrate.api.nvidia.com")) return models
        val chat = models.filterNot { model ->
            val id = model.id.lowercase()
            NON_CHAT_NVIDIA_MODEL_MARKERS.any { it in id }
        }
        return chat.ifEmpty { models }
    }

    suspend fun validate(
        baseUrl: String,
        model: String,
        apiKey: String,
        protocol: ProviderProtocol,
        discoveredModels: List<DiscoveredModel>,
        openRouterProviderOrder: String = "",
        openRouterAllowFallbacks: Boolean = true,
        customHeaders: Map<String, String> = emptyMap(),
    ): ConnectionValidation = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank() || model.isBlank()) {
            return@withContext ConnectionValidation.Failure(text(R.string.rt_api_required_fields, "Base URL, model, and API key are required."))
        }
        val route = resolveProviderTextRoute(baseUrl, protocol, model)
        val wireProtocol = route.protocol
        val endpoint = messagesEndpoint(route.baseUrl, wireProtocol)
        val body = validationBody(route.model, wireProtocol, openRouterProviderOrder, openRouterAllowFallbacks)
        // Gateways may need to cold-start a model before returning the first token.
        // A ten-second validation timeout produced false "network" failures even
        // though discovery and the endpoint itself were healthy.
        val response = request(endpoint, "POST", apiKey, body, wireProtocol, readTimeoutMs = 45_000, customHeaders = customHeaders)
        when {
            response.code in 200..299 -> ConnectionValidation.Success(text(R.string.rt_api_connection_verified, "Connection verified."))
            response.code == 401 || response.code == 403 -> ConnectionValidation.Failure(
                text(R.string.rt_api_check_key, "Check this API key or select another saved key."),
                providerErrorMessage(response.body),
                text(R.string.rt_api_label_rejected, "Rejected"),
            )
            response.code == 404 -> ConnectionValidation.Failure(
                text(R.string.rt_api_check_base_url, "Check the Base URL and selected gateway protocol."),
                providerErrorMessage(response.body),
                text(R.string.rt_api_label_endpoint_error, "Endpoint error"),
            )
            response.code == 400 && response.body.contains("model", ignoreCase = true) ->
                ConnectionValidation.Failure(
                    text(R.string.rt_api_refresh_models, "Refresh the model list or select a different model."),
                    providerErrorMessage(response.body),
                    text(R.string.rt_api_label_model_error, "Model error"),
                )
            response.code == 429 -> ConnectionValidation.Failure(
                text(R.string.rt_api_rate_limited_retry, "Wait a moment, then retry or use another API key."),
                providerErrorMessage(response.body),
                text(R.string.rt_api_label_rate_limited, "Rate limited"),
            )
            response.code in 500..599 -> ConnectionValidation.Failure(
                text(R.string.rt_api_provider_unavailable, "The provider is temporarily unavailable. Try again shortly."),
                providerErrorMessage(response.body),
                text(R.string.rt_api_label_provider_error, "Provider error"),
            )
            response.code > 0 -> ConnectionValidation.Failure(
                text(R.string.rt_api_review_settings, "Review the model, protocol, and endpoint settings."),
                providerErrorMessage(response.body),
                text(R.string.rt_api_label_request_failed, "Request failed"),
            )
            response.error?.contains("timeout", ignoreCase = true) == true ||
                response.error?.contains("timed out", ignoreCase = true) == true ->
                ConnectionValidation.Failure(
                    text(R.string.rt_api_check_connection, "Check your connection and try again."),
                    response.error,
                    text(R.string.rt_api_label_timed_out, "Timed out"),
                )
            else -> ConnectionValidation.Failure(
                text(R.string.rt_api_check_internet, "Check your internet connection and provider settings."),
                response.error,
                text(R.string.rt_api_label_network_error, "Network error"),
            )
        }
    }

    /** Text-only completion. The request contains no tool declarations or runtime session. */
    suspend fun discuss(
        profile: ProviderProfile, protocol: ProviderProtocol, key: String, prompt: String, replyLanguage: String = "",
        allowMemoryCapture: Boolean = false, maxReplyTokens: Int = 2048, jpegDataUrl: String? = null,
    ): DiscussionReply = withContext(Dispatchers.IO) {
            val route = resolveProviderTextRoute(profile.resolvedBaseUrl, protocol, profile.model)
            val wireProtocol = route.protocol
            val headers = parseCustomProviderHeaders(profile.customHeaders)
                ?: return@withContext DiscussionReply(text(R.string.provider_custom_headers_invalid, "Invalid custom headers"))
            val body = discussionBody(profile, wireProtocol, prompt, replyLanguage, route.model, allowMemoryCapture)
            if (jpegDataUrl != null) {
                if (wireProtocol == ProviderProtocol.CLAUDE_LOGIN)
                    return@withContext DiscussionReply(text(R.string.call_image_unavailable, "Image inspection is unavailable for this provider."))
                appendDiscussionImage(body, wireProtocol, prompt, jpegDataUrl)
            }
            if (maxReplyTokens != 2048) body.put(
                if (wireProtocol == ProviderProtocol.OPENAI_RESPONSES) "max_output_tokens" else "max_tokens",
                maxReplyTokens.coerceIn(128, 2048),
            )
            val sent = body.toString()
            val started = System.nanoTime()
            val response = request(messagesEndpoint(route.baseUrl, wireProtocol), "POST", key,
                sent, wireProtocol, readTimeoutMs = 90000, customHeaders = headers)
            if (response.code !in 200..299) return@withContext DiscussionReply(response.error ?: friendlyHttpError(response.code))
            val json = runCatching { JSONObject(response.body) }.getOrNull()
            if (json != null && ManagedToolProtocol.hitOutputLimit(wireProtocol, json)) {
                return@withContext DiscussionReply(text(R.string.discussion_cut_off, "The provider cut off this reply. No files were changed. Ask for a short recommendation, or ask Orqen to create the files."))
            }
            fun parts(items: JSONArray?): String = (0 until (items?.length() ?: 0)).mapNotNull {
                items?.optJSONObject(it)?.optString("text")?.takeIf(String::isNotBlank)
            }.joinToString("\n")
            val answer = when (wireProtocol) {
                ProviderProtocol.OPENAI_CHAT, ProviderProtocol.OPENROUTER -> json?.optJSONArray("choices")?.optJSONObject(0)
                    ?.optJSONObject("message")?.optString("content")
                ProviderProtocol.OPENAI_RESPONSES -> json?.optJSONArray("output")?.let { items ->
                    (0 until items.length()).joinToString("\n") { parts(items.optJSONObject(it)?.optJSONArray("content")) }
                }
                else -> parts(json?.optJSONArray("content"))
            }
            val visibleAnswer = answer?.takeIf(String::isNotBlank)
                ?: return@withContext DiscussionReply(text(R.string.discussion_unavailable, "No text reply available"))
            DiscussionReply(visibleAnswer, discussionUsage(
                wireProtocol, json?.optJSONObject("usage"), profile.kind.title,
                json?.optString("model").orEmpty().ifBlank { route.model }, sent, visibleAnswer,
                (System.nanoTime() - started) / 1_000_000L,
            ))
        }

    /** Absent cache fields do not imply a miss; zero counts only when it was sent. */
    internal fun hasProviderCacheUsage(protocol: ProviderProtocol, usage: JSONObject?): Boolean {
        fun present(value: Any?) = (value as? Number)?.toLong()?.let { it >= 0L } == true
        return when (protocol) {
            ProviderProtocol.OPENAI_CHAT, ProviderProtocol.OPENROUTER ->
                present(usage?.optJSONObject("prompt_tokens_details")?.opt("cached_tokens"))
            ProviderProtocol.OPENAI_RESPONSES ->
                present(usage?.optJSONObject("input_tokens_details")?.opt("cached_tokens"))
            else -> present(usage?.opt("cache_read_input_tokens"))
        }
    }

    internal fun discussionUsage(
        protocol: ProviderProtocol, usage: JSONObject?, provider: String, model: String,
        requestText: String, answer: String, durationMs: Long,
    ): TurnTelemetry {
        val openAiChat = protocol == ProviderProtocol.OPENAI_CHAT || protocol == ProviderProtocol.OPENROUTER
        val openAiStyle = openAiChat || protocol == ProviderProtocol.OPENAI_RESPONSES
        val inputKey = if (openAiChat) "prompt_tokens" else "input_tokens"
        val outputKey = if (openAiChat) "completion_tokens" else "output_tokens"
        val input = (usage?.opt(inputKey) as? Number)?.toLong()?.takeIf { it >= 0L }
        val output = (usage?.opt(outputKey) as? Number)?.toLong()?.takeIf { it >= 0L }
        val measured = input != null && output != null
        fun count(value: Any?): Long? = (value as? Number)?.toLong()?.takeIf { it >= 0L }
        val cached = if (!measured) 0L else if (openAiStyle) {
            count(usage?.optJSONObject("${inputKey}_details")?.opt("cached_tokens"))?.coerceAtMost(requireNotNull(input)) ?: 0L
        } else count(usage?.opt("cache_read_input_tokens")) ?: 0L
        val written = if (measured && !openAiStyle) count(usage?.opt("cache_creation_input_tokens")) ?: 0L else 0L
        val reasoning = if (measured && openAiStyle)
            count(usage?.optJSONObject("${outputKey}_details")?.opt("reasoning_tokens"))
                ?.coerceAtMost(requireNotNull(output)) ?: 0L else 0L
        return TurnTelemetry(
            turnId = UUID.randomUUID().toString(), provider = provider, model = model,
            inputTokens = if (measured) requireNotNull(input) - if (openAiStyle) cached else 0L
                else TokenEstimator.estimate(requestText).toLong(),
            outputTokens = if (measured) requireNotNull(output) else TokenEstimator.estimate(answer).toLong(),
            reasoningTokens = reasoning, cacheReadTokens = cached, cacheWriteTokens = written,
            requestCount = 1, durationMs = durationMs.coerceAtLeast(0L),
            dataSource = if (measured) UsageDataSource.PROVIDER_REPORTED else UsageDataSource.LOCAL_ESTIMATE,
        )
    }

    internal fun discussionBody(
        profile: ProviderProfile, protocol: ProviderProtocol, prompt: String, replyLanguage: String, model: String = profile.model,
        allowMemoryCapture: Boolean = false,
    ): JSONObject {
        val instructions = buildString {
            append("This response cannot use tools. Never claim a file was changed or a test ran. " +
                "Do not mention switching modes, enabling permissions, or entering a magic phrase: there is no chat mode that the user needs to switch. " +
                "If the scope is unclear, give one concrete recommendation or ask one brief question. ")
            append(com.orqen.harness.ui.ProjectChatProse.INSTRUCTION)
            com.orqen.harness.runtime.AiReplyLanguage.directiveFor(replyLanguage)?.let {
                append("\n\n")
                append(it)
            }
            if (allowMemoryCapture) append("\n\n").append(com.orqen.harness.data.AutomaticMemory.instruction)
        }
        val userMessage = JSONObject().put("role", "user").put("content", prompt)
        val body = JSONObject().put("model", model)
        when (protocol) {
            ProviderProtocol.OPENAI_RESPONSES -> body.put("instructions", instructions)
                .put("input", prompt).put("max_output_tokens", 2048)
            ProviderProtocol.OPENAI_CHAT, ProviderProtocol.OPENROUTER -> {
                body.put("messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", instructions))
                    .put(userMessage)).put("max_tokens", 2048)
                if (protocol == ProviderProtocol.OPENROUTER && profile.openRouterProviders.isNotEmpty()) {
                    body.put("provider", JSONObject().put("order", JSONArray(profile.openRouterProviders))
                        .put("allow_fallbacks", profile.openRouterAllowFallbacks))
                }
            }
            else -> body.put("system", instructions).put("messages", JSONArray().put(userMessage))
                .put("max_tokens", 2048)
        }
        return body
    }

    private fun request(
        endpoint: String,
        method: String,
        apiKey: String,
        body: String? = null,
        protocol: ProviderProtocol,
        connectTimeoutMs: Int = 12_000,
        readTimeoutMs: Int = 20_000,
        customHeaders: Map<String, String> = emptyMap(),
        onConnection: (HttpURLConnection) -> Unit = {},
    ): HttpResult {
        if (!LocalNetwork.isPlainHttpAllowed(endpoint)) {
            return HttpResult(0, "", text(R.string.rt_api_http_public, "Plain http:// is only allowed for local network addresses. Use https:// for this server."))
        }
        return runCatching {
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                instanceFollowRedirects = false // Never forward provider credentials to a redirect target.
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json")
                if (apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
                providerIdentityHeaders(endpoint, UUID.randomUUID().toString())
                    .forEach { (name, value) -> setRequestProperty(name, value) }
                if (protocol != ProviderProtocol.OPENROUTER && protocol != ProviderProtocol.OPENAI_CHAT &&
                    protocol != ProviderProtocol.OPENAI_RESPONSES
                ) {
                    setRequestProperty("anthropic-version", "2023-06-01")
                    if (apiKey.isNotBlank()) setRequestProperty("x-api-key", apiKey)
                }
                if (customHeaders.isNotEmpty()) {
                    instanceFollowRedirects = false
                    customHeaders.forEach(::setRequestProperty)
                }
                if (body != null) doOutput = true
            }
            try {
            onConnection(connection)
            if (body != null) connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.bufferedReader()?.use { reader ->
                buildString {
                    val buffer = CharArray(8 * 1024)
                    while (length < MAX_PROVIDER_RESPONSE_CHARS) {
                        val count = reader.read(buffer, 0, minOf(buffer.size, MAX_PROVIDER_RESPONSE_CHARS - length))
                        if (count <= 0) break
                        append(buffer, 0, count)
                    }
                }
            }.orEmpty()
            HttpResult(code, responseBody, retryAfter = connection.getHeaderField("Retry-After"))
            } finally { connection.disconnect() }
        }.getOrElse { failure ->
            val issue = when (failure) {
                is java.net.SocketTimeoutException -> GatewayProblem.TIMEOUT
                is java.net.UnknownHostException -> GatewayProblem.DNS
                is javax.net.ssl.SSLException -> GatewayProblem.TLS
                else -> GatewayProblem.NETWORK
            }
            HttpResult(0, "", failure.message ?: text(R.string.rt_api_network_failed, "Network connection failed"),
                transportIssue = issue)
        }
    }

    private val managedTokenCounts = ManagedTokenCountCache()

    private val managedCacheSamples = object : LinkedHashMap<String, ManagedCacheEconomics.Sample>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ManagedCacheEconomics.Sample>) = size > 64
    }

    /** App-mediated coding transport. This can request tool proposals, never execute them. */
    internal suspend fun managedChat(
        profile: ProviderProfile, baseUrl: String, model: String, key: String,
        messages: JSONArray, tools: JSONArray, sessionId: String,
        protocol: ProviderProtocol = ProviderProtocol.OPENAI_CHAT,
        contextLimits: com.orqen.harness.intelligence.EffectiveContextLimits? = null,
        telemetrySessionKey: String = "",
        responseDeadlineMillis: Long = 100_000L,
    ): JSONObject = withContext(Dispatchers.IO) {
        val endpoint = messagesEndpoint(baseUrl, protocol)
        val providerLabel = profile.connectionLabel.take(120)
        val providerSelection = profile.selectionId
        val headers = parseCustomProviderHeaders(profile.customHeaders) ?: error("Invalid provider headers.")
        val limits = contextLimits ?: com.orqen.harness.intelligence.EffectiveContextLimitsRegistry.resolve(
            model, profile.kind.name, chatKey = ""
        )
        val price = com.orqen.harness.intelligence.CustomModelPricing.read(context, profile.copy(model = model))
        val cacheScope = com.orqen.harness.intelligence.ContextIntelligence.hash(
            JSONArray(listOf(sessionId, endpoint, profile.customProfileId.orEmpty(), model, protocol.name)).toString())
        val cacheSample = if (sessionId.isBlank()) null else synchronized(managedCacheSamples) {
            managedCacheSamples[cacheScope]?.reusable(System.nanoTime())
        }
        val countedRequest = ManagedRequestContext.prepareCounted(endpoint, model, protocol, messages, tools, limits,
            cacheSample = cacheSample, pricing = price,
            counter = { requestBody ->
                val counterWire = requestBody.toString()
                managedTokenCounts.count(sessionId, endpoint, counterWire) {
                    withTimeoutOrNull(3_500L) {
                        val count = ManagedProviderDeadline.await { register ->
                            request("$endpoint/input_tokens", "POST", key, counterWire, protocol,
                                connectTimeoutMs = 2_500, readTimeoutMs = 3_000, customHeaders = headers,
                                onConnection = { connection -> register(java.io.Closeable { connection.disconnect() }) })
                        }
                        if (count.code in 200..299) runCatching {
                            (JSONObject(count.body).opt("input_tokens") as? Number)?.toLong()?.takeIf { it >= 0L }
                        }.getOrNull() else null
                    }
                }
            },
        ) { body ->
            if (protocol == ProviderProtocol.OPENAI_CHAT && profile.openRouterProviders.isNotEmpty() && profile.kind.name == "LLM_ROUTER") {
                body.put("provider", JSONObject().put("order", JSONArray(profile.openRouterProviders))
                    .put("allow_fallbacks", profile.openRouterAllowFallbacks))
            }
        }
        val prepared = countedRequest.request
        val wire = prepared.body.toString()
        val counted = countedRequest.preflightInput
        if (prepared.exceeds(limits, counted)) throw ManagedContextLimit()
        val startNanos = System.nanoTime()
        val deadline = responseDeadlineMillis.coerceIn(100_000L, 180_000L)
        val result = withTimeoutOrNull(deadline) {
            ManagedProviderDeadline.await { register ->
                request(endpoint, "POST", key, wire, protocol,
                    readTimeoutMs = (deadline - 10_000L).toInt(), customHeaders = headers + openCodeGoHeaders(endpoint, sessionId),
                    onConnection = { connection -> register(java.io.Closeable { connection.disconnect() }) })
            }
        } ?: throw ManagedProviderFailure.forStatus(0)
        if (result.code !in 200..299) {
            if (telemetrySessionKey.isNotBlank()) OrqenIntelligence.telemetry.recordApiRequest(
                sessionKey = telemetrySessionKey, provider = providerLabel, model = model,
                providerSelectionId = providerSelection,
                httpStatus = result.code, dataSource = UsageDataSource.LOCAL_ESTIMATE,
                durationMs = (System.nanoTime() - startNanos) / 1_000_000L,
                catalogEstimateAllowed = false,
            )
            throw ManagedProviderFailure.forStatus(result.code, parseRetryAfter(result.retryAfter), result.body)
        }
        try {
            val raw = JSONObject(result.body)
            val providerUsage = raw.optJSONObject("usage")
            val measured = if (providerUsage != null || telemetrySessionKey.isNotBlank()) {
                discussionUsage(protocol, providerUsage, providerLabel,
                    model, wire, raw.optJSONArray("output")?.toString().orEmpty(),
                    (System.nanoTime() - startNanos) / 1_000_000L)
            } else null
            // A preflight count is not reported usage of an actual generation.
            val providerReported = measured?.dataSource == UsageDataSource.PROVIDER_REPORTED
            val cacheReported = providerReported && hasProviderCacheUsage(protocol, providerUsage)
            if (sessionId.isNotBlank()) synchronized(managedCacheSamples) {
                if (cacheReported && measured != null) managedCacheSamples[cacheScope] = ManagedCacheEconomics.Sample(
                    measured.totalPromptTokens, measured.cacheReadTokens, System.nanoTime(),
                ) else managedCacheSamples.remove(cacheScope)
            }
            val outputEstimate by lazy { ManagedRequestContext.estimatedOutput(protocol, raw).toLong() }
            val processedTokens = if (providerReported && measured != null) {
                // Cache and reasoning are not billed the same as other tokens. Count processed
                // input (including cached input) and output exactly once for the compaction watermark.
                listOf(measured.inputTokens, measured.cacheReadTokens, measured.cacheWriteTokens,
                    measured.outputTokens).sumOf { it.coerceIn(0L, Int.MAX_VALUE.toLong()) }
            } else {
                val conservativeOutput = if (ManagedToolProtocol.hitOutputLimit(protocol, raw)) {
                    maxOf(outputEstimate, prepared.body.optLong("max_tokens"), prepared.body.optLong("max_output_tokens"))
                } else outputEstimate
                prepared.estimatedInput.toLong() + conservativeOutput
            }
            if (telemetrySessionKey.isNotBlank() && measured != null) {
                val usageNotes = buildList {
                    if (prepared.compacted) add("Managed context compacted")
                    counted?.let { add("Provider input preflight: $it (not generation usage)") }
                }.joinToString("; ").ifBlank { null }
                com.orqen.harness.intelligence.OrqenIntelligence.telemetry.recordApiRequest(
                    sessionKey = telemetrySessionKey, provider = providerLabel, model = model,
                    providerSelectionId = providerSelection,
                    httpStatus = result.code, inputTokens = if (providerReported)
                        measured.inputTokens else prepared.estimatedInput.toLong(),
                    outputTokens = if (providerReported) measured.outputTokens
                        else outputEstimate,
                    reasoningTokens = measured.reasoningTokens,
                    cacheReadTokens = measured.cacheReadTokens, cacheWriteTokens = measured.cacheWriteTokens,
                    dataSource = measured.dataSource, durationMs = measured.durationMs,
                    sanitizedNote = usageNotes,
                    cacheReported = cacheReported,
                    catalogEstimateAllowed = profile.kind.name !in setOf("CUSTOM", "LLM_ROUTER"),
                    configuredEstimateUsd = price?.estimate(measured, cacheReported),
                )
            }
            ManagedToolProtocol.response(protocol, raw).also {
                if (!it.optBoolean("_orqen_output_limited") && it.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message") == null) {
                    throw ManagedProviderFailure.invalidReply()
                }
                it.put(com.orqen.harness.runtime.ManagedWorkloadBudget.REPLY_USAGE, processedTokens)
            }
        } catch (_: org.json.JSONException) {
            throw ManagedProviderFailure.invalidReply()
        }
    }

    internal fun modelEndpoints(baseUrl: String, protocol: ProviderProtocol): List<String> {
        val base = baseUrl.trim().trimEnd('/')
        val withoutAnthropic = base.removeSuffix("/anthropic")
        val candidates = when (protocol) {
            ProviderProtocol.OPENROUTER -> listOf("$base/v1/models")
            ProviderProtocol.OPENAI_CHAT, ProviderProtocol.OPENAI_RESPONSES -> listOf("$base/models")
            else -> listOf("$base/v1/models", "$base/models", "$withoutAnthropic/models", "$withoutAnthropic/v1/models")
        }
        val openCodeCatalog = openCodeInferenceRoot(base)?.let { "$it/v1/models" }
        return openCodeCatalog?.let(::listOf) ?: candidates.distinct()
    }

    internal fun messagesEndpoint(baseUrl: String, protocol: ProviderProtocol): String {
        val base = baseUrl.trim().trimEnd('/')
        return when (protocol) {
            ProviderProtocol.OPENROUTER -> "$base/v1/messages"
            ProviderProtocol.OPENAI_CHAT -> if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
            ProviderProtocol.OPENAI_RESPONSES -> if (base.endsWith("/responses")) base else "$base/responses"
            else -> when {
                base.endsWith("/messages") -> base
                base.endsWith("/v1") -> "$base/messages"
                else -> "$base/v1/messages"
            }
        }
    }

    private fun isOpenRouterCatalogEndpoint(endpoint: String): Boolean = runCatching {
        val url = URL(endpoint)
        url.host.equals("openrouter.ai", ignoreCase = true) &&
            url.path.trimEnd('/').endsWith("/models")
    }.getOrDefault(false)

    internal fun validationBody(
        model: String,
        protocol: ProviderProtocol,
        openRouterProviderOrder: String = "",
        openRouterAllowFallbacks: Boolean = true,
    ): String = when (protocol) {
        ProviderProtocol.OPENAI_RESPONSES -> JSONObject()
            .put("model", model)
            .put(
                "input",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put(
                            "content",
                            JSONArray().put(
                                JSONObject()
                                    .put("type", "input_text")
                                    .put("text", "Hello, reply with 1 word."),
                            ),
                        ),
                ),
            )
            .toString()
        ProviderProtocol.OPENAI_CHAT -> JSONObject()
            .put("model", model)
            .put("max_tokens", VALIDATION_MAX_TOKENS)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Reply OK")))
            .toString()
        else -> JSONObject()
            .put("model", model)
            .put("max_tokens", VALIDATION_MAX_TOKENS)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Reply OK")))
            .also { body ->
                val providers = openRouterProviderOrder.split(',')
                    .map(String::trim)
                    .filter(String::isNotBlank)
                    .distinct()
                if (protocol == ProviderProtocol.OPENROUTER && providers.isNotEmpty()) {
                    body.put(
                        "provider",
                        JSONObject()
                            .put("order", JSONArray(providers))
                            .put("allow_fallbacks", openRouterAllowFallbacks),
                    )
                }
            }
            .toString()
    }

    private fun friendlyHttpError(code: Int): String = when (code) {
        429 -> text(R.string.rt_api_rate_limit_reached, "The provider rate limit was reached. Wait a moment and try again.")
        in 500..599 -> text(R.string.rt_api_unavailable_http, "The provider is temporarily unavailable (HTTP $code).", code)
        else -> text(R.string.rt_api_http_error, "The provider returned HTTP $code. Check the URL and account access.", code)
    }

    internal fun providerErrorMessage(body: String): String? {
        if (body.isBlank()) return null
        val extracted = runCatching {
            val root = JSONObject(body)
            when (val error = root.opt("error")) {
                is JSONObject -> error.optString("message").ifBlank { error.optString("detail") }
                is String -> error
                else -> root.optString("message").ifBlank { root.optString("detail") }
            }
        }.getOrNull().orEmpty()
        if (extracted.isBlank()) return null
        return extracted
            .replace(Regex("(?i)bearer\\s+\\S+"), "Bearer ••••")
            .replace(Regex("(?i)sk-[a-z0-9_-]{8,}"), "sk-••••")
            .replace(Regex("(?i)oc_sk_[a-z0-9_-]{8,}"), "oc_sk_••••")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(280)
    }

    private fun parseRetryAfter(value: String?): Long? {
        val header = value?.trim()?.takeIf { it.isNotEmpty() && it.length <= 80 } ?: return null
        header.toLongOrNull()?.let { seconds ->
            return seconds.takeIf { it >= 0 }?.coerceAtMost(Long.MAX_VALUE / 1000L)?.times(1000L)
        }
        return runCatching {
            val date = java.time.ZonedDateTime.parse(header, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
            (date.toInstant().toEpochMilli() - System.currentTimeMillis()).coerceAtLeast(0L)
        }.getOrNull()
    }

    private data class HttpResult(val code: Int, val body: String, val error: String? = null,
        val retryAfter: String? = null, val transportIssue: GatewayProblem? = null)

    private companion object {
        // Some OpenAI-compatible providers reject values below three. Eight remains
        // small while working across OpenAI chat, Anthropic-compatible and router APIs.
        const val VALIDATION_MAX_TOKENS = 8
        const val MAX_PROVIDER_RESPONSE_CHARS = 2 * 1024 * 1024
        val NON_CHAT_NVIDIA_MODEL_MARKERS = listOf(
            "embed", "rerank", "retriever", "flux", "sdxl", "stable-diffusion",
            "parakeet", "whisper", "canary", "riva", "tts", "asr", "ocdrnet", "paddleocr",
            "nemoretriever", "clip", "deplot", "kosmos", "cosmos-predict", "guard",
            "reward", "video-detector", "nemotron-parse",
        )
    }
}

object ModelResponseParser {
    fun parse(json: String, textOnly: Boolean = false): List<DiscoveredModel> = runCatching {
        val trimmed = json.trim()
        val array = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            else -> {
                val root = JSONObject(trimmed)
                root.optJSONArray("data") ?: root.optJSONArray("models") ?: JSONArray()
            }
        }
        buildList {
            for (index in 0 until array.length()) {
                when (val item = array.opt(index)) {
                    is String -> add(DiscoveredModel(item))
                    is JSONObject -> {
                        // OpenCode also lists its embedding, image and decision models here.
                        if (textOnly && item.optString("type", "chat") != "chat") continue
                        val id = item.optString("id").ifBlank { item.optString("name") }
                        if (id.isNotBlank()) {
                            val label = item.optString("display_name").ifBlank { item.optString("displayName") }.ifBlank { id }
                            val pricing = item.optJSONObject("pricing")
                            val free = id.endsWith(":free", ignoreCase = true) || pricing?.let {
                                listOf("prompt", "completion", "request").all { field ->
                                    it.optString(field, "0").toDoubleOrNull() == 0.0
                                }
                            } == true
                            add(DiscoveredModel(id, label, free))
                        }
                    }
                }
            }
        }.distinctBy { it.id }.sortedWith(compareByDescending<DiscoveredModel> { it.isFree }.thenBy { it.displayName.lowercase() })
    }.getOrDefault(emptyList())
}

/** Only known public OpenCode inference paths are normalized. A Console connection
 * under /inference/custom/<id>, or any other host, keeps its complete saved URL. */
private val openCodePublicPath = Regex(
    "^/inference(/go)?(?:/(?:openai|anthropic))?(?:/v1)?(?:/(?:chat/completions|responses|messages))?$",
)
internal fun openCodeInferenceRoot(baseUrl: String): String? {
    val uri = runCatching { java.net.URI(baseUrl.trim()) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true) || !uri.host.equals("opencode.ai", ignoreCase = true) ||
        uri.port !in listOf(-1, 443) || uri.userInfo != null || uri.rawQuery != null || uri.rawFragment != null
    ) return null
    val path = uri.rawPath.orEmpty().trimEnd('/')
    if (path == "/zen" || path == "/zen/v1" || path in setOf("/zen/v1/chat/completions", "/zen/v1/responses", "/zen/v1/messages"))
        return "https://opencode.ai/inference"
    val match = openCodePublicPath.matchEntire(path) ?: return null
    return "https://opencode.ai/inference${match.groupValues[1]}"
}

internal data class ProviderTextRoute(val baseUrl: String, val protocol: ProviderProtocol, val model: String)

internal fun resolveProviderTextRoute(
    baseUrl: String,
    protocol: ProviderProtocol,
    model: String,
): ProviderTextRoute {
    val root = openCodeInferenceRoot(baseUrl) ?: return ProviderTextRoute(baseUrl, protocol, model)
    val go = root.endsWith("/go")
    val modelId = if (go) model.trim().removePrefix("opencode-go/")
        else model.trim().removePrefix("opencode/").removePrefix("opencode-zen/")
    val path = java.net.URI(baseUrl.trim()).rawPath.trimEnd('/')
    // Use the documented native route for the reported DeepSeek model. Do not
    // replace it, change Go vs Console, or infer an entitlement from a 404.
    val wire = when {
        modelId == "deepseek-v4.1-flash" -> ProviderProtocol.OPENAI_CHAT
        path.endsWith("/chat/completions") -> ProviderProtocol.OPENAI_CHAT
        path.endsWith("/responses") -> ProviderProtocol.OPENAI_RESPONSES
        path.endsWith("/messages") || path.contains("/anthropic") -> ProviderProtocol.ANTHROPIC_GATEWAY
        path.contains("/openai") && protocol != ProviderProtocol.OPENAI_RESPONSES -> ProviderProtocol.OPENAI_CHAT
        else -> protocol
    }
    val providerPath = if (wire == ProviderProtocol.OPENAI_CHAT || wire == ProviderProtocol.OPENAI_RESPONSES) "openai" else "anthropic"
    return ProviderTextRoute("$root/$providerPath/v1", wire, modelId)
}

private fun isOpenCodeInferenceCatalog(endpoint: String): Boolean =
    endpoint == "https://opencode.ai/inference/v1/models" || endpoint == "https://opencode.ai/inference/go/v1/models"

/** OpenCode Go lives under /inference/go/; OpenCode Zen shares the host but not this path. */
internal fun isOpenCodeGoEndpoint(endpoint: String): Boolean =
    endpoint.startsWith("https://opencode.ai/inference/go/", ignoreCase = true)

/**
 * OpenCode Go requires a session id on every inference call. The catalog is public,
 * but sending the same identifying headers there is harmless and keeps one code path.
 */
internal fun openCodeGoHeaders(endpoint: String, sessionId: String): Map<String, String> =
    if (!isOpenCodeGoEndpoint(endpoint)) {
        emptyMap()
    } else {
        mapOf(
            "User-Agent" to "Orqen/${com.orqen.harness.BuildConfig.VERSION_NAME}",
            "x-opencode-session" to sessionId,
        )
    }

/**
 * Session id OpenCode accepts: `ses_` plus url-safe characters only.
 *
 * The id must stay stable for a conversation so OpenCode keeps routing and prompt caching warm,
 * and it must differ between independent sessions so parallel workers never share routing state.
 */
internal fun openCodeSessionId(seed: String): String =
    "ses_" + seed.filter { it.isLetterOrDigit() }.ifBlank { "orqen" }

/** OpenCode Zen identifies the client, not a conversation, so it keeps the `opencode/` agent. */
internal fun openCodeZenHeaders(endpoint: String, seed: String): Map<String, String> =
    if (!endpoint.startsWith("https://opencode.ai/zen/", ignoreCase = true)) {
        emptyMap()
    } else {
        mapOf(
            "User-Agent" to "opencode/1.18.20",
            "x-session-id" to "session-" + seed.filter { it.isLetterOrDigit() }.ifBlank { "orqen" },
        )
    }

/**
 * Every identifying header a provider needs, in one place.
 *
 * Both the chat transport and the swarm transport call this, so a provider that requires a
 * session header (OpenCode Go returns HTTP 400 without `x-opencode-session`) works identically
 * whether one agent or a whole team is talking to it.
 */
internal fun providerIdentityHeaders(endpoint: String, seed: String): Map<String, String> = buildMap {
    putAll(openCodeZenHeaders(endpoint, seed))
    putAll(openCodeGoHeaders(endpoint, openCodeSessionId(seed)))
    if (endpoint.startsWith("https://opencode.ai/inference/", ignoreCase = true) && "User-Agent" !in this) {
        put("User-Agent", "Orqen/${com.orqen.harness.BuildConfig.VERSION_NAME}")
    }
}
