package com.orqen.harness.runtime

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes

/** Explicit local owner operations. Replacing existing content requires a separately confirmed merge. */
internal object WorkspaceTransfer {
    enum class Mode { COPY, MOVE }
    enum class Problem {
        UNAVAILABLE, PROTECTED, MISSING, UNSAFE, CHANGED, SAME_FOLDER, INSIDE_SELECTION, COLLISION, MERGE_REQUIRED, RECOVERY,
    }
    class Rejected(val problem: Problem, val entry: String = "", cause: Exception? = null) :
        IllegalStateException(problem.name, cause)

    private const val STAGE_PREFIX = ".orqen-transfer-"
    private val stagingPrefixes = listOf(STAGE_PREFIX, ".orqen-upload-", ".orqen-unzip-",
        ".orqen-pending-", ".orqen-recovery-")
    private val reservedSegments = setOf(".git", ".signing")
    private val reservedRoots = setOf(".claude", ".claude.json", "attachments")
    private val reservedOrqen = setOf("imports", "state", "logs", "cache", "work")
    private val reservedAi = setOf("imports", "chat-attachments")

    fun stagingName(name: String): Boolean = name.startsWith(STAGE_PREFIX, ignoreCase = true)

    /** Local user gesture only: unlike imports and AI tools, ordinary project configuration is
     * not an error. No rule here changes what those tools or Git publication may read or send. */
    private fun relativeParts(relative: String): List<String> =
        relative.takeUnless(String::isEmpty)?.split('/').orEmpty().also { parts ->
            if (relative.toByteArray().size > 4095 || parts.any {
                it.isEmpty() || it in setOf(".", "..") || it.toByteArray().size > 255 ||
                    it.any { c -> c == '\\' || c == ':' || c.isISOControl() }
            }) throw Rejected(Problem.UNSAFE, relative)
        }

    private fun requireOwnerPath(relative: String) {
        val parts = relativeParts(relative).map { it.lowercase(java.util.Locale.ROOT) }
        if (parts.any { name -> name in reservedSegments || stagingPrefixes.any { name.startsWith(it) } } ||
            parts.firstOrNull() in reservedRoots ||
            (parts.firstOrNull() == ".ai" && parts.getOrNull(1) in reservedAi) ||
            (parts.firstOrNull() == ".orqen" && parts.getOrNull(1) in reservedOrqen)
        ) throw Rejected(Problem.PROTECTED, relative)
    }

    fun allowed(relative: String): Boolean = relative.isNotEmpty() &&
        runCatching { requireOwnerPath(relative) }.isSuccess

    /** Resolve only existing, canonical paths under the already pinned project root. This is
     * also used for rollback's private stage, where the owner's path policy is not applicable. */
    private fun existingPath(root: Path, relative: String): Path {
        try {
            if (!Files.isDirectory(root, NOFOLLOW_LINKS) || root.toRealPath() != root)
                throw Rejected(Problem.CHANGED)
            var path = root
            for (part in relativeParts(relative)) {
                path = path.resolve(part)
                if (Files.isSymbolicLink(path)) throw Rejected(Problem.UNSAFE, relative)
            }
            if (path.toRealPath() != path) throw Rejected(Problem.UNSAFE, relative)
            return path
        } catch (missing: java.nio.file.NoSuchFileException) {
            throw Rejected(Problem.MISSING, relative, missing)
        } catch (denied: java.nio.file.AccessDeniedException) {
            throw Rejected(Problem.UNSAFE, relative, denied)
        } catch (wrongType: java.nio.file.NotDirectoryException) {
            throw Rejected(Problem.UNSAFE, relative, wrongType)
        }
    }

    private fun destinationOrThrow(root: Path, relative: String): Path {
        requireOwnerPath(relative)
        return existingPath(root, relative).also {
            if (!Files.isDirectory(it, NOFOLLOW_LINKS)) throw Rejected(Problem.UNSAFE, relative)
        }
    }

    fun contains(ancestor: String, candidate: String): Boolean =
        candidate == ancestor || candidate.startsWith("$ancestor/")

    fun topLevel(paths: Set<String>): Set<String> = paths.filterTo(linkedSetOf()) { path ->
        var parent = path.substringBeforeLast('/', "")
        while (parent.isNotEmpty()) {
            if (parent in paths) return@filterTo false
            parent = parent.substringBeforeLast('/', "")
        }
        true
    }

    fun destination(root: Path, relative: String): Path? =
        runCatching { destinationOrThrow(root, relative) }.getOrNull()

    private data class Identity(val token: Any, val directory: Boolean, val regularFile: Boolean)
    private data class Stamp(val identity: Identity, val attrs: BasicFileAttributes) {
        fun sameSource(now: Stamp): Boolean = identity == now.identity && (!attrs.isRegularFile ||
            attrs.size() == now.attrs.size() && attrs.lastModifiedTime() == now.attrs.lastModifiedTime())
    }
    private data class Entry(val relative: String, val path: Path, val stamp: Stamp)
    private fun attributes(path: Path): BasicFileAttributes =
        Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)

    fun run(
        root: Path,
        selection: Set<String>,
        destinationPath: String,
        mode: Mode,
        check: () -> Unit = {},
        readAttributes: (Path) -> BasicFileAttributes = ::attributes,
        fallbackKey: (Path) -> Any? = { null },
        reportMerge: Boolean = false,
        mergeApproved: Boolean = false,
        beforePublish: () -> Unit = {},
    ): Int {
        if (selection.isEmpty()) throw Rejected(Problem.UNAVAILABLE)
        selection.forEach { entry ->
            if (entry.isEmpty()) throw Rejected(Problem.UNSAFE)
            requireOwnerPath(entry)
        }
        fun snapshot(path: Path): Stamp {
            val attrs = readAttributes(path)
            // Some Android filesystems expose a change timestamp as creationTime. It changes
            // when this operation creates staging or publishes a child. Pin the inode instead.
            val key = attrs.fileKey() ?: fallbackKey(path)
                ?: throw Rejected(Problem.UNAVAILABLE)
            return Stamp(Identity(key, attrs.isDirectory, attrs.isRegularFile), attrs)
        }
        val parent = destinationOrThrow(root, destinationPath)
        val parentIdentity = snapshot(parent).identity
        val entries = topLevel(selection).map { relative ->
            check()
            val source = existingPath(root, relative)
            val stamp = snapshot(source)
            if (!stamp.identity.directory && !stamp.identity.regularFile) throw Rejected(Problem.UNSAFE, relative)
            if (parent.startsWith(source)) throw Rejected(Problem.INSIDE_SELECTION, relative)
            Entry(relative, source, stamp)
        }.filterNot { it.path.parent == parent }
        if (entries.isEmpty()) throw Rejected(Problem.SAME_FOLDER)
        val targets = entries.map { parent.resolve(it.path.fileName) }
        val names = mutableSetOf<Path>()
        val conflicts = targets.filter { target ->
            if (!names.add(target)) throw Rejected(Problem.COLLISION, target.fileName.toString())
            if (entries.any { e -> e.path.startsWith(target) || target.startsWith(e.path) })
                throw Rejected(Problem.INSIDE_SELECTION, relative(root, target))
            Files.exists(target, NOFOLLOW_LINKS)
        }
        fun guard() {
            check()
            beforePublish()
            if (destinationOrThrow(root, destinationPath) != parent || snapshot(parent).identity != parentIdentity) {
                throw Rejected(Problem.CHANGED, destinationPath)
            }
        }
        guard()
        if (conflicts.isNotEmpty()) {
            val first = conflicts.first()
            if (!reportMerge && !mergeApproved) throw Rejected(Problem.COLLISION, first.fileName.toString())
            // Reject file/folder mismatches and unsafe existing entries before offering replacement.
            for (target in conflicts) {
                val rel = relative(root, target)
                requireOwnerPath(rel)
                val prior = snapshot(existingPath(root, rel))
                val from = entries[targets.indexOf(target)].stamp
                if (prior.identity.directory != from.identity.directory ||
                    prior.identity.regularFile != from.identity.regularFile)
                    throw Rejected(Problem.COLLISION, rel)
            }
            if (!mergeApproved) throw Rejected(Problem.MERGE_REQUIRED, first.fileName.toString())
            return merge(root, entries, targets, parent, mode, check, ::snapshot, ::guard)
        }
        val stage = if (mode == Mode.COPY) Files.createTempDirectory(parent, STAGE_PREFIX) else null
        val published = mutableListOf<Pair<Path, Path>>()
        var retainStage = false
        try {
            for ((index, entry) in entries.withIndex()) {
                // Walk does not follow symlinks. Check every descendant before a directory can move,
                // so workspace control paths or a symlink do not travel inside a folder.
                val stagedRoot = stage?.resolve(index.toString())
                Files.walk(entry.path).use { stream ->
                    val iterator = stream.iterator()
                    while (iterator.hasNext()) {
                        check()
                        val source = iterator.next()
                        val relative = root.relativize(source).joinToString("/") { it.toString() }
                        requireOwnerPath(relative)
                        if (existingPath(root, relative) != source) throw Rejected(Problem.CHANGED, relative)
                        val relocated = root.relativize(targets[index].resolve(entry.path.relativize(source)))
                            .joinToString("/") { it.toString() }
                        requireOwnerPath(relocated)
                        val stamp = snapshot(source)
                        if (!stamp.identity.directory && !stamp.identity.regularFile)
                            throw Rejected(Problem.UNSAFE, relative)
                        if (stagedRoot != null) {
                            val staged = stagedRoot.resolve(entry.path.relativize(source))
                            if (stamp.identity.directory) Files.createDirectory(staged)
                            else copyFile(source, staged, stamp, check, ::snapshot)
                        }
                    }
                }
            }
            guard()
            // Validate all originals and destinations again before the first publish. File moves
            // below deliberately omit REPLACE_EXISTING even if another writer appears afterward.
            for ((index, entry) in entries.withIndex()) {
                if (existingPath(root, entry.relative) != entry.path ||
                    !entry.stamp.sameSource(snapshot(entry.path))) throw Rejected(Problem.CHANGED, entry.relative)
                if (Files.exists(targets[index], NOFOLLOW_LINKS))
                    throw Rejected(Problem.COLLISION, targets[index].fileName.toString())
            }
            for ((index, entry) in entries.withIndex()) {
                guard()
                val from = stage?.resolve(index.toString()) ?: entry.path
                val to = targets[index]
                Files.move(from, to)
                published += from to to
            }
            return entries.size
        } catch (failure: Exception) {
            var rollbackFailed = false
            for ((from, to) in published.asReversed()) {
                // Never overwrite a replacement at the original location during rollback.
                val restored = runCatching {
                    val parentRelative = root.relativize(from.parent).joinToString("/") { it.toString() }
                    val targetRelative = root.relativize(to).joinToString("/") { it.toString() }
                    kotlin.check(existingPath(root, parentRelative) == from.parent)
                    kotlin.check(existingPath(root, targetRelative) == to)
                    Files.move(to, from)
                }
                if (restored.isFailure) rollbackFailed = true
            }
            if (rollbackFailed) {
                retainStage = true
                throw Rejected(Problem.RECOVERY, destinationPath, failure)
            }
            throw failure
        } finally {
            if (!retainStage && stage != null && !Files.isSymbolicLink(stage) &&
                runCatching { stage.toRealPath() == stage }.getOrDefault(false)
            ) runCatching { Files.walk(stage).use { paths ->
                paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
            } }
        }
    }

    private fun relative(root: Path, path: Path): String =
        root.relativize(path).joinToString("/") { it.toString() }

    private fun validateTree(root: Path, source: Path, destination: Path?, check: () -> Unit) {
        Files.walk(source).use { stream ->
            val paths = stream.iterator()
            while (paths.hasNext()) {
                check()
                val item = paths.next()
                val rel = relative(root, item)
                requireOwnerPath(rel)
                val checked = existingPath(root, rel)
                if (!Files.isDirectory(checked, NOFOLLOW_LINKS) && !Files.isRegularFile(checked, NOFOLLOW_LINKS))
                    throw Rejected(Problem.UNSAFE, rel)
                if (destination != null) requireOwnerPath(relative(root, destination.resolve(source.relativize(item))))
            }
        }
    }

    private data class MergeWrite(
        val index: Int, val suffix: Path, val target: Path, val sourceStamp: Stamp,
        val parent: Identity, val old: Stamp?, val equal: Boolean,
    )

    /** Use same-workspace renames as an undo journal. Nothing untouched under the old tree
     * is deleted. Type conflicts/symlinks fail before moving the first source. */
    private fun merge(
        root: Path, entries: List<Entry>, targets: List<Path>, parent: Path, mode: Mode,
        check: () -> Unit, snapshot: (Path) -> Stamp, guard: () -> Unit,
    ): Int {
        val writes = mutableListOf<MergeWrite>()
        val mergedDirectories = linkedMapOf<Path, Identity>()
        fun plan(index: Int, source: Path, target: Path) {
            check()
            val rel = relative(root, target)
            val parentIdentity = snapshot(existingPath(root, relative(root, target.parent))).identity
            val stamp = snapshot(existingPath(root, relative(root, source)))
            val old = if (Files.exists(target, NOFOLLOW_LINKS)) snapshot(existingPath(root, rel)) else null
            if (old != null && (stamp.identity.directory != old.identity.directory ||
                    stamp.identity.regularFile != old.identity.regularFile)) throw Rejected(Problem.COLLISION, rel)
            if (old != null && stamp.identity.directory) {
                mergedDirectories[target] = old.identity
                Files.newDirectoryStream(source).use { children ->
                    for (child in children) plan(index, child, target.resolve(child.fileName))
                }
            } else {
                val equal = old != null && stamp.attrs.size() == old.attrs.size() && equalFileData(source, target, check)
                if (!stamp.sameSource(snapshot(source)) || (old != null && !old.sameSource(snapshot(target))))
                    throw Rejected(Problem.CHANGED, rel)
                writes += MergeWrite(index, entries[index].path.relativize(source), target, stamp, parentIdentity, old, equal)
            }
        }
        entries.forEachIndexed { index, entry ->
            validateTree(root, entry.path, targets[index], check)
            plan(index, entry.path, targets[index])
        }
        guard()
        return stagedOperation(root, parent) { stage, rename ->
            val payload = Files.createDirectory(stage.resolve("incoming"))
            val backups = Files.createDirectory(stage.resolve("previous"))
            entries.forEachIndexed { i, entry ->
                guard()
                val from = existingPath(root, entry.relative)
                if (!entry.stamp.sameSource(snapshot(from))) throw Rejected(Problem.CHANGED, entry.relative)
                val staged = payload.resolve(i.toString())
                if (mode == Mode.MOVE) rename(from, staged) else {
                    Files.walk(from).use { tree ->
                        val paths = tree.iterator()
                        while (paths.hasNext()) {
                            check()
                            val item = paths.next()
                            val rel = relative(root, item)
                            requireOwnerPath(rel)
                            val current = snapshot(existingPath(root, rel))
                            val to = staged.resolve(from.relativize(item))
                            if (current.identity.directory) Files.createDirectory(to)
                            else if (current.identity.regularFile) copyFile(item, to, current, check, snapshot)
                            else throw Rejected(Problem.UNSAFE, rel)
                        }
                    }
                }
            }
            mergedDirectories.forEach { (folder, identity) ->
                val rel = relative(root, folder)
                if (snapshot(existingPath(root, rel)).identity != identity) throw Rejected(Problem.CHANGED, rel)
            }
            writes.forEachIndexed { index, write ->
                guard()
                val rel = relative(root, write.target)
                val targetParent = existingPath(root, relative(root, write.target.parent))
                if (snapshot(targetParent).identity != write.parent) throw Rejected(Problem.CHANGED, rel)
                val present = Files.exists(write.target, NOFOLLOW_LINKS)
                if (present != (write.old != null) || (present &&
                        !checkNotNull(write.old).sameSource(snapshot(existingPath(root, rel)))))
                    throw Rejected(Problem.CHANGED, rel)
                val staged = payload.resolve(write.index.toString()).resolve(write.suffix)
                val current = snapshot(existingPath(root, relative(root, staged)))
                // Copies have a new inode; moves must retain the original.
                if (mode == Mode.MOVE && !write.sourceStamp.sameSource(current)) throw Rejected(Problem.CHANGED, rel)
                if (mode == Mode.COPY) {
                    val original = entries[write.index].path.resolve(write.suffix)
                    if (!write.sourceStamp.sameSource(snapshot(existingPath(root, relative(root, original)))) ||
                        current.attrs.isRegularFile && write.sourceStamp.attrs.size() != current.attrs.size())
                        throw Rejected(Problem.CHANGED, rel)
                }
                if (!write.equal) {
                    if (present) rename(write.target, backups.resolve(index.toString()))
                    rename(staged, write.target)
                }
            }
            entries.size
        }
    }

    private fun equalFileData(a: Path, b: Path, check: () -> Unit): Boolean {
        fun fill(input: java.io.InputStream, bytes: ByteArray): Int {
            var offset = 0
            while (offset < bytes.size) {
                check()
                val n = input.read(bytes, offset, bytes.size - offset)
                if (n < 0) break
                offset += n
            }
            return offset
        }
        val x = ByteArray(128 * 1024)
        val y = ByteArray(x.size)
        Files.newInputStream(a, READ, NOFOLLOW_LINKS).use { first ->
            Files.newInputStream(b, READ, NOFOLLOW_LINKS).use { second ->
                while (true) {
                    val n = fill(first, x)
                    if (fill(second, y) != n) return false
                    for (i in 0 until n) if (x[i] != y[i]) return false
                    if (n < x.size) return true
                }
            }
        }
    }

    /** The caller must confirm a review of the selected entries. Deletion is local only. */
    fun delete(
        root: Path, selection: Set<String>, check: () -> Unit = {},
        fallbackKey: (Path) -> Any? = { null }, beforeWrite: () -> Unit = {},
    ): Int {
        if (selection.isEmpty()) throw Rejected(Problem.UNAVAILABLE)
        selection.forEach {
            if (it.isEmpty()) throw Rejected(Problem.UNSAFE)
            requireOwnerPath(it)
        }
        fun identity(path: Path): Any = attributes(path).fileKey() ?: fallbackKey(path)
            ?: throw Rejected(Problem.UNAVAILABLE)
        val canonical = destinationOrThrow(root, "")
        val rootKey = identity(canonical)
        val entries = topLevel(selection).map { rel ->
            val path = existingPath(root, rel)
            validateTree(root, path, null, check)
            path to identity(path)
        }
        fun guard() {
            check(); beforeWrite()
            if (identity(destinationOrThrow(root, "")) != rootKey) throw Rejected(Problem.CHANGED)
        }
        guard()
        return stagedOperation(root, root) { stage, rename ->
            entries.forEachIndexed { i, (path, key) ->
                guard()
                val rel = relative(root, path)
                if (identity(existingPath(root, rel)) != key) throw Rejected(Problem.CHANGED, rel)
                rename(path, stage.resolve(i.toString()))
            }
            entries.size
        }
    }

    private fun stagedOperation(
        root: Path, parent: Path, operation: (Path, (Path, Path) -> Unit) -> Int,
    ): Int {
        val stage = Files.createTempDirectory(parent, STAGE_PREFIX)
        val journal = mutableListOf<Pair<Path, Path>>()
        var retain = false
        var committed = false
        try {
            val count = operation(stage) { from, to ->
                existingPath(root, relative(root, from))
                existingPath(root, relative(root, to.parent))
                Files.move(from, to)
                journal += from to to
            }
            committed = true
            return count
        } catch (failure: Exception) {
            for ((from, to) in journal.asReversed()) {
                if (runCatching {
                    existingPath(root, relative(root, from.parent))
                    existingPath(root, relative(root, to))
                    Files.move(to, from)
                }.isFailure) retain = true
            }
            if (retain) throw Rejected(Problem.RECOVERY, "", failure)
            throw failure
        } finally {
            if (!retain) {
                val removed = runCatching {
                    existingPath(root, relative(root, stage))
                    Files.walk(stage).use { paths ->
                        paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
                    }
                }.isSuccess
                if (committed && !removed) throw Rejected(Problem.RECOVERY)
            }
        }
    }

    private fun copyFile(
        source: Path, staged: Path, stamp: Stamp, check: () -> Unit, snapshot: (Path) -> Stamp,
    ) {
        val buffer = ByteArray(128 * 1024)
        Files.newInputStream(source, READ, NOFOLLOW_LINKS).use { input ->
            Files.newOutputStream(staged, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { output ->
                while (true) {
                    check()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
            }
        }
        if (!stamp.sameSource(snapshot(source)) || Files.size(staged) != stamp.attrs.size()) {
            throw Rejected(Problem.CHANGED, source.fileName.toString())
        }
        Files.setLastModifiedTime(staged, stamp.attrs.lastModifiedTime())
    }
}
