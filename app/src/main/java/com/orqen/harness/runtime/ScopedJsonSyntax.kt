package com.orqen.harness.runtime

import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.READ
import java.nio.file.attribute.BasicFileAttributeView
import java.security.MessageDigest

/** A bounded, descriptor-relative validation. No subprocess, imports, or project code. */
internal object ScopedJsonSyntax {
    private const val LIMIT = 96 * 1024

    fun check(root: Path, relative: String, stillBound: () -> Boolean): String {
        require(stillBound())
        val path = root.toAbsolutePath().normalize()
        val reference = path.fileSystem.getPath(relative)
        require(!reference.isAbsolute && relative.split('/').all {
            it.isNotBlank() && !it.startsWith('.') && '\\' !in it && ':' !in it &&
                it.none(Char::isISOControl) && !ProtectedProjectPath.isProtected(it)
        })
        require(relative.endsWith(".json", ignoreCase = true))
        val parts = path.toList() + reference.toList()
        require(parts.size in 1..64)
        val captured = Files.newDirectoryStream(path.root).use { rootFd ->
            @Suppress("UNCHECKED_CAST")
            val secure = rootFd as? SecureDirectoryStream<Path>
                ?: error("Secure workspace reads unavailable.")
            fun readAt(fd: SecureDirectoryStream<Path>, index: Int): ByteArray {
                if (index != parts.lastIndex)
                    return fd.newDirectoryStream(parts[index], NOFOLLOW_LINKS).use { readAt(it, index + 1) }
                val name = parts[index]
                val view = fd.getFileAttributeView(name, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)
                val before = view.readAttributes()
                require(before.isRegularFile && before.size() in 1..LIMIT.toLong())
                fun read(): ByteArray = fd.newByteChannel(name, setOf(READ, NOFOLLOW_LINKS)).use { ch ->
                    val buffer = ByteBuffer.allocate(LIMIT + 1)
                    while (buffer.hasRemaining() && ch.read(buffer) > 0) Unit
                    require(buffer.position().toLong() == before.size())
                    buffer.array().copyOf(buffer.position())
                }
                val first = read()
                require(first.contentEquals(read()))
                val after = view.readAttributes()
                require(after.isRegularFile && before.fileKey() == after.fileKey() &&
                    before.lastModifiedTime() == after.lastModifiedTime() && before.size() == after.size())
                return first
            }
            readAt(secure, 0)
        }
        val valid = runCatching { Parser(captured.decodeToString(throwOnInvalidSequence = true)).parse() }.isSuccess
        require(stillBound())
        val hash = MessageDigest.getInstance("SHA-256").digest(captured).joinToString("") { "%02x".format(it) }
        return if (valid) "Syntax check passed. Strict JSON only; not a test or build. SHA-256: $hash"
        else "Syntax check failed: invalid JSON, UTF-8, or maximum nesting exceeded. SHA-256: $hash"
    }

    private class Parser(private val text: String) {
        private var i = 0
        private fun peek() = text.getOrNull(i) ?: '\u0000'
        private fun ws() { while (peek() in " \t\r\n") i++ }
        private fun take(c: Char): Boolean = (peek() == c).also { if (it) i++ }
        private fun literal(s: String) { require(text.startsWith(s, i)); i += s.length }
        fun parse() { value(0); ws(); require(i == text.length) }
        private fun value(depth: Int) {
            require(depth < 64)
            ws()
            when (peek()) {
                't' -> literal("true")
                'f' -> literal("false")
                'n' -> literal("null")
                '"' -> quoted()
                '{', '[' -> {
                    val obj = take('{')
                    val end = if (obj) '}' else ']'
                    if (!obj) i++
                    ws()
                    if (!take(end)) {
                        do {
                            ws()
                            if (obj) { quoted(); ws(); require(take(':')) }
                            value(depth + 1)
                            ws()
                        } while (take(','))
                        require(take(end))
                    }
                }
                else -> {
                    take('-')
                    if (!take('0')) { require(peek() in '1'..'9'); digits() }
                    if (take('.')) digits()
                    if (take('e') || take('E')) {
                        if (!take('+')) take('-')
                        digits()
                    }
                }
            }
        }
        private fun digits() {
            require(peek() in '0'..'9')
            while (peek() in '0'..'9') i++
        }
        private fun quoted() {
            require(take('"'))
            while (!take('"')) {
                require(peek() >= ' ' && i < text.length)
                if (take('\\')) {
                    if (take('u')) repeat(4) {
                        require(peek() in "0123456789abcdefABCDEF")
                        i++
                    } else { require(peek() in "\\\"/bfnrt"); i++ }
                } else i++
            }
        }
    }
}
