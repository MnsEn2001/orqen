package com.orqen.harness.voice

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.Inflater

/** Read small verified SHA-1 packs without Git configuration, subprocesses or external alternates. */
internal class PackedGitObjects private constructor(
    private val idx: ByteArray, private val pack: ByteArray, private val count: Int,
) {
    fun read(hash: String, type: String): ByteArray? {
        val target = hash.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val offset = offset(target) ?: return null
        val body = readAt(offset, linkedSetOf()) ?: return null
        if (body.type != type || !digest(("$type ${body.bytes.size}\u0000").toByteArray() + body.bytes).contentEquals(target)) return null
        return body.bytes
    }

    private fun compare(target: ByteArray, at: Int): Int {
        for (i in target.indices) {
            val difference = (target[i].toInt() and 255) - (idx[at + i].toInt() and 255)
            if (difference != 0) return difference
        }
        return 0
    }

    private fun offset(target: ByteArray): Int? {
        var from = 0
        var to = count
        while (from < to) {
            val mid = (from + to) ushr 1
            val comparison = compare(target, 1032 + 20 * mid)
            when {
                comparison < 0 -> to = mid
                comparison > 0 -> from = mid + 1
                else -> return ByteBuffer.wrap(idx).getInt(1032 + 24 * count + 4 * mid)
                    .takeIf { it in 12 until pack.size - 20 }
            }
        }
        return null
    }

    private data class ObjectBytes(val type: String, val bytes: ByteArray)

    private fun readAt(offset: Int, trail: MutableSet<Int>): ObjectBytes? {
        if (offset !in 12 until pack.size - 20 || trail.size >= 8 || !trail.add(offset)) return null
        val end = pack.size - 20
        var position = offset
        fun byte() = if (position < end) pack[position++].toInt() and 255 else error("end of pack")
        return runCatching {
            var next = byte()
            val kind = (next ushr 4) and 7
            var size = (next and 15).toLong()
            var shift = 4
            while (next and 128 != 0) {
                if (shift > 25) return null
                next = byte()
                size += (next and 127).toLong() shl shift
                shift += 7
            }
            if (size !in 0..600_000) return null
            var baseOffset: Int? = null
            if (kind == 6) {
                var c = byte()
                var distance = (c and 127).toLong()
                while (c and 128 != 0) {
                    c = byte()
                    distance = ((distance + 1) shl 7) + (c and 127)
                    if (distance > offset) return null
                }
                baseOffset = offset - distance.toInt()
                if (baseOffset >= offset) return null
            } else if (kind == 7) {
                val baseId = ByteArray(20) { byte().toByte() }
                baseOffset = offset(baseId) ?: return null
            }
            val bytes = inflate(position, end, size.toInt()) ?: return null
            if (baseOffset == null) {
                val type = when (kind) { 1 -> "commit"; 2 -> "tree"; 3 -> "blob"; 4 -> "tag"; else -> return null }
                ObjectBytes(type, bytes)
            } else {
                val base = readAt(baseOffset, trail) ?: return null
                ObjectBytes(base.type, delta(base.bytes, bytes) ?: return null)
            }
        }.getOrNull()
    }

    private fun inflate(start: Int, end: Int, size: Int): ByteArray? {
        val inflater = Inflater()
        try {
            inflater.setInput(pack, start, end - start)
            val bytes = ByteArray(size + 1)
            var filled = 0
            while (!inflater.finished() && filled < bytes.size) {
                val n = inflater.inflate(bytes, filled, bytes.size - filled)
                if (n <= 0) break
                filled += n
            }
            return if (inflater.finished() && filled == size) bytes.copyOf(size) else null
        } finally { inflater.end() }
    }

    private fun delta(base: ByteArray, data: ByteArray): ByteArray? {
        var index = 0
        fun byte() = data[index++].toInt() and 255
        fun length(): Int {
            var result = 0
            for (shift in 0..21 step 7) {
                val value = byte()
                result = result or ((value and 127) shl shift)
                if (value < 128) return result
            }
            error("oversize")
        }
        if (length() != base.size) return null
        val outputSize = length().takeIf { it in 0..600_000 } ?: return null
        val output = ByteArray(outputSize)
        var position = 0
        while (index < data.size) {
            val op = byte()
            if (op == 0) return null
            if (op and 128 == 0) {
                if (op > data.size - index || op > output.size - position) return null
                data.copyInto(output, position, index, index + op)
                index += op
                position += op
            } else {
                var offset = 0L
                var size = 0
                for (i in 0..3) if (op and (1 shl i) != 0) offset += byte().toLong() shl (8 * i)
                for (i in 0..2) if (op and (16 shl i) != 0) size += byte() shl (8 * i)
                if (size == 0) size = 65536
                if (offset > base.size || size > base.size - offset || size > output.size - position) return null
                base.copyInto(output, position, offset.toInt(), offset.toInt() + size)
                position += size
            }
        }
        return output.takeIf { position == it.size }
    }

    companion object {
        private fun digest(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-1").digest(bytes)
        fun open(idx: ByteArray, pack: ByteArray): PackedGitObjects? {
            if (idx.size < 1072 || pack.size < 32) return null
            val index = ByteBuffer.wrap(idx)
            val bin = ByteBuffer.wrap(pack)
            if (index.int != 0xff744f63.toInt() || index.int != 2 || bin.int != 0x5041434b || bin.int != 2) return null
            val count = index.getInt(1028)
            if (count <= 0 || count != bin.int || idx.size.toLong() != 1072L + 28L * count) return null
            val packChecksum = pack.copyOfRange(pack.size - 20, pack.size)
            if (!digest(pack.copyOf(pack.size - 20)).contentEquals(packChecksum) ||
                !idx.copyOfRange(idx.size - 40, idx.size - 20).contentEquals(packChecksum) ||
                !digest(idx.copyOf(idx.size - 20)).contentEquals(idx.copyOfRange(idx.size - 20, idx.size))) return null
            return PackedGitObjects(idx, pack, count)
        }
    }
}
