package com.orqen.harness.runtime

import android.content.Context
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

internal sealed interface McpTestStatus {
    data object Running : McpTestStatus
    data object Busy : McpTestStatus
    data class Connected(val report: McpConnectionReport) : McpTestStatus
    data class Failed(val httpCode: Int?) : McpTestStatus
}

internal fun mcpCheckFailure(error: Exception): McpTestStatus.Failed =
    McpTestStatus.Failed(Regex("""\bHTTP ([1-5][0-9]{2})\b""").find(error.localizedMessage.orEmpty())
        ?.groupValues?.get(1)?.toIntOrNull())

/** Key the result to the exact explicitly-tested remote configuration, not merely the display name. */
internal data class McpRemoteCheckKey(val name: String, val fingerprint: String)

internal fun remoteCheckKey(server: ManagedMcpServer): McpRemoteCheckKey? {
    val data = server.config
    val transport = mcpTransport(data)?.takeIf { it.isRemote } ?: return null
    val headers = data.optJSONObject("headers")
    val normalized = JSONObject().put("type", transport.name)
        .put("url", data.optString("url").ifBlank { data.optString("serverUrl") })
    val sortedHeaders = JSONObject()
    headers?.keys()?.asSequence()?.sorted()?.forEach { key -> sortedHeaders.put(key, headers.get(key)) }
    normalized.put("headers", sortedHeaders)
    val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toString().toByteArray(Charsets.UTF_8))
    return McpRemoteCheckKey(server.name, digest.joinToString("") { "%02x".format(it.toInt() and 255) })
}

/** Owned by the app, not the MCP panel. No automatic probing; callers must explicitly start a check. */
internal class McpRemoteCheckRegistry(private val scope: CoroutineScope, private val parallelism: Int = 2) {
    private val mutable = MutableStateFlow<Map<McpRemoteCheckKey, McpTestStatus>>(emptyMap())
    val states = mutable.asStateFlow()
    private val running = mutableMapOf<McpRemoteCheckKey, Job>()

    @Synchronized
    fun start(key: McpRemoteCheckKey, probe: suspend () -> McpConnectionReport) {
        if (key in running) return
        if (running.size >= parallelism) {
            save(key, McpTestStatus.Busy)
            return
        }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val result = try {
                McpTestStatus.Connected(probe())
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                mcpCheckFailure(failure)
            }
            synchronized(this@McpRemoteCheckRegistry) {
                val thisJob = coroutineContext[Job]
                if (running[key] == thisJob && mutable.value[key] == McpTestStatus.Running) save(key, result)
            }
        }
        running[key] = job
        save(key, McpTestStatus.Running)
        job.invokeOnCompletion {
            synchronized(this@McpRemoteCheckRegistry) {
                if (running[key] == job) {
                    running.remove(key)
                    if (mutable.value[key] == McpTestStatus.Running) mutable.value = mutable.value - key
                }
            }
        }
        job.start()
    }

    @Synchronized
    fun forget(name: String) {
        mutable.value = mutable.value.filterKeys { it.name != name }
        running.filterKeys { it.name == name }.values.forEach { it.cancel() }
    }

    private fun save(key: McpRemoteCheckKey, state: McpTestStatus) {
        val refreshed = (mutable.value - key) + (key to state)
        val expired = refreshed.keys.filterNot { it in running }.dropLast(24)
        mutable.value = refreshed - expired.toSet()
    }
}

internal object McpRemoteChecks {
    private val registry = McpRemoteCheckRegistry(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    val states = registry.states

    fun start(context: Context, server: ManagedMcpServer) {
        val snapshot = server.copy(config = JSONObject(server.config.toString()))
        val key = remoteCheckKey(snapshot) ?: return
        val app = context.applicationContext
        registry.start(key) { testMcpConnectionDetailed(app, snapshot) }
    }

    fun forget(name: String) = registry.forget(name)
}
