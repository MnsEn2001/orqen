package com.orqen.harness.runtime

import com.orqen.harness.data.CheckpointFileEffect
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest
import java.util.Base64
import org.json.JSONObject

/** Private per-project copies. Model tools cannot read or restore from this directory. */
internal class ProjectFileRecovery(private val folder: Path, workspace: Path) {
    private val root = workspace.toRealPath()
    data class Entry(val id: String, val path: String, val capturedAt: Long)

    fun capture(effect: CheckpointFileEffect): Boolean = synchronized(lock) {
        runCatching {
            if (!HASH.matches(effect.before) || !ManagedEditRisk.canUseWorkspaceRecovery(effect.path)) return false
            val target = resolve(effect.path)
            val current = readBounded(target, MAX_SOURCE)
            if (digest(current) != effect.before) return false
            Files.createDirectories(folder)
            val name = digest((root.toString() + "\n" + effect.path + "\n" + effect.before).encodeToByteArray())
            val destination = folder.resolve("$name.json")
            if (Files.exists(destination, NOFOLLOW_LINKS)) {
                val old = read(name) ?: return false
                return old.first.path == effect.path && old.second.contentEquals(current)
            }
            val data = JSONObject().put("root", root.toString()).put("path", effect.path)
                .put("capturedAt", System.currentTimeMillis()).put("sha256", effect.before)
                .put("content", Base64.getEncoder().encodeToString(current)).toString().encodeToByteArray()
            val entries = records()
            if (entries.size >= MAX_ENTRIES || entries.sumOf { Files.size(it) } + data.size > MAX_STORAGE) return false
            val temporary = Files.createTempFile(folder, ".pending-", null)
            try {
                FileOutputStream(temporary.toFile()).use { it.write(data); it.fd.sync() }
                Files.move(temporary, destination, ATOMIC_MOVE)
                read(name)?.second?.contentEquals(current) == true
            } finally {
                Files.deleteIfExists(temporary)
            }
        }.getOrDefault(false)
    }

    fun entries(): List<Entry> = synchronized(lock) {
        records().mapNotNull { read(it.fileName.toString().removeSuffix(".json"))?.first }
            .sortedByDescending(Entry::capturedAt)
    }

    /** Restore the original name if absent. Otherwise publish a sibling copy, never overwrite. */
    fun restore(id: String): String? = synchronized(lock) {
        runCatching {
            val (entry, bytes) = read(id) ?: return null
            val target = resolve(entry.path)
            require(Files.isDirectory(target.parent, NOFOLLOW_LINKS))
            val output = if (!Files.exists(target, NOFOLLOW_LINKS)) target
                else target.resolveSibling("${target.fileName}.orqen-restored-${id.take(8)}")
            val temporary = Files.createTempFile(target.parent, ".orqen-recovery-", null)
            try {
                FileOutputStream(temporary.toFile()).use { it.write(bytes); it.fd.sync() }
                require(resolve(entry.path) == target)
                // Atomic publication that fails rather than replacing a file created concurrently.
                Files.createLink(output, temporary)
                runCatching { Files.deleteIfExists(folder.resolve("$id.json")) }
                root.relativize(output).toString()
            } finally {
                Files.deleteIfExists(temporary)
            }
        }.getOrNull()
    }

    private fun records(): List<Path> {
        if (!Files.isDirectory(folder, NOFOLLOW_LINKS)) return emptyList()
        return Files.newDirectoryStream(folder, "*.json").use { files ->
            files.filter { HASH.matches(it.fileName.toString().removeSuffix(".json")) &&
                Files.isRegularFile(it, NOFOLLOW_LINKS) }
        }
    }

    private fun read(id: String): Pair<Entry, ByteArray>? = runCatching {
        require(HASH.matches(id))
        val row = JSONObject(readBounded(folder.resolve("$id.json"), MAX_SOURCE * 2).decodeToString())
        if (row.getString("root") != root.toString()) return null
        val path = row.getString("path")
        require(ManagedEditRisk.canUseWorkspaceRecovery(path))
        val bytes = Base64.getDecoder().decode(row.getString("content"))
        require(bytes.size <= MAX_SOURCE && digest(bytes) == row.getString("sha256"))
        Entry(id, path, row.getLong("capturedAt")) to bytes
    }.getOrNull()

    private fun resolve(path: String): Path {
        require(ManagedEditRisk.canUseWorkspaceRecovery(path))
        var target = root
        for (segment in path.split('/')) {
            target = target.resolve(segment)
            require(!Files.isSymbolicLink(target))
        }
        require(target.startsWith(root) && target != root)
        return target
    }

    private fun readBounded(path: Path, limit: Int): ByteArray {
        require(Files.isRegularFile(path, NOFOLLOW_LINKS) && Files.size(path) <= limit)
        return Files.newInputStream(path, NOFOLLOW_LINKS).use { input ->
            val output = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(4096)
            while (output.size() <= limit) {
                val n = input.read(chunk, 0, minOf(chunk.size, limit + 1 - output.size()))
                if (n <= 0) break
                output.write(chunk, 0, n)
            }
            output.toByteArray()
        }.also { require(it.size <= limit) }
    }

    companion object {
        private val lock = Any()
        private val HASH = Regex("[a-f0-9]{64}")
        private const val MAX_SOURCE = MANAGED_EXACT_SOURCE_BYTES
        private const val MAX_ENTRIES = 512
        private const val MAX_STORAGE = 36L * 1024 * 1024

        private fun digest(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        fun forProject(privateFiles: File, id: String, workspace: Path): ProjectFileRecovery? = runCatching {
            require(id.matches(Regex("[A-Za-z0-9_-]{1,96}")))
            val root = privateFiles.toPath()
            val group = root.resolve("project-file-recovery")
            val folder = group.resolve(id)
            require(!Files.isSymbolicLink(group) && !Files.isSymbolicLink(folder))
            ProjectFileRecovery(folder, workspace)
        }.getOrNull()
    }
}
