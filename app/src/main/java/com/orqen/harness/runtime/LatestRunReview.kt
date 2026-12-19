package com.orqen.harness.runtime

import java.io.File
import java.nio.file.Files
import org.json.JSONObject

/** A missing receipt (including older checkpoints) always leaves the workspace untouched. */
internal class LatestRunReview(private val checkpoint: File, private val workspace: File) {
    private val receipt = File(checkpoint, "latest-run.json")
    private val missing = "absent"

    fun begin() {
        Files.deleteIfExists(receipt.toPath())
    }

    fun finish(chat: String?, before: Map<String, String>, changed: List<String>) {
        if (chat == null || changed.isEmpty()) return
        val entries = JSONObject()
        for (path in changed) {
            val old = before[path] ?: missing
            val current = fingerprint(workspace, path) ?: continue
            entries.put(path, JSONObject().put("before", old).put("after", current))
        }
        val contents = JSONObject().put("chat", chat).put("root", workspace.canonicalPath).put("files", entries)
        val temp = File.createTempFile("review-", ".tmp", checkpoint)
        try {
            temp.writeText(contents.toString())
            Files.move(temp.toPath(), receipt.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE)
        } finally {
            temp.delete()
        }
    }

    fun latestPaths(chat: String?, pending: List<String>): List<String> = runCatching {
        val record = JSONObject(receipt.readText())
        if (chat != record.getString("chat")) emptyList() else pending.filter(record.getJSONObject("files")::has)
    }.getOrDefault(emptyList())

    /** Auto-apply only when the current bytes can be restored through the normal Changes view. */
    fun hasVerifiedPreRunCopy(path: String, expected: String, preRun: Map<String, String>): Boolean =
        expected.matches(Regex("[0-9a-f]{64}")) && preRun[path] == expected &&
            fingerprint(File(checkpoint, "project"), path) == expected &&
            fingerprint(workspace, path) == expected

    fun permits(chat: String?, paths: List<String>): Boolean = runCatching {
        val record = JSONObject(receipt.readText())
        val entries = record.getJSONObject("files")
        chat != null && chat == record.getString("chat") && workspace.canonicalPath == record.getString("root") &&
            paths.isNotEmpty() && paths.all { path ->
                val versions = entries.optJSONObject(path) ?: return@all false
                fingerprint(File(checkpoint, "project"), path) == versions.getString("before") &&
                    fingerprint(workspace, path) == versions.getString("after")
            }
    }.getOrDefault(false)

    fun restore(chat: String, path: String): Boolean = runCatching {
        val paths = listOf(path)
        if (!permits(chat, paths)) return false
        val original = File(File(checkpoint, "project"), path)
        val target = File(workspace, path)
        if (original.isFile) {
            val folder = target.parentFile ?: return false
            folder.mkdirs()
            val temp = File.createTempFile(".restore-", ".tmp", folder)
            try {
                Files.copy(original.toPath(), temp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                if (!permits(chat, paths) || WorkspaceScan.digest(temp) != WorkspaceScan.digest(original)) return false
                Files.move(temp.toPath(), target.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            } finally {
                temp.delete()
            }
        } else {
            if (!permits(chat, paths) || !target.isFile) return false
            Files.delete(target.toPath())
        }
        true
    }.getOrDefault(false)

    private fun fingerprint(root: File, path: String): String? {
        val base = root.canonicalFile
        val file = File(base, path)
        if (file.canonicalFile != file.absoluteFile || !file.toPath().startsWith(base.toPath()) ||
            Files.isSymbolicLink(file.toPath())) return null
        return when {
            file.isFile -> WorkspaceScan.digest(file)
            Files.notExists(file.toPath()) -> missing
            else -> null
        }
    }
}
