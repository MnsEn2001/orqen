package com.orqen.harness.browser

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Review of an already-rendered browser tab. Never loads, selects, clicks,
 * or exports page content. Optional structure counts use a fixed read-only probe.
 * Consent belongs to the exact tab and page epoch.
 */
internal object AssistantBrowserDiagnostics {
    internal class Binding internal constructor(
        val projectId: String, val tabId: String, val origin: String,
        private val page: String, private val profile: String, private val generation: Long,
        private val rendererGeneration: Int,
    ) {
        private var scrollUsed = false
        fun scroll(engine: UniversalBrowserEngine, pixels: Int): JSONObject? {
            if (scrollUsed || pixels !in -600..600 || pixels == 0) return null
            scrollUsed = true
            return engine.retainedAssistantViewport(tabId, page, pixels)
        }
        fun viewport(engine: UniversalBrowserEngine): JSONObject? =
            engine.retainedAssistantViewport(tabId, page, 0)
        fun matches(tab: BrowserTabState?, latest: Long?): Boolean =
            tab != null && tab.projectId == projectId && tab.tabId == tabId && tab.url == page &&
                tab.profileId == profile && tab.rendererGeneration == rendererGeneration &&
                generation == latest && !tab.isLoading
        suspend fun structure(engine: UniversalBrowserEngine): JSONObject? =
            engine.retainedStructure(tabId, page)
        fun evidence(console: List<BrowserConsoleEntry>, network: List<BrowserNetworkEntry>) =
            summary(tabId, generation, console, network)
    }

    suspend fun bind(context: Context, projectId: String): Binding? = withContext(Dispatchers.Main.immediate) {
        val engine = UniversalBrowserEngine.getInstance(context)
        val tab = engine.existingActiveTab(projectId)?.takeUnless { it.isLoading } ?: return@withContext null
        val origin = ChatBrowserEvidence.consentedOrigin(tab.url) ?: return@withContext null
        val generation = engine.diagnosticGeneration(tab.tabId) ?: return@withContext null
        Binding(projectId, tab.tabId, origin, tab.url, tab.profileId, generation, tab.rendererGeneration)
    }

    /** Validated before showing review, then reused without model-supplied changes. */
    fun scrollDelta(direction: String, pixels: String): Int? {
        if (!pixels.matches(Regex("[1-9][0-9]{0,2}"))) return null
        val count = pixels.toInt().takeIf { it in 1..600 } ?: return null
        return when (direction) {
            "up" -> -count
            "down" -> count
            else -> null
        }
    }

    suspend fun scroll(context: Context, binding: Binding, pixels: Int): JSONObject? = withContext(Dispatchers.Main.immediate) {
        val engine = UniversalBrowserEngine.getInstance(context)
        if (!binding.matches(engine.existingActiveTab(binding.projectId), engine.diagnosticGeneration(binding.tabId)))
            return@withContext null
        binding.scroll(engine, pixels)?.takeIf {
            binding.matches(engine.existingActiveTab(binding.projectId), engine.diagnosticGeneration(binding.tabId))
        }
    }

    suspend fun read(context: Context, binding: Binding, includeStructure: Boolean = false): JSONObject? = withContext(Dispatchers.Main.immediate) {
        val engine = UniversalBrowserEngine.getInstance(context)
        if (!binding.matches(engine.existingActiveTab(binding.projectId), engine.diagnosticGeneration(binding.tabId)))
            return@withContext null
        val runtime = engine.runtimeDiagnostics(binding.projectId, binding.tabId)
        val evidence = binding.evidence(engine.consoleLogs.value, engine.networkLogs.value)
        val structure = if (includeStructure) binding.structure(engine) else null
        if (!binding.matches(engine.existingActiveTab(binding.projectId), engine.diagnosticGeneration(binding.tabId)))
            return@withContext null
        if (includeStructure) {
            evidence.put("structure_status", if (structure == null) "unavailable" else "observed")
            structure?.let { evidence.put("document_structure", it) }
            binding.viewport(engine)?.let { evidence.put("viewport", it) }
        }
        evidence.put("origin", binding.origin)
            .put("renderer_retained", runtime.retainedWebView)
            .put("page_error_observed", runtime.lastError != null)
            .put("note", "Android WebView callbacks retained for this tab and navigation only. Counts are not a complete network trace. No new requests were made.")
    }

    internal fun summary(tabId: String, generation: Long,
                         console: List<BrowserConsoleEntry>, network: List<BrowserNetworkEntry>): JSONObject {
        val scopedConsole = console.filter { it.tabId == tabId && it.navigationGeneration == generation }
        val scopedNetwork = network.filter { it.tabId == tabId && it.navigationGeneration == generation }
        val failures = scopedNetwork.filter { it.isError }
        val statusCounts = failures.mapNotNull { it.statusCode?.takeIf { n -> n in 400..599 } }.groupingBy { it }.eachCount()
        val kinds = scopedConsole.filter { it.level.equals("error", true) }.map { error ->
            listOf("TypeError", "ReferenceError", "SyntaxError", "RangeError", "SecurityError").firstOrNull {
                Regex("\\b" + it + "\\b").containsMatchIn(error.message.take(300))
            } ?: "other"
        }.groupingBy { it }.eachCount()
        return JSONObject().put("console_entries", scopedConsole.size).put("console_errors", kinds.values.sum())
            .put("console_error_types", JSONObject(kinds)).put("network_entries", scopedNetwork.size)
            .put("network_errors", failures.size).put("http_error_codes", JSONObject(statusCounts.mapKeys { it.key.toString() }))
    }
}
