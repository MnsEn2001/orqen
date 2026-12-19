package com.orqen.harness.ui

import com.orqen.harness.model.RuntimeEvent
import java.util.Locale

enum class WorkspaceFileOperation { READ, EDIT, COPY, DELETE, CHECK }

data class WorkspaceFileActivity(
    val projectId: String,
    val chatId: String?,
    val sessionId: String,
    val tool: String,
    val path: String,
    val operation: WorkspaceFileOperation,
) {
    internal val basename: String get() = path.substringAfterLast('/')

    internal fun matches(rowPath: String, isDirectory: Boolean): Boolean =
        if (isDirectory) path.startsWith("$rowPath/") else path == rowPath

    internal fun isVisibleFor(projectId: String?, chatId: String?, sessionId: String?, running: Boolean): Boolean =
        running && this.projectId == projectId && this.chatId == chatId && this.sessionId == sessionId

    internal fun finishesWith(event: RuntimeEvent.ToolCompleted): Boolean =
        sessionId == event.sessionId && tool == event.toolName.lowercase(Locale.ROOT)

    companion object {
        internal fun started(
            projectId: String, chatId: String?, event: RuntimeEvent.ToolStarted, projectRoots: List<String>,
        ): WorkspaceFileActivity? {
            val name = event.toolName.lowercase(Locale.ROOT)
            val operation = when (name) {
                "read", "read_file" -> WorkspaceFileOperation.READ
                "edit", "edit_file", "write", "write_file", "notebookedit" -> WorkspaceFileOperation.EDIT
                "copy_file" -> WorkspaceFileOperation.COPY
                "delete_file" -> WorkspaceFileOperation.DELETE
                "check_syntax" -> WorkspaceFileOperation.CHECK
                else -> return null
            }
            val raw = event.detail.trim().replace('\\', '/')
            if (raw.length !in 1..1024 || raw.any { it.isISOControl() || it in "<>[]\u2026" } ||
                raw.startsWith("Running ", ignoreCase = true)) return null
            val relative = if (raw.startsWith('/')) {
                val root = projectRoots.filter { raw.startsWith("${it.trimEnd('/')}/") }
                    .maxByOrNull(String::length) ?: return null
                raw.removePrefix("${root.trimEnd('/')}/")
            } else raw.removePrefix("./")
            if (relative.split('/').any { it.isBlank() || it == "." || it == ".." } ||
                relative.contains(':')) return null
            return WorkspaceFileActivity(projectId, chatId, event.sessionId, name, relative, operation)
        }
    }
}
