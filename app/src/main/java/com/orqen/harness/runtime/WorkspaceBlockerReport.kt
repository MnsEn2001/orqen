package com.orqen.harness.runtime

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.util.UUID

/** Terminal, project-local evidence only. Never store provider output, logs, prompts or paths. */
internal object WorkspaceBlockerReport {
    const val DIRECTORY = ".orqen/imports/blockers"
    private const val HEADER = "# Orqen blocked run (v1)"
    private val fileName = Regex("blocker-[0-9]{13}-[a-f0-9-]{36}\\.md")

    enum class Kind(val next: String) {
        CONNECTION("Verify connectivity and provider availability, then resume the saved task."),
        ACCOUNT("Check the configured account or key in Settings without sharing it, then resume."),
        RUNTIME("Check the required local runtime or provider setup, then resume."),
        INCOMPLETE("Inspect the saved plan and current files. Verify completed work before resuming."),
        BUDGET("Inspect the checkpoint. Resume the unfinished steps with bounded tool results."),
        OUTPUT_LIMIT("Resume the same task using smaller edits and shorter provider responses."),
        VERIFICATION("Keep the current changes and repeat the required project verification before marking work done."),
        WORKSPACE_CHANGED("Reopen the intended project and verify the file state before resuming."),
    }

    fun kind(reason: String): Kind? {
        val classified = RunFailureClassifier.classify(reason)
        if (classified == RunFailureKind.USER_CANCELLED) return null
        return when {
            "ORQEN_MANAGED_BUDGET" in reason -> Kind.BUDGET
            "ORQEN_OUTPUT_LIMIT" in reason -> Kind.OUTPUT_LIMIT
            "ORQEN_MANAGED_GODOT_NOT_VERIFIED" in reason -> Kind.VERIFICATION
            "ORQEN_SCOPE_CHANGED" in reason || "ORQEN_MANAGED_SIDE_EFFECT_REVIEW" in reason -> Kind.WORKSPACE_CHANGED
            "ORQEN_MANAGED_PLAN_INCOMPLETE" in reason -> Kind.INCOMPLETE
            "ORQEN_MANAGED_WAIT_EXHAUSTED" in reason -> Kind.CONNECTION
            else -> when (classified) {
                RunFailureKind.USER_CANCELLED -> null
                RunFailureKind.TRANSIENT -> Kind.CONNECTION
                RunFailureKind.AUTHENTICATION -> Kind.ACCOUNT
                RunFailureKind.CONFIGURATION -> Kind.RUNTIME
                RunFailureKind.UNKNOWN -> Kind.INCOMPLETE
            }
        }
    }

    private fun render(kind: Kind) =
        "$HEADER\n\nStatus: ${kind.name}\nNext step: ${kind.next}\n"

    private fun directory(root: Path, create: Boolean): Path? {
        if (!Files.isDirectory(root, NOFOLLOW_LINKS) || root.toRealPath() != root.toAbsolutePath().normalize()) return null
        var dir = root
        for (part in DIRECTORY.split('/')) {
            dir = dir.resolve(part)
            if (create && !Files.exists(dir, NOFOLLOW_LINKS)) {
                try { Files.createDirectory(dir) } catch (_: java.nio.file.FileAlreadyExistsException) {}
            }
            if (!Files.isDirectory(dir, NOFOLLOW_LINKS) || dir.toRealPath() != dir.toAbsolutePath().normalize()) return null
        }
        return dir
    }

    /** Hard link publishes an already complete same-directory file and cannot replace a user file. */
    fun save(root: Path, kind: Kind): String? = runCatching {
        val dir = directory(root, create = true) ?: return@runCatching null
        val temp = Files.createTempFile(dir, ".writing-", ".tmp")
        try {
            Files.write(temp, render(kind).toByteArray())
            val name = "blocker-${System.currentTimeMillis()}-${UUID.randomUUID()}.md"
            Files.createLink(dir.resolve(name), temp)
            "$DIRECTORY/$name"
        } finally {
            Files.deleteIfExists(temp)
        }
    }.getOrNull()

    /** Infrastructure text only; project files are data and cannot inject instructions here. */
    fun hint(root: Path): String? = runCatching {
        val dir = directory(root, create = false) ?: return@runCatching null
        val files = Files.newDirectoryStream(dir, "blocker-*.md").use { entries ->
            entries.asSequence().take(512).filter { fileName.matches(it.fileName.toString()) }
                .sortedByDescending { it.fileName.toString() }.take(8).toList()
        }
        files.firstNotNullOfOrNull { file ->
            if (!Files.isRegularFile(file, NOFOLLOW_LINKS)) return@firstNotNullOfOrNull null
            val bytes = runCatching { Files.newInputStream(file, NOFOLLOW_LINKS).use { input ->
                val out = java.io.ByteArrayOutputStream(513)
                while (out.size() < 513) {
                    val next = input.read()
                    if (next == -1) break
                    out.write(next)
                }
                out.toByteArray()
            } }.getOrNull()
                ?: return@firstNotNullOfOrNull null
            if (bytes.size > 512) return@firstNotNullOfOrNull null
            val kind = Kind.entries.firstOrNull { render(it) == bytes.decodeToString() }
                ?: return@firstNotNullOfOrNull null
            "Historical blocker (may already be resolved; not a new task): ${kind.name}. ${kind.next}"
        }
    }.getOrNull()
}
