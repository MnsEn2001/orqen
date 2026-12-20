package com.orqen.harness.runtime

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.Locale

internal const val MANAGED_MOVE_PATH = "move_path"
internal const val MANAGED_CREATE_DIRECTORY = "create_directory"
internal val MANAGED_LAYOUT_TOOLS = setOf(MANAGED_MOVE_PATH, MANAGED_CREATE_DIRECTORY)

internal data class ManagedLayoutReceipt(val source: String, val destination: String, val sha256: String)

internal data class ManagedMoveIdentities(val root: Any, val destinationParent: Any, val sourceParent: Any?, val source: Any?)

internal fun interface ManagedWorkspaceMutation {
    fun mutate(root: Path, source: String?, destination: String, directory: Boolean, identities: ManagedMoveIdentities): Int
}

internal object ManagedWorkspaceNative : ManagedWorkspaceMutation {
    @JvmStatic private external fun mutateNative(
        root: ByteArray, source: ByteArray?, destination: ByteArray, directory: Boolean, identities: LongArray,
    ): Int

    // Android libcore and host UnixFileKey describe the device and inode from
    // the same stat as BasicFileAttributes. Do not guess at unfamiliar keys.
    private val unixKey = Regex("""\(dev=([0-9a-f]{1,16}),ino=(-?[0-9]{1,20})\)""")

    override fun mutate(root: Path, source: String?, destination: String, directory: Boolean,
                        identities: ManagedMoveIdentities): Int {
        val keys = longArrayOf(0, 0, 0, 0, 0, 0, 0, 0)
        val expected = listOf(identities.root, identities.destinationParent, identities.sourceParent, identities.source)
        for (index in expected.indices) {
            val key = expected[index] ?: if (source == null && index >= 2) continue else return 2
            val match = unixKey.matchEntire(key.toString()) ?: return 2
            keys[index * 2] = match.groupValues[1].toULongOrNull(16)?.toLong() ?: return 2
            keys[index * 2 + 1] = match.groupValues[2].toLongOrNull() ?: return 2
        }
        return try {
            System.loadLibrary("orqenspawn")
            mutateNative(root.toString().encodeToByteArray(), source?.encodeToByteArray(), destination.encodeToByteArray(),
                directory, keys)
        } catch (_: LinkageError) {
            2 // No unsafe rename fallback.
        }
    }
}

/** Only explicit same-workspace layout operations. Content checks are local, not sent to a model. */
internal class ManagedWorkspaceMoves(
    private val root: Path,
    private val allowed: (String) -> Boolean,
    private val mutate: ManagedWorkspaceMutation = ManagedWorkspaceNative,
) {
    data class Evidence(val directory: Boolean, val entries: Int, val bytes: Long, val sha256: String)
    data class Plan(val source: String?, val destination: String, val before: Evidence,
                    val identities: ManagedMoveIdentities)

    private fun demand(ok: Boolean, message: String) {
        if (!ok) throw ManagedExactEditFailure(message)
    }

    private fun relative(path: Path): String = root.relativize(path).joinToString("/") { it.toString() }
    private fun attributes(path: Path): BasicFileAttributes =
        Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)

    /** The normal managed write path policy, plus owner-workspace reservations. */
    private fun supported(path: String): Boolean = allowed(path) && WorkspaceTransfer.allowed(path) &&
        path.encodeToByteArray().size <= 4095 &&
        path.split('/').size <= 32 &&
        path.split('/').all { it.encodeToByteArray().size <= 255 }

    private fun checked(path: String, exists: Boolean): Path {
        demand(Files.isDirectory(root, NOFOLLOW_LINKS) && root.toRealPath() == root,
            "The workspace changed; reopen the project before moving files.")
        if (path.isEmpty()) return root
        demand(supported(path), "This path is protected or outside the selected project.")
        var cursor = root
        path.split('/').forEach { part ->
            cursor = cursor.resolve(part)
            demand(!Files.isSymbolicLink(cursor), "Symbolic links cannot be moved by this tool.")
        }
        if (exists) demand(Files.exists(cursor, NOFOLLOW_LINKS) && cursor.toRealPath() == cursor,
            "This source or destination parent is missing. List the exact folder and retry.")
        return cursor
    }

    fun plan(source: String?, destination: String): Plan {
        demand(destination.isNotEmpty() && supported(destination), "Choose a new ordinary path inside this project.")
        val target = checked(destination, exists = false)
        val parent = checked(relative(target.parent), exists = true)
        demand(Files.isDirectory(parent, NOFOLLOW_LINKS), "Create the destination parent directory first.")
        demand(!Files.exists(target, NOFOLLOW_LINKS), "Destination already exists; nothing was overwritten.")
        val parentKey = attributes(parent).fileKey()
            ?: throw ManagedExactEditFailure("Android could not verify the destination folder identity.")
        val rootKey = attributes(root).fileKey()
            ?: throw ManagedExactEditFailure("Android could not verify the project folder identity.")
        if (source == null) return Plan(null, destination, EMPTY_DIRECTORY,
            ManagedMoveIdentities(rootKey, parentKey, null, null))
        demand(source.isNotEmpty() && supported(source), "This source is protected or outside the selected project.")
        val from = checked(source, exists = true)
        demand(from != target && !target.startsWith(from) && !from.startsWith(target),
            "The destination must be a new path outside the source.")
        val sourceKey = attributes(from).fileKey()
            ?: throw ManagedExactEditFailure("Android could not verify the source identity.")
        val sourceParent = checked(relative(from.parent), exists = true)
        val sourceParentKey = attributes(sourceParent).fileKey()
            ?: throw ManagedExactEditFailure("Android could not verify the source parent identity.")
        val evidence = evidence(source, destination)
        return Plan(source, destination, evidence, ManagedMoveIdentities(rootKey, parentKey, sourceParentKey, sourceKey))
    }

    fun publish(plan: Plan, stillBound: () -> Boolean): Evidence {
        demand(stillBound(), "The project or permission changed. No layout change was applied.")
        demand(plan(plan.source, plan.destination) == plan,
            "Source contents or destination changed after review. Nothing was overwritten.")
        demand(stillBound(), "The project or permission changed. No layout change was applied.")
        when (mutate.mutate(root, plan.source, plan.destination, plan.before.directory, plan.identities)) {
            0 -> Unit
            1 -> throw ManagedExactEditFailure("Destination already exists; nothing was overwritten.")
            2 -> throw ManagedExactEditFailure("This filesystem cannot provide a safe no-overwrite operation. Nothing was moved.")
            3 -> throw ManagedExactEditFailure("Source or destination no longer matches this workspace. Nothing was moved.")
            else -> throw ManagedExactEditFailure("The filesystem did not apply this move or directory creation.")
        }
        val after = runCatching {
            if (plan.source != null && Files.exists(checked(plan.source, exists = false), NOFOLLOW_LINKS)) null
            else evidence(plan.destination)
        }.getOrNull()
        demand(after == plan.before, "The filesystem operation ran but its result could not be verified. Check both paths before retrying.")
        return checkNotNull(after)
    }

    fun evidence(path: String, destination: String = path): Evidence {
        val top = checked(path, exists = true)
        val tree = attributes(top)
        val directory = tree.isDirectory
        demand(directory || tree.isRegularFile, "Only regular files and ordinary folders can be moved.")
        val entries = ArrayList<Path>()
        Files.walk(top).use { found ->
            val iterator = found.iterator()
            while (iterator.hasNext()) {
                demand(entries.size < 2000, "The tree exceeds 2,000 entries. Move smaller source folders separately.")
                entries.add(iterator.next())
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        for (entry in entries.sortedBy { it.toString() }) {
            val suffix = top.relativize(entry).joinToString("/") { it.toString() }
            val from = checked(relative(entry), exists = true)
            demand(suffix.isEmpty() || supported("$destination/$suffix"),
                "A protected or unsupported item is inside this folder. Nothing was moved.")
            val before = attributes(from)
            demand(before.isDirectory || before.isRegularFile, "Only regular files and ordinary folders can be moved.")
            if (directory) {
                val type = if (before.isDirectory) "d" else "f"
                val size = if (before.isDirectory) 0L else before.size()
                digest.update("$type:$size:$suffix\u0000".encodeToByteArray())
            }
            if (!before.isRegularFile) continue
            var size = 0L
            Files.newInputStream(from, NOFOLLOW_LINKS).use { input ->
                val block = ByteArray(16 * 1024)
                while (true) {
                    val count = input.read(block)
                    if (count < 0) break
                    total += count
                    size += count
                    demand(total <= 128L * 1024 * 1024, "The move verification exceeds 128 MiB. Use smaller source groups.")
                    digest.update(block, 0, count)
                }
            }
            val after = attributes(checked(relative(entry), exists = true))
            demand(size == before.size() && after.size() == size && before.fileKey() != null &&
                before.fileKey() == after.fileKey() && before.lastModifiedTime() == after.lastModifiedTime(),
                "The source changed while checking it. Nothing was moved.")
        }
        val afterTop = attributes(checked(path, exists = true))
        demand(tree.fileKey() == afterTop.fileKey() && tree.lastModifiedTime() == afterTop.lastModifiedTime(),
            "The source changed while checking it. Nothing was moved.")
        val hash = digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
        return Evidence(directory, entries.size, total, hash)
    }

    companion object {
        // Directory manifests intentionally ignore the current location of their root.
        private val EMPTY_DIRECTORY = Evidence(true, 1, 0, MessageDigest.getInstance("SHA-256")
            .digest("d:0:\u0000".encodeToByteArray()).joinToString("") { "%02x".format(Locale.ROOT, it) })
    }
}
