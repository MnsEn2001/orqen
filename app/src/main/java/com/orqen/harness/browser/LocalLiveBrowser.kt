package com.orqen.harness.browser

import android.content.Context
import com.orqen.harness.data.CentralMemoryPolicy
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.nio.file.Files

/** An isolated synthetic origin for each explicitly requested local browser test. */
internal object LocalPreviewQaPolicy {
    private const val PREFIX = "orqen-local-qa:"
    private val idPattern = Regex("[a-f0-9]{20}")
    private val formats = setOf("html", "htm", "css", "js", "mjs", "png", "jpg", "jpeg", "webp", "gif", "svg", "ico", "woff", "woff2")
    const val CSP = "default-src 'self' data:; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; " +
        "connect-src 'none'; form-action 'none'; frame-src 'none'; child-src 'none'; object-src 'none'; base-uri 'none'; worker-src 'none'"
    fun sessionTag(session: String): String = PREFIX + CentralMemoryPolicy.hash(session).take(20)
    fun originForTag(tag: String?): String? {
        val id = tag?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX) ?: return null
        return if (idPattern.matches(id)) "https://qa-$id.orqen.invalid" else null
    }
    fun assetPath(origin: String, url: String): String? {
        val parsed = runCatching { URI(url) }.getOrNull() ?: return null
        if (parsed.rawAuthority != origin.removePrefix("https://") || parsed.scheme != "https") return null
        val path = parsed.path?.takeIf { it.startsWith(WorkspacePathHandler.PATH_PREFIX) } ?: return null
        return cleanLocalPath(path.removePrefix(WorkspacePathHandler.PATH_PREFIX))
    }
    fun cleanLocalPath(input: String): String? =
        input.takeIf { value ->
            value.length in 1..180 && Regex("[A-Za-z0-9_./-]+").matches(value) &&
                value.split('/').all { it.isNotBlank() && !it.startsWith('.') &&
                    listOf("secret", "token", "credential", "password").none { term -> it.contains(term, true) } } &&
                value.substringAfterLast('.', "").lowercase() in formats
        }
    fun safeLocalFile(root: File, path: String): Boolean {
        val clean = cleanLocalPath(path) ?: return false
        var candidate = root.toPath()
        for (part in clean.split('/')) {
            candidate = candidate.resolve(part)
            if (Files.isSymbolicLink(candidate)) return false
        }
        return WorkspacePathHandler.resolveSafely(root, clean)?.isFile == true
    }
}

internal class LocalLiveBrowser(context: Context, private val projectId: String, private val root: File, sessionId: String) {
    private val engine = UniversalBrowserEngine.getInstance(context)
    private val executor = BrowserToolExecutor(engine)
    private val tag = LocalPreviewQaPolicy.sessionTag(sessionId)
    private val origin = requireNotNull(LocalPreviewQaPolicy.originForTag(tag))
    private val initialEntry = com.orqen.harness.runtime.GameProjectMarkers.browserEntry(root) ?: "index.html"
    val definitions: JSONArray = JSONArray(specs.map { spec ->
        val summary = if (spec.name == "browser_open") "Open a relative HTML file in a new private project preview tab. Start with $initialEntry when applicable. No external URLs."
            else spec.description
        JSONObject().put("type", "function").put("function", JSONObject().put("name", spec.name)
            .put("description", summary).put("parameters", spec.inputSchema))
    })
    init { engine.bindProjectWorkspace(projectId, root) }

    fun isAllowed(name: String) = specs.any { it.name == name }
    fun isRead(name: String) = specs.any { it.name == name && it.readOnly }
    private fun tabs() = engine.tabsForProject(projectId).filter { it.sessionId == tag }

    suspend fun execute(name: String, raw: String): BrowserToolCallResult {
        if (!isAllowed(name) || raw.length > 1024) return BrowserToolCallResult(false, "Unsupported local browser action.")
        val args = runCatching { JSONObject(raw) }.getOrNull()
            ?: return BrowserToolCallResult(false, "Invalid browser arguments.")
        if (name == "browser_tabs") {
            return BrowserToolCallResult(true, tabs().joinToString("\n") { tab ->
                "${tab.tabId}: ${LocalPreviewQaPolicy.assetPath(origin, tab.url).orEmpty()}"
            }.ifBlank { "No test tabs. Open a local HTML page first." })
        }
        if (name == "browser_open") {
            val path = args.optString("url").ifBlank { initialEntry }
            if (tabs().size >= 4 || !path.endsWith(".html", true) && !path.endsWith(".htm", true) ||
                !LocalPreviewQaPolicy.safeLocalFile(root, path)) {
                return BrowserToolCallResult(false, "Choose an existing local HTML file. External sites and symlinks are not allowed.")
            }
            val activity = engine.beginAgentActivity(projectId, "Opening project preview")
            try {
                val url = "$origin${WorkspacePathHandler.PATH_PREFIX}$path"
                val tab = engine.openTab(projectId, url = url, sessionId = tag)
                val snap = withTimeoutOrNull(15_000L) { engine.navigate(projectId, url, tab.tabId) }
                return BrowserToolCallResult(snap != null && snap.error == null,
                    if (snap != null && snap.error == null) "Opened $path in live tab ${tab.tabId}. Use browser_snapshot to find page controls."
                    else "Preview could not be verified. Open the existing test tab to inspect the error.")
            } finally { engine.endAgentActivity(activity) }
        }
        val targetId = args.optString("tab_id").ifBlank { engine.activeTabIdForProject(projectId) }
        val tab = tabs().firstOrNull { it.tabId == targetId }
            ?: return BrowserToolCallResult(false, "Target is not a tab for this test. Use browser_tabs.")
        if (LocalPreviewQaPolicy.assetPath(origin, tab.url) == null) {
            return BrowserToolCallResult(false, "The target is no longer a local project page.")
        }
        if (name == "browser_click" && (!args.has("id") || args.optInt("id", -1) !in 0..500 || args.has("selector"))) {
            return BrowserToolCallResult(false, "Click a numeric element from a recent snapshot. Arbitrary selectors are disabled here.")
        }
        args.put("tab_id", tab.tabId)
        val result = withTimeoutOrNull(14_000L) {
            kotlinx.coroutines.withContext(BrowserInspectionBoundary(tab.tabId, origin)) {
                executor.execute(name, args, projectId)
            }
        } ?: return BrowserToolCallResult(false, "The local browser did not finish within its time limit.")
        return result.copy(output = BrowserSecurityPolicy.redactSecrets(result.output).take(4000))
    }

    companion object {
        private val allow = setOf("browser_open", "browser_snapshot", "browser_click", "browser_scroll",
            "browser_tabs", "browser_switch_tab", "browser_resize", "browser_dom_inspect")
        private val specs get() = BrowserToolRegistry.allTools.filter { it.name in allow }
    }
}
