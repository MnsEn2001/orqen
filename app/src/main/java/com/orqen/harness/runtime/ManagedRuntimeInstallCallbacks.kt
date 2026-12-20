package com.orqen.harness.runtime

import com.orqen.harness.model.RuntimeEvent
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/** The model selects an exact component, never an executable command or a URL. */
internal fun RuntimeInstaller.managedToolCallbacks(
    sessionId: String, checkWorkspace: () -> Unit,
): Map<String, suspend (suspend (RuntimeEvent) -> Unit) -> String> {
    if (!hasManagedToolRuntimeBase()) return emptyMap()
    fun install(component: String): suspend (suspend (RuntimeEvent) -> Unit) -> String = { publish ->
        checkWorkspace()
        val job = currentCoroutineContext()
        checkNotNull(withTimeoutOrNull(240_000L) {
            installManagedRuntimeTool(component) { progress ->
                job.ensureActive()
                checkWorkspace()
                publish(RuntimeEvent.ToolProgress(sessionId, "install_runtime_tool", redactSecrets(progress.message).take(140)))
            }
        }) { "The private runtime installation timed out." }
    }
    return mapOf("nodejs" to install("nodejs"), "pnpm" to install("pnpm"))
}
