package com.orqen.harness.runtime

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

/** Explicit local uploads only. Picker data is staged and never published by the agent. */
internal object WorkspaceUpload {
    enum class Choice { REPLACE, KEEP_BOTH, SKIP }
    data class Conflict(val name: String, val folder: Boolean, val changes: Int, val canReplace: Boolean)
    enum class Outcome { SAVED, IDENTICAL, SKIPPED }
    data class Result(val name: String, val outcome: Outcome)
    class RecoveryRequired(cause: Throwable) : IllegalStateException("Upload rollback requires recovery.", cause)
    private data class Stamp(val directory: Boolean, val hash: String? = null)
    private data class Entry(val relative: String, val directory: Boolean, val incoming: Path,
                             val expected: Stamp?, val unchanged: Boolean)

    fun parent(root: Path, relative: String): Path? {
        if (relative.isNotEmpty() && (!LargeWorkspaceZip.safeMember(relative) ||
                LargeWorkspaceZip.protectedMember(relative))) return null
        return ProjectLocalFiles.resolve(root, relative)?.takeIf { Files.isDirectory(it, NOFOLLOW_LINKS) }
    }

    private fun safeName(name: String) =
        '/' !in name && !name.startsWith(".orqen-upload-", ignoreCase = true) &&
            LargeWorkspaceZip.safeMember(name) && !LargeWorkspaceZip.protectedMember(name)

    fun stageFile(destination: Path, check: () -> Unit, open: () -> java.io.InputStream) {
        val limit = (destination.parent.toFile().usableSpace - LargeWorkspaceZip.SPACE_RESERVE)
            .coerceIn(0L, LargeWorkspaceZip.MAX_ARCHIVE_BYTES)
        var written = 0L
        val bytes = ByteArray(LargeWorkspaceZip.BUFFER_SIZE)
        Files.newOutputStream(destination, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
            open().use { input ->
                while (true) {
                    check()
                    val size = input.read(bytes)
                    if (size < 0) break
                    require(size <= limit - written) { "The upload exceeds 10 GiB or device storage is full." }
                    out.write(bytes, 0, size)
                    written += size
                }
            }
        }
    }

    suspend fun publish(
        root: Path, relativeParent: String, stage: Path, name: String,
        check: () -> Unit, beforeWrite: () -> Unit, decide: suspend (Conflict) -> Choice,
    ): Result {
        require(safeName(name)) { "The selected name is unsafe or reserved." }
        val parent = parent(root, relativeParent) ?: error("The project folder no longer exists.")
        val identity = attrs(parent)
        require(stage.parent.parent == parent && !Files.isSymbolicLink(stage.parent)) { "Invalid upload stage." }
        val folder = Files.isDirectory(stage, NOFOLLOW_LINKS)
        val target = parent.resolve(name)
        fun guard() {
            check()
            beforeWrite()
            require(parent(root, relativeParent) == parent && attrs(parent).let {
                it.isDirectory && it.fileKey() == identity.fileKey() && it.creationTime() == identity.creationTime()
            }) { "The project folder changed. Select the upload again." }
        }
        fun publishNew(path: Path): Result {
            guard()
            Files.move(stage, path) // no replace: if a file appeared meanwhile, fail rather than clobber it
            return Result(path.fileName.toString(), Outcome.SAVED)
        }
        guard()
        val old = stamp(target, check) ?: return publishNew(target)
        val shapeConflict: Boolean
        val entries: List<Entry>
        if (old.directory != folder) {
            entries = emptyList()
            shapeConflict = true
        } else if (!folder) {
            val same = stamp(stage, check) == old
            if (same) return Result(name, Outcome.IDENTICAL)
            entries = listOf(Entry("", false, stage, old, false))
            shapeConflict = false
        } else {
            val scanned = mutableListOf<Entry>()
            val blocked = mutableSetOf<String>()
            var incompatible = false
            Files.walk(stage).use { paths ->
                val pathsInOrder = paths.iterator()
                while (pathsInOrder.hasNext()) {
                    check()
                    val incoming = pathsInOrder.next()
                    if (incoming == stage) continue
                    val rel = stage.relativize(incoming).joinToString("/") { it.toString() }
                    require(LargeWorkspaceZip.safeMember(rel) && !LargeWorkspaceZip.protectedMember(rel))
                    if (generateSequence(rel.substringBeforeLast('/', "")) { it.substringBeforeLast('/', "").takeIf(String::isNotEmpty) }
                            .any { it in blocked }) continue
                    val directory = Files.isDirectory(incoming, NOFOLLOW_LINKS)
                    // A missing ancestor is normal for new subtrees, but a linked ancestor is never read.
                    var cursor = target
                    val destination = target.resolve(rel)
                    require(!Files.isSymbolicLink(cursor)) { "A workspace entry is unsafe." }
                    for (segment in target.relativize(destination.parent)) {
                        cursor = cursor.resolve(segment)
                        require(!Files.isSymbolicLink(cursor)) { "A workspace entry is unsafe." }
                    }
                    val current = stamp(destination, check)
                    if (current != null && current.directory != directory) {
                        incompatible = true
                        blocked += rel
                    }
                    scanned += Entry(rel, directory, incoming, current,
                        current != null && (directory && current.directory || !directory && stamp(incoming, check) == current))
                }
            }
            entries = scanned
            shapeConflict = incompatible
        }
        val changes = entries.filterNot(Entry::unchanged)
        val changedExisting = changes.count { it.expected != null }
        if (!shapeConflict && changes.isEmpty()) return Result(name, Outcome.IDENTICAL)
        val choice = if (changedExisting != 0 || shapeConflict) {
            decide(Conflict(name, folder, changedExisting.coerceAtLeast(1), !shapeConflict))
        } else Choice.REPLACE
        when (choice) {
            Choice.SKIP -> return Result(name, Outcome.SKIPPED)
            Choice.KEEP_BOTH -> return publishNew(numbered(parent, name, folder))
            Choice.REPLACE -> require(!shapeConflict) { "A file and a folder cannot replace one another." }
        }

        val backups = mutableListOf<Pair<Path, Path?>>()
        try {
            // Revalidate observed values, not merely size or last-modified time.
            guard()
            require(stamp(target, check) == old) { "The target changed. Select the upload again." }
            for (entry in changes) {
                guard()
                val path = if (entry.relative.isEmpty()) target else target.resolve(entry.relative)
                val parentPath = root.relativize(path.parent).joinToString("/") { it.toString() }
                require(parent(root, parentPath) == path.parent) { "The target folder changed." }
                require(stamp(path, check) == entry.expected) { "The target changed. Select the upload again." }
                if (entry.directory) {
                    Files.createDirectory(path)
                    backups += path to null
                } else if (entry.expected == null) {
                    Files.move(entry.incoming, path)
                    backups += path to null
                } else {
                    val backup = stage.parent.resolve("backup-${backups.size}")
                    // Preserve the old data on the same volume, including on filesystems without hard links.
                    try { Files.createLink(backup, path) }
                    catch (_: java.io.IOException) { Files.copy(path, backup, NOFOLLOW_LINKS) }
                    catch (_: UnsupportedOperationException) { Files.copy(path, backup, NOFOLLOW_LINKS) }
                    Files.move(entry.incoming, path, ATOMIC_MOVE, REPLACE_EXISTING)
                    backups += path to backup
                }
            }
        } catch (failure: Throwable) {
            var recoveryRequired = false
            for ((path, backup) in backups.asReversed()) {
                runCatching {
                    val parentPath = root.relativize(path.parent).joinToString("/") { it.toString() }
                    require(parent(root, parentPath) == path.parent)
                    if (backup == null) Files.deleteIfExists(path)
                    else Files.move(backup, path, ATOMIC_MOVE, REPLACE_EXISTING)
                }.onFailure {
                    failure.addSuppressed(it)
                    if (backup != null && Files.exists(backup, NOFOLLOW_LINKS)) recoveryRequired = true
                }
            }
            if (recoveryRequired) throw RecoveryRequired(failure)
            throw failure
        }
        return Result(name, Outcome.SAVED)
    }

    private fun attrs(path: Path) = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)

    private fun stamp(path: Path, check: () -> Unit): Stamp? {
        val info = try { attrs(path) } catch (_: java.nio.file.NoSuchFileException) { return null }
        require(!info.isSymbolicLink && (info.isDirectory || info.isRegularFile)) { "A workspace entry is unsafe." }
        if (info.isDirectory) return Stamp(true)
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(LargeWorkspaceZip.BUFFER_SIZE)
        Files.newInputStream(path, READ, NOFOLLOW_LINKS).use { stream ->
            while (true) {
                check()
                val size = stream.read(buffer)
                if (size < 0) break
                digest.update(buffer, 0, size)
            }
        }
        return Stamp(false, digest.digest().joinToString("") { "%02x".format(it) })
    }

    private fun numbered(parent: Path, original: String, folder: Boolean): Path {
        val dot = if (folder) -1 else original.lastIndexOf('.')
        val extension = if (dot > 0) original.substring(dot).takeIf { it.toByteArray().size <= 64 }.orEmpty() else ""
        val stem = if (extension.isNotEmpty()) original.substring(0, dot) else original
        var remaining = 255 - extension.toByteArray().size - 6 // "-50000"
        val shortStem = buildString {
            for (cp in stem.codePoints().toArray()) {
                val part = String(Character.toChars(cp))
                val size = part.toByteArray().size
                if (remaining < size) break
                append(part)
                remaining -= size
            }
        }
        return (2..50_000).asSequence().map { parent.resolve("$shortStem-$it$extension") }
            .firstOrNull { Files.notExists(it, NOFOLLOW_LINKS) } ?: error("No unused name is available.")
    }
}
