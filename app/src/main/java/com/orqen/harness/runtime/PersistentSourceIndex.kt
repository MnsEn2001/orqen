package com.orqen.harness.runtime

import com.orqen.harness.intelligence.ContextIntelligence
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import org.json.JSONArray
import org.json.JSONObject

internal data class IndexedSymbol(val name: String, val line: Int)

/**
 * Disposable private cache. Identity includes canonical workspace, relative file
 * and exact fresh content hash. No lines, credentials, prompts, or absolute paths
 * are serialized. The index never supplies file contents or overrides access checks.
 */
internal class PersistentSourceIndex(private val home: Path, workspaceIdentity: String) {
    private val workspace = ContextIntelligence.hash(workspaceIdentity)

    private fun file(path: String) = home.resolve("v1-${ContextIntelligence.hash("$workspace\u0000$path")}.json")

    fun read(path: String, revision: String): List<IndexedSymbol>? = runCatching {
        val entry = file(path)
        if (!Files.isRegularFile(entry, NOFOLLOW_LINKS) || Files.size(entry) > MAX_BYTES) return null
        val row = JSONObject(Files.newInputStream(entry, NOFOLLOW_LINKS).use { input ->
            val buffer = ByteArray(MAX_BYTES + 1)
            var count = 0
            while (count < buffer.size) {
                val len = input.read(buffer, count, buffer.size - count)
                if (len <= 0) break
                count += len
            }
            buffer.copyOf(count) }
            .takeIf { it.size <= MAX_BYTES }?.toString(Charsets.UTF_8) ?: return null)
        if (row.optString("revision") != revision) return null
        val symbols = row.getJSONArray("symbols")
        if (symbols.length() > MAX_SYMBOLS) return null
        (0 until symbols.length()).map { index ->
            val item = symbols.getJSONArray(index)
            val name = item.getString(0).also { require(it.length in 1..160) }
            IndexedSymbol(name, item.getInt(1).also { require(it in 1..100_000) })
        }
    }.getOrNull()

    fun write(path: String, revision: String, symbols: List<IndexedSymbol>) {
        if (symbols.size > MAX_SYMBOLS) return
        val json = JSONObject().put("revision", revision)
            .put("symbols", JSONArray(symbols.map { JSONArray(listOf(it.name, it.line)) }))
        val data = json.toString().toByteArray(Charsets.UTF_8)
        if (data.size > MAX_BYTES) return
        synchronized(writeLock) {
            runCatching {
                Files.createDirectories(home)
                if (!Files.isDirectory(home, NOFOLLOW_LINKS)) return
                val target = file(path)
                val names = Files.newDirectoryStream(home, "v1-*.json").use { input ->
                    input.asSequence().filter { Files.isRegularFile(it, NOFOLLOW_LINKS) }.take(MAX_FILES + 40).toList()
                }
                if (names.size >= MAX_FILES && !Files.exists(target, NOFOLLOW_LINKS)) {
                    names.sortedBy { runCatching { Files.getLastModifiedTime(it, NOFOLLOW_LINKS).toMillis() }.getOrDefault(0) }
                        .take(names.size - MAX_FILES + 1).forEach { Files.deleteIfExists(it) }
                }
                val temp = Files.createTempFile(home, ".index-", ".tmp")
                try {
                    Files.write(temp, data)
                    Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } finally {
                    Files.deleteIfExists(temp)
                }
            }
        }
    }

    private companion object {
        const val MAX_BYTES = 32 * 1024
        const val MAX_FILES = 384
        const val MAX_SYMBOLS = 512
        val writeLock = Any()
    }
}
