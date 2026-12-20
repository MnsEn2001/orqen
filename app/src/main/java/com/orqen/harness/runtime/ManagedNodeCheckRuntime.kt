package com.orqen.harness.runtime

import android.content.Context
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal typealias ManagedNodeCheckRunner = suspend (ManagedNodeCheck.Plan, () -> Boolean) -> ManagedNodeCheck.Result

internal fun managedNodeCheckRunner(
    context: Context,
    installer: RuntimeInstaller,
    stillBound: () -> Boolean,
): ManagedNodeCheckRunner? {
    if (!installer.hasManagedToolRuntimeBase()) return null
    return { plan, reviewed -> withContext(Dispatchers.IO) {
        val runtime = runCatching { installer.installedRuntime() }.getOrNull()
        if (runtime == null) ManagedNodeCheck.Result("node_runtime_missing")
        else if (!stillBound() || !reviewed()) ManagedNodeCheck.Result("workspace_or_files_changed")
        else runNativeNodeCheck(context, installer, runtime, plan, stillBound, reviewed)
    } }
}

private suspend fun runNativeNodeCheck(
    context: Context,
    installer: RuntimeInstaller,
    runtime: InstalledRuntime,
    plan: ManagedNodeCheck.Plan,
    stillBound: () -> Boolean,
    reviewed: () -> Boolean,
): ManagedNodeCheck.Result {
    val state = Files.createTempDirectory(context.cacheDir.toPath(), "project-check-").toFile()
    val log = File(state, "output.log")
    val home = File(state, "home")
    var child: Process? = null
    try {
        listOf("config", "cache", "tmp").forEach { check(File(home, it).mkdirs()) }
        // No provider, MCP, GitHub, database or deploy credentials injected. PRoot is
        // not a security sandbox: approved repository code may still read project data.
        currentCoroutineContext().ensureActive()
        if (!stillBound() || !reviewed()) return ManagedNodeCheck.Result("workspace_or_files_changed")
        val process = installer.process(runtime.proot, runtime.rootfs, plan.workspace.toFile(),
            ManagedNodeCheck.environment, plan.args, emulateHardLinks = false, outputFile = log,
            fakeRoot = false, bindAgentBridge = false, prepareAgentWorkspace = false,
            extraBinds = listOf(home to "/orqen-check-home"), guestWorkingDirectory = plan.guestCwd)
        child = process
        process.outputStream.close()
        val until = System.nanoTime() + 120_000_000_000L
        var status = "timed_out"
        var exit: Int? = null
        while (System.nanoTime() < until) {
            currentCoroutineContext().ensureActive()
            if (!stillBound()) { status = "workspace_or_files_changed"; break }
            if (log.length() > 262_144L) { status = "output_limit"; break }
            exit = awaitExitBounded(process, 180L)
            if (exit != null) {
                status = when {
                    !stillBound() || !reviewed() -> "workspace_or_files_changed"
                    log.length() > 262_144L -> "output_limit"
                    exit == 0 -> "passed"
                    else -> "failed"
                }
                break
            }
        }
        val summary = if (status in setOf("passed", "failed") && log.isFile && log.length() <= 262_144L)
            ManagedNodeCheck.diagnosticsFor(plan, log.inputStream().use { input ->
                val bytes = ByteArray(262_145)
                var used = 0
                while (used < bytes.size) {
                    val amount = input.read(bytes, used, bytes.size - used)
                    if (amount < 0) break
                    used += amount
                }
                if (used > 262_144) "" else String(bytes, 0, used, Charsets.UTF_8)
            }) else emptyList()
        return if (exit != null && status in setOf("passed", "failed"))
            ManagedNodeCheck.outcome(plan, exit, summary)
        else ManagedNodeCheck.Result(status, exit, summary)
    } finally {
        withContext(NonCancellable + Dispatchers.IO) {
            child?.takeIf { it.isAlive }?.let { forceKill(it, 1_500L) }
            log.delete()
            // Do not recursively follow any symlinks that trusted tools wrote into temp HOME.
            runCatching {
                Files.walk(state.toPath()).use { paths ->
                    paths.sorted(java.util.Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
                }
            }
        }
    }
}
