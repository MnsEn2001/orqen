package com.orqen.harness.voice

import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets.ISO_8859_1
import java.security.MessageDigest
import java.util.zip.InflaterInputStream
import org.json.JSONArray
import org.json.JSONObject

/** Bounded read-only Git evidence. No Git repository options or executable code are evaluated. */
internal object AssistantGitEvidence {
    const val OBJECT_BYTES = 512_000
    private const val MAX_INFLATED = 600_000
    private val oid = Regex("[a-f0-9]{40}")
    private val headRef = Regex("refs/heads/[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+){0,8}")
    private val unavailable = { JSONObject().put("available", false).put("reason",
        "No verifiable bounded Git evidence; external Git directories and unsupported object formats are not read.") }

    fun read(mode: String, path: List<String>, offset: Int, limit: Int,
             read: (List<String>, Int) -> ByteArray?,
             current: () -> Pair<String, String>?,
             safe: (ByteArray) -> String?,
             packIndexes: () -> List<String> = { emptyList() }): JSONObject {
        val headPath = listOf("HEAD")
        fun head(): String? {
            val line = read(headPath, 512)?.toString(Charsets.US_ASCII)?.trim() ?: return null
            if (oid.matches(line)) return line
            val ref = line.removePrefix("ref: ")
            if (line == ref || !headRef.matches(ref)) return null
            val loose = read(ref.split('/'), 100)
            if (loose != null) return loose.toString(Charsets.US_ASCII).trim().takeIf(oid::matches)
            val packed = read(listOf("packed-refs"), OBJECT_BYTES)?.toString(Charsets.US_ASCII) ?: return null
            return packed.lineSequence().filter { it.endsWith(" $ref") }
                .mapNotNull { it.substringBefore(' ').takeIf(oid::matches) }.take(2).toList().singleOrNull()
        }
        val revision = head() ?: return unavailable()
        val packs by lazy {
            packIndexes().takeIf { it.size <= 4 }?.mapNotNull { name ->
                if (!name.matches(Regex("pack-[a-f0-9]{40}\\.idx"))) return@mapNotNull null
                val idx = read(listOf("objects", "pack", name), OBJECT_BYTES) ?: return@mapNotNull null
                val pack = read(listOf("objects", "pack", name.removeSuffix(".idx") + ".pack"), 4_000_000)
                    ?: return@mapNotNull null
                PackedGitObjects.open(idx, pack)
            }.orEmpty()
        }
        var objectReads = 0
        fun obj(hash: String, type: String): ByteArray? {
            if (!oid.matches(hash) || objectReads++ >= 45) return null
            val zipped = read(listOf("objects", hash.take(2), hash.drop(2)), OBJECT_BYTES)
                ?: return packs.firstNotNullOfOrNull { it.read(hash, type) }
            val buffer = runCatching {
                InflaterInputStream(ByteArrayInputStream(zipped)).use { it.readNBytesCompat(MAX_INFLATED + 1) }
            }.getOrNull() ?: return null
            if (buffer.size > MAX_INFLATED || hex(MessageDigest.getInstance("SHA-1").digest(buffer)) != hash) return null
            val split = buffer.indexOf(0)
            if (split !in 3..40 || String(buffer, 0, split, Charsets.US_ASCII) != "$type ${buffer.size - split - 1}") return null
            return buffer.copyOfRange(split + 1, buffer.size)
        }
        fun commit(hash: String): Pair<String, String?>? {
            val lines = obj(hash, "commit")?.toString(ISO_8859_1)?.lineSequence()?.take(64) ?: return null
            val header = lines.takeWhile { it.isNotEmpty() }.toList()
            val tree = header.firstOrNull()?.removePrefix("tree ")?.takeIf(oid::matches) ?: return null
            val parent = header.firstOrNull { it.startsWith("parent ") }?.removePrefix("parent ")?.takeIf(oid::matches)
            return tree to parent
        }
        val result = JSONObject().put("available", true).put("head_oid", revision)
        if (mode == "git_history") {
            if (offset > 39) return unavailable()
            val commits = JSONArray()
            var cursor: String? = revision
            var partial = false
            var index = 0
            while (cursor != null && index < (offset + limit).coerceAtMost(40)) {
                val hash = cursor
                val item = commit(hash)
                if (item == null) { partial = true; break }
                if (index >= offset) commits.put(JSONObject().put("commit_oid", hash)
                    .put("first_parent_oid", item.second ?: JSONObject.NULL))
                cursor = item.second
                index++
            }
            if (index == 0) return unavailable()
            result.put("commits", commits).put("partial_history", partial || cursor != null)
                .put("note", "Verified first-parent commit IDs only; no messages, authors or secrets.")
            if (!partial && cursor != null && index < 40) result.put("next_offset", index)
        } else {
            var cursor = commit(revision)?.first ?: return unavailable()
            var stored: String? = null
            var missing = false
            for ((i, segment) in path.withIndex()) {
                val tree = obj(cursor, "tree") ?: return unavailable()
                val entry = find(tree, segment)
                if (!entry.valid) return unavailable()
                val child = entry.oid
                val last = i == path.lastIndex
                if (child == null) { missing = true; break }
                if (entry.mode !in (if (last) setOf("100644", "100755") else setOf("40000"))) return unavailable()
                if (last) stored = child else cursor = child
            }
            val live = current() ?: return unavailable()
            val prior = if (!missing) safe(obj(stored ?: return unavailable(), "blob") ?: return unavailable())
                ?: return unavailable() else null
            result.put("path", path.joinToString("/")).put("revision_sha256", live.second)
                .put("state", when {
                    prior == null -> "not_in_head"
                    prior == live.first -> "matches_head"
                    else -> "differs_from_head"
                }).put("note", "HEAD versus one current file only; staging, renames, deletions and repository-wide status are not inspected.")
            if (mode == "git_status") {
                val index = read(listOf("index"), OBJECT_BYTES)
                val pathText = path.joinToString("/")
                val staged = index?.let { parseIndex(it, pathText) }
                result.put("index_available", staged != null)
                if (staged != null && read(listOf("index"), OBJECT_BYTES)?.contentEquals(index) == true) {
                    val liveBytes = live.first.toByteArray(Charsets.UTF_8)
                    val liveOid = hex(MessageDigest.getInstance("SHA-1").digest(
                        "blob ${liveBytes.size}\u0000".toByteArray(Charsets.US_ASCII) + liveBytes))
                    result.put("staged_state", when {
                        staged.conflicted -> "unmerged"
                        staged.oid == stored -> "matches_head"
                        staged.oid == null -> "deleted"
                        stored == null -> "added"
                        else -> "modified"
                    }).put("worktree_state", when {
                        staged.conflicted -> "unmerged"
                        staged.oid == null -> "untracked"
                        staged.oid == liveOid -> "matches_index"
                        else -> "differs_from_index"
                    }).put("note", "One existing regular file, comparing raw bytes; Git filters, mode changes and renames are not applied.")
                } else result.put("index_available", false)
            }
            if (mode == "git_diff" && prior != live.first) {
                val before = prior?.lines().orEmpty()
                val after = live.first.lines()
                var start = 0
                while (start < minOf(before.size, after.size) && before[start] == after[start]) start++
                var end = 0
                while (end < minOf(before.size, after.size) - start &&
                    before[before.lastIndex - end] == after[after.lastIndex - end]) end++
                val removed = before.size - start - end
                val added = after.size - start - end
                val hunks = JSONArray()
                var i = offset
                while (i < removed + added && i < offset + limit) {
                    val old = i < removed
                    val line = if (old) before[start + i] else after[start + i - removed]
                    hunks.put(JSONObject().put("operation", if (old) "remove" else "add")
                        .put("untrusted_line", line.take(120)).put("line_truncated", line.length > 120))
                    i++
                }
                result.put("start_line", start + 1).put("removed_lines", removed).put("added_lines", added)
                    .put("untrusted_changed_region", hunks).put("partial_diff", i < removed + added)
                if (i < removed + added && i <= 500) result.put("next_offset", i)
            }
        }
        return if (head() == revision) result else unavailable()
    }

    private data class Staged(val oid: String?, val conflicted: Boolean = false)

    /** Only bounded v2/v3 SHA-1 indexes. Reject split/sparse and unsupported index formats. */
    private fun parseIndex(bytes: ByteArray, path: String): Staged? {
        if (bytes.size < 32) return null
        val end = bytes.size - 20
        if (!MessageDigest.getInstance("SHA-1").digest(bytes.copyOfRange(0, end))
                .contentEquals(bytes.copyOfRange(end, bytes.size))) return null
        val buf = java.nio.ByteBuffer.wrap(bytes, 0, end)
        if (buf.int != 0x44495243) return null
        val version = buf.int
        val count = buf.int
        if (version !in 2..3 || count < 0 || count > (end - 12) / 64) return null
        val target = path.toByteArray(Charsets.UTF_8)
        var hit: String? = null
        var conflicted = false
        for (i in 0 until count) {
            val start = buf.position()
            if (end - start < 63) return null
            val mode = buf.getInt(start + 24)
            buf.position(start + 40)
            val objectId = ByteArray(20).also { buf.get(it) }
            val flags = buf.short.toInt() and 65535
            if (flags and 0x4000 != 0) {
                if (version != 3 || buf.remaining() < 2) return null
                buf.short
            }
            val name = buf.position()
            var zero = name
            while (zero < end && bytes[zero] != 0.toByte()) zero++
            val length = zero - name
            if (zero == end || length == 0 || (flags and 4095) != minOf(length, 4095)) return null
            if (length == target.size && target.indices.all { bytes[name + it] == target[it] }) {
                if (mode !in setOf(0x81a4, 0x81ed)) return null
                if (flags and 0x3000 != 0) conflicted = true else {
                    if (hit != null) return null
                    hit = hex(objectId)
                }
            }
            val aligned = start + ((zero + 1 - start + 7) / 8) * 8
            if (aligned > end || (zero until aligned).any { bytes[it] != 0.toByte() }) return null
            buf.position(aligned)
        }
        while (buf.hasRemaining()) {
            if (buf.remaining() < 8) return null
            val signature = buf.int
            val size = buf.int
            // Lowercase extensions are mandatory, including link (split) and sdir (sparse).
            if ((signature ushr 24) !in 65..90 || size < 0 || size > buf.remaining()) return null
            buf.position(buf.position() + size)
        }
        return Staged(hit, conflicted)
    }

    private data class TreeEntry(val valid: Boolean, val mode: String? = null, val oid: String? = null)
    private fun find(data: ByteArray, name: String): TreeEntry {
        var cursor = 0
        var hit = TreeEntry(true)
        val target = name.toByteArray(Charsets.UTF_8)
        while (cursor < data.size) {
            val modeStart = cursor
            while (cursor < data.size && data[cursor] != 32.toByte() && cursor - modeStart <= 6) cursor++
            if (cursor >= data.size || data[cursor] != 32.toByte() || cursor == modeStart) return TreeEntry(false)
            val mode = String(data, modeStart, cursor - modeStart, Charsets.US_ASCII)
            val start = ++cursor
            while (cursor < data.size && data[cursor] != 0.toByte()) cursor++
            if (cursor >= data.size - 20 || cursor == start) return TreeEntry(false)
            if (cursor - start == target.size && target.indices.all { data[start + it] == target[it] }) {
                if (hit.oid != null) return TreeEntry(false)
                hit = TreeEntry(true, mode, hex(data.copyOfRange(cursor + 1, cursor + 21)))
            }
            cursor += 21
        }
        return hit
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val result = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (result.size() < limit) {
            val count = read(chunk, 0, minOf(chunk.size, limit - result.size()))
            if (count <= 0) break
            result.write(chunk, 0, count)
        }
        return result.toByteArray()
    }
}
