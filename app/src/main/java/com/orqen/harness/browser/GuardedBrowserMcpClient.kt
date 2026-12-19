package com.orqen.harness.browser

import java.security.MessageDigest
import java.net.URI
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

internal class BrowserInspectionBoundary(val tabId: String, val origin: String) :
    AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<BrowserInspectionBoundary>
}

/** A project-scoped client credential by itself is insufficient to perform any tool action. */
internal class GuardedBrowserMcpClient(
    val projectId: String,
    private val url: String,
    private val token: String,
    private val unregister: () -> Unit,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000L },
    private val surfaceFor: (String?) -> Surface? = { null },
    val allowVisualCapture: Boolean = false,
) : AutoCloseable {
    data class Surface(val tabId: String, val origin: String, val external: Boolean)
    data class AuthorizedCall(val arguments: JSONObject, val surface: Surface?)
    private data class Grant(val until: Long, val surface: Surface?)
    private val grants = mutableMapOf<String, Grant>()
    private val inspectionGrants = mutableMapOf<Surface, Long>()
    private var closed = false
    private var visualCaptures = 0

    @Synchronized fun reserveVisualCapture(): Boolean {
        if (closed || !allowVisualCapture || visualCaptures >= 2) return false
        visualCaptures++
        return true
    }

    fun config(): JSONObject = JSONObject().put("mcpServers", JSONObject().put(
        BrowserMcpBridgeServer.SERVER_NAME,
        JSONObject().put("type", "http").put("url", url)
            .put("headers", JSONObject().put("Authorization", "Bearer $token")),
    ))

    fun surface(arguments: JSONObject): Surface? = surfaceFor(arguments.optString("tab_id").ifBlank { null })

    @Synchronized fun hasInspectionScope(surface: Surface): Boolean = !closed &&
        (inspectionGrants[surface] ?: 0L) > clock()

    @Synchronized fun authorize(
        name: String, arguments: JSONObject, expectedSurface: Surface? = surface(arguments),
        rememberInspection: Boolean = false,
    ): Boolean {
        if (closed || !allowedTool(name) || arguments.toString().length > 4096) return false
        if (surface(arguments) != expectedSurface) return false
        val now = clock()
        grants.entries.removeAll { it.value.until <= now }
        inspectionGrants.entries.removeAll { it.value <= now }
        if (grants.size >= 64) return false
        if (rememberInspection && expectedSurface?.external == true &&
            canReuseInspection(name, arguments) && inspectionGrants.size < 16
        ) inspectionGrants[expectedSurface] = now + 10 * 60_000L
        grants[key(name, arguments)] = Grant(now + 30_000L, expectedSurface)
        return true
    }

    @Synchronized fun consumeCall(name: String, arguments: JSONObject): AuthorizedCall? {
        if (closed || !allowedTool(name) || arguments.toString().length > 4096) return null
        val grant = grants.remove(key(name, arguments)) ?: return null
        if (grant.until <= clock() || grant.surface != surface(arguments)) return null
        return AuthorizedCall(JSONObject(arguments.toString()).apply {
            if (grant.surface != null) put("tab_id", grant.surface.tabId)
        }, grant.surface)
    }

    fun consumeArguments(name: String, arguments: JSONObject): JSONObject? = consumeCall(name, arguments)?.arguments
    fun consume(name: String, arguments: JSONObject): Boolean = consumeArguments(name, arguments) != null

    @Synchronized override fun close() {
        closed = true
        grants.clear()
        inspectionGrants.clear()
        unregister()
    }

    private fun key(name: String, arguments: JSONObject): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical(arguments).toByteArray(Charsets.UTF_8))
        return name + ":" + digest.joinToString("") { "%02x".format(it) }
    }

    private fun canonical(value: Any?): String = when (value) {
        is JSONObject -> value.keys().asSequence().sorted().joinToString(",", "{", "}") {
            JSONObject.quote(it) + ":" + canonical(value.opt(it))
        }
        is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { canonical(value.opt(it)) }
        is String -> JSONObject.quote(value)
        is Number -> JSONObject.numberToString(value)
        is Boolean -> value.toString()
        else -> "null"
    }

    companion object {
        fun allowedTool(name: String): Boolean =
            name in BrowserToolRegistry.toolNames && name !in setOf("browser_eval", "browser_evaluate")

        fun readOnly(name: String, arguments: JSONObject): Boolean =
            allowedTool(name) && name != "browser_search" && !arguments.optBoolean("clear") &&
                BrowserToolRegistry.allTools.firstOrNull { it.name == name }?.readOnly == true

        fun canReuseInspection(name: String, arguments: JSONObject): Boolean = readOnly(name, arguments) &&
            name in setOf("browser_snapshot", "browser_find", "browser_dom_inspect", "browser_inspect_element", "browser_get_url")

        fun surfaceForUrl(tabId: String, url: String): Surface? {
            if (url.isBlank() || url == "about:blank") return Surface(tabId, "about:blank", false)
            val parsed = runCatching { URI(url) }.getOrNull() ?: return null
            val scheme = parsed.scheme?.lowercase() ?: return null
            val host = parsed.host?.lowercase() ?: return null
            if (scheme !in setOf("http", "https") || parsed.rawUserInfo != null) return null
            val defaultPort = if (scheme == "https") 443 else 80
            val port = parsed.port.takeIf { it > 0 } ?: defaultPort
            val origin = "$scheme://$host" + if (port == defaultPort) "" else ":$port"
            val local = (origin == "https://orqen.workspace") ||
                (scheme == "http" && host in setOf("localhost", "127.0.0.1", "[::1]", "::1"))
            return Surface(tabId, origin, !local)
        }
    }
}
