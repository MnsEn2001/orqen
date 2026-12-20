package com.orqen.harness.ui

import java.util.concurrent.ConcurrentHashMap

internal class ProjectTerminalRuns {
    internal class Run(val projectId: String, val rootPath: String) {
        @Volatile var process: Process? = null
        @Volatile var stopRequested = false
    }

    private val runs = ConcurrentHashMap<String, Run>()

    fun start(projectId: String, rootPath: String): Run? {
        val reserved = Run(projectId, rootPath)
        return reserved.takeIf { runs.putIfAbsent(projectId, it) == null }
    }

    fun get(projectId: String): Run? = runs[projectId]
    fun matching(projectId: String, rootPath: String): Run? = get(projectId)?.takeIf { it.rootPath == rootPath }
    fun finish(run: Run): Boolean = runs.remove(run.projectId, run)
    fun busy(): Boolean = runs.isNotEmpty()
}
