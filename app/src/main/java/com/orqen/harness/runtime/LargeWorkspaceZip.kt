package com.orqen.harness.runtime

import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes
import java.util.zip.CRC32
import java.util.zip.ZipFile

/** Local streaming only; archive bodies and image bytes never enter a model message here. */
internal object LargeWorkspaceZip {
    const val MAX_ARCHIVE_BYTES = 10L * 1024 * 1024 * 1024
    const val MAX_OUTPUT_BYTES = 24L * 1024 * 1024 * 1024
    const val MAX_ENTRIES = 50_000
    private const val MAX_CENTRAL_BYTES = 32L * 1024 * 1024
    const val SPACE_RESERVE = 256L * 1024 * 1024
    const val BUFFER_SIZE = 128 * 1024
    private const val U32 = 0xffff_ffffL

    data class Extraction(val files: Int, val bytes: Long, val omittedProtectedEntries: Int = 0)

    private val additionalProjectMetadata = setOf(".hg", ".svn", ".bzr", ".jj", "_darcs", "cvs")

    private fun protectedProjectImportMember(name: String): Boolean {
        val parts = name.lowercase().split('/')
        return protectedMember(name) || parts.any { it in additionalProjectMetadata } ||
            parts.zipWithNext().any { (parent, child) ->
                parent == ".ai" && child in setOf("imports", "chat-attachments")
            }
    }

    fun safeMember(name: String): Boolean = name.length in 1..350 && name.split('/').let { parts ->
        parts.size <= 32 && parts.all { part ->
            part.isNotBlank() && part != "." && part != ".." && part.toByteArray().size <= 255 &&
                part.none { it == '\\' || it == ':' || it.isISOControl() }
        }
    }

    fun protectedMember(name: String): Boolean = name.split('/').any {
        ProtectedProjectPath.isProtected(it) || it.equals(".orqen", true) || it.equals("attachments", true)
    }

    /**
     * Bound the central directory before Java/Android ZipFile builds its native/heap index.
     * Single-file ZIP and ZIP64 only, with checked offsets. Bodies are not scanned here.
     */
    fun validateIndex(path: Path) {
        require(Files.isRegularFile(path, NOFOLLOW_LINKS) && !Files.isSymbolicLink(path) &&
            Files.size(path) in 22L..MAX_ARCHIVE_BYTES) { "Use a regular ZIP up to 10 GiB." }
        RandomAccessFile(path.toFile(), "r").use { file ->
            fun slice(at: Long, bytes: Int): ByteBuffer {
                require(at >= 0 && bytes.toLong() <= file.length() - at) { "Invalid ZIP directory offset." }
                val data = ByteArray(bytes)
                file.seek(at)
                file.readFully(data)
                return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            }
            val tailBytes = minOf(65557L, file.length()).toInt()
            val tailStart = file.length() - tailBytes
            val tail = slice(tailStart, tailBytes)
            val end = (tailBytes - 22 downTo 0).firstOrNull {
                tail.getInt(it) == 0x06054b50 && (tail.getShort(it + 20).toInt() and 65535) == tailBytes - it - 22
            } ?: throw IllegalArgumentException("Invalid or incomplete ZIP directory.")
            require(tail.getShort(end + 4).toInt() == 0 && tail.getShort(end + 6).toInt() == 0) {
                "Split ZIP archives are not supported."
            }
            var count = (tail.getShort(end + 10).toInt() and 65535).toLong()
            var size = tail.getInt(end + 12).toLong() and U32
            var offset = tail.getInt(end + 16).toLong() and U32
            var boundary = tailStart + end
            if (count == 65535L || size == U32 || offset == U32) {
                val loc = slice(boundary - 20, 20)
                require(loc.getInt(0) == 0x07064b50 && loc.getInt(4) == 0 && loc.getInt(16) == 1) {
                    "Invalid or split ZIP64 archive."
                }
                val at = loc.getLong(8)
                val record = slice(at, 56)
                val length = record.getLong(4)
                require(record.getInt(0) == 0x06064b50 && length >= 44 && length == boundary - 20 - at - 12 &&
                    record.getInt(16) == 0 && record.getInt(20) == 0 &&
                    record.getLong(24) == record.getLong(32)) { "Invalid ZIP64 directory." }
                count = record.getLong(32)
                size = record.getLong(40)
                offset = record.getLong(48)
                boundary = at
            } else {
                require((tail.getShort(end + 8).toInt() and 65535).toLong() == count) { "Split ZIP archive." }
            }
            require(count in 1..MAX_ENTRIES.toLong() && size in (46 * count)..MAX_CENTRAL_BYTES &&
                offset >= 0 && offset <= boundary && size == boundary - offset) {
                "ZIP index is invalid or exceeds the entry/metadata limit."
            }
            // Don't trust the declared count alone: bound actual directory rows and require their sizes to agree.
            val header = ByteArray(46)
            val bytes = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            var cursor = offset
            repeat(count.toInt()) {
                require(boundary - cursor >= header.size) { "Incomplete ZIP directory." }
                file.seek(cursor)
                file.readFully(header)
                require(bytes.getInt(0) == 0x02014b50 && bytes.getShort(34).toInt() == 0) { "Invalid ZIP entry header." }
                cursor += header.size + listOf(28, 30, 32).sumOf { bytes.getShort(it).toInt() and 65535 }
                require(cursor <= boundary) { "Invalid ZIP entry size." }
            }
            require(cursor == boundary) { "ZIP index entry count did not match." }
        }
    }

    /** Managed extraction keeps its fail-closed behavior for protected entries. */
    fun extract(source: Path, destination: Path, prefix: String? = null,
                check: () -> Unit = {}, progress: (Long) -> Unit = {}): Extraction =
        extractChecked(source, destination, prefix, check, progress, omitProjectMetadata = false)

    /**
     * Stage a new project using non-protected members only. The caller must show omissions
     * before publishing and must not retain or attach the source ZIP if any were omitted.
     */
    fun stageProjectImport(source: Path, destination: Path,
                           check: () -> Unit = {}): Extraction =
        extractChecked(source, destination, null, check, {}, omitProjectMetadata = true)

    /** Newly allocated sibling tree; no entry may create a symlink or replace an existing file. */
    private fun extractChecked(source: Path, destination: Path, prefix: String?,
                               check: () -> Unit, progress: (Long) -> Unit,
                               omitProjectMetadata: Boolean): Extraction {
        require(prefix == null || safeMember(prefix) && !protectedMember(prefix)) { "Use an exact ZIP directory name." }
        val parent = destination.parent
        require(parent.toRealPath() == parent && Files.isDirectory(parent, NOFOLLOW_LINKS) &&
            !Files.exists(destination, NOFOLLOW_LINKS)) { "Choose a new folder inside the workspace." }
        val parentIdentity = Files.readAttributes(parent, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        val sourceIdentity = Files.readAttributes(source, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        validateIndex(source)
        val budget = (parent.toFile().usableSpace - SPACE_RESERVE).coerceAtLeast(0L).coerceAtMost(MAX_OUTPUT_BYTES)
        return ZipFile(source.toFile()).use { zip ->
            val selected = linkedMapOf<String, java.util.zip.ZipEntry>()
            var planned = 0L
            var omittedProtectedEntries = 0
            for (entry in zip.entries()) {
                check()
                val raw = entry.name.removeSuffix("/")
                require(safeMember(raw)) { "ZIP contains an unsafe path." }
                if (prefix != null && !raw.startsWith("$prefix/")) continue
                val name = if (prefix == null) raw else raw.removePrefix("$prefix/")
                if (omitProjectMetadata && protectedProjectImportMember(raw)) {
                    omittedProtectedEntries++
                    continue
                }
                require(!protectedMember(raw)) { "The selected ZIP contains protected metadata or credentials." }
                if (name == "__MACOSX" || name.startsWith("__MACOSX/") || name.substringAfterLast('/') == ".DS_Store") continue
                require(selected.put(name, entry) == null) { "ZIP contains duplicate paths." }
                if (!entry.isDirectory) {
                    require(entry.size in 0..budget - planned && entry.crc >= 0) {
                        "Insufficient free space or the extracted data exceeds 24 GiB."
                    }
                    planned += entry.size
                }
            }
            require(selected.values.any { !it.isDirectory }) {
                if (omittedProtectedEntries > 0) "No importable files remain after omitting protected ZIP entries."
                else "No files found in the selected ZIP folder."
            }
            // Refuse directory/file collisions before writing even if the ZIP entries are out of order.
            for (name in selected.keys) {
                var ancestor = name.substringBeforeLast('/', "")
                while (ancestor.isNotEmpty()) {
                    require(selected[ancestor]?.isDirectory != false) { "ZIP paths conflict." }
                    ancestor = ancestor.substringBeforeLast('/', "")
                }
            }
            val stage = Files.createTempDirectory(parent, ".orqen-unzip-")
            try {
                val buffer = ByteArray(BUFFER_SIZE)
                var total = 0L
                var files = 0
                for ((name, entry) in selected) {
                    check()
                    val target = stage.resolve(name)
                    if (entry.isDirectory) Files.createDirectories(target)
                    else {
                        Files.createDirectories(target.parent)
                        val crc = CRC32()
                        var size = 0L
                        zip.getInputStream(entry).use { input ->
                            Files.newOutputStream(target, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
                                while (true) {
                                    check()
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    require(n.toLong() <= entry.size - size && n.toLong() <= budget - total) {
                                        "ZIP exceeded its checked expansion size."
                                    }
                                    out.write(buffer, 0, n)
                                    crc.update(buffer, 0, n)
                                    size += n
                                    total += n
                                    progress(total)
                                }
                            }
                        }
                        require(size == entry.size && crc.value == entry.crc) { "ZIP file failed CRC or size check." }
                        files++
                    }
                }
                check()
                val current = Files.readAttributes(source, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
                val currentParent = Files.readAttributes(parent, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
                require(parent.toRealPath() == parent && currentParent.fileKey() == parentIdentity.fileKey() &&
                    current.isRegularFile && current.fileKey() == sourceIdentity.fileKey() &&
                    current.size() == sourceIdentity.size() && current.lastModifiedTime() == sourceIdentity.lastModifiedTime()) {
                    "ZIP or destination changed; extraction was not published."
                }
                // No REPLACE_EXISTING; never merge into an existing asset directory.
                Files.move(stage, destination)
                Extraction(files, total, omittedProtectedEntries)
            } finally {
                stage.toFile().deleteRecursively()
            }
        }
    }
}
