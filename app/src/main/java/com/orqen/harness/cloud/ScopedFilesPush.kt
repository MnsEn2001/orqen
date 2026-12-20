package com.orqen.harness.cloud

import com.orqen.harness.runtime.GitSyncLocks
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.Properties
import java.security.MessageDigest
import java.util.zip.InflaterInputStream

data class FilesPushDestination(val repository: String, val branch: String) {
    internal val httpsUrl: String get() = "https://github.com/$repository.git"
}

internal enum class FilesPushIssue { NOT_REPO, UNSAFE_CONFIG, UNSAFE_METADATA, CONFIG_READ_FAILED, NO_ORIGIN, NO_BRANCH,
    CHANGED, PRIVATE_FILES, OBJECT_REPAIR_FAILED, AUTHENTICATION, REMOTE_AHEAD, BRANCH_PROTECTION,
    WORKFLOW_PERMISSION, NETWORK, FAILED }
internal enum class FilesPushMetadataIssue { CONFIG_FILE, SHARED_OBJECTS, WALK_LIMIT, LINK, INSPECTION }
internal class FilesPushException(
    val issue: FilesPushIssue, val metadataIssue: FilesPushMetadataIssue? = null,
) : IllegalStateException(issue.name)

private fun checkMetadata(ok: Boolean, reason: FilesPushMetadataIssue) {
    if (!ok) throw FilesPushException(FilesPushIssue.UNSAFE_METADATA, reason)
}

private fun checkPush(allowed: Boolean, failure: FilesPushIssue) {
    if (!allowed) throw FilesPushException(failure)
}

internal fun cleanPushRepository(raw: String): String? = runCatching {
    val uri = URI(raw)
    if (!uri.scheme.equals("https", true) || !uri.host.equals("github.com", true) || uri.port != -1 ||
        uri.rawUserInfo != null || uri.rawFragment != null || uri.rawQuery != null ||
        !uri.rawPath.orEmpty().matches(Regex("/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/?"))) return@runCatching null
    val repo = GitHubRemote.fullName(raw) ?: return@runCatching null
    repo.takeUnless { it.substringBefore('/') in setOf(".", "..") }
}.getOrNull()

/** Do not let checkout-controlled Git configuration run helpers or redirect a confirmed push. */
internal fun allowedFilesPushConfig(key: String): Boolean {
    val lower = key.lowercase(java.util.Locale.ROOT)
    return lower in setOf(
        "core.repositoryformatversion", "core.filemode", "core.bare", "core.logallrefupdates",
        "core.ignorecase", "core.precomposeunicode", "core.symlinks", "core.autocrlf", "core.eol",
        "remote.origin.url", "remote.origin.fetch", "remote.origin.pushurl", "remote.origin.promisor",
        "remote.origin.partialclonefilter", "remote.origin.gh-resolved", "remote.origin.tagopt",
        // GitHub CLI adds this fetch-only parent to fork clones. Never publish to it.
        "remote.upstream.url", "remote.upstream.fetch", "remote.upstream.gh-resolved", "remote.upstream.tagopt",
        "extensions.objectformat", "extensions.partialclone",
        "user.name", "user.email",
    ) || lower.startsWith("branch.") &&
        lower.substringAfterLast('.') in setOf("remote", "merge", "rebase")
}

internal fun isPrivateFilesPushPath(path: String): Boolean {
    val items = path.lowercase(java.util.Locale.ROOT).split('/')
    return items.any { it in setOf(".ssh", ".aws", ".kube", ".netrc", ".npmrc", ".pypirc", "auth.json",
        "token.json", "tokens.json", "id_rsa", "id_ed25519") } ||
        items.size >= 3 && items[0] == "attachments" &&
            items[1].matches(Regex("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
}

internal class ScopedFilesPush(
    private val root: File,
    private val guestPath: String,
    private val git: GitRunner,
    private val workspaceStillBound: () -> Boolean,
) {
    suspend fun preview(): FilesPushDestination = GitSyncLocks.global.withLock(root) { readDestination() }

    suspend fun commitAndPush(expected: FilesPushDestination, message: String): Pair<String, Boolean> =
        GitSyncLocks.global.withLock(root) {
            checkPush(readDestination() == expected, FilesPushIssue.CHANGED)
            repairProotObjects(root.toPath().resolve(".git"), workspaceStillBound)
            // Reuse the app's staging exclusions and non-force publisher. Bind the push
            // itself to a verified, explicit URL, not an unreviewed pushurl or remote alias.
            val exact = GitRunner { directory, guest, args, environment ->
                checkPush(directory == root && guest == guestPath && workspaceStillBound(), FilesPushIssue.CHANGED)
                val command = if (args.firstOrNull() == "push") {
                    checkPush(readDestination() == expected, FilesPushIssue.CHANGED)
                    listOf("push", "--porcelain", "--recurse-submodules=no", expected.httpsUrl,
                        "HEAD:refs/heads/${expected.branch}")
                } else args
                if (args.firstOrNull() == "commit" || args.getOrNull(4) == "commit") {
                    val staged = run(listOf("diff", "--cached", "--name-only", "-z"), FilesPushIssue.FAILED)
                    checkPush(staged.split('\u0000').none(::isPrivateFilesPushPath), FilesPushIssue.PRIVATE_FILES)
                }
                git.run(root, guestPath, command, environment).also { result ->
                    if (command.firstOrNull() == "push" && !result.succeeded) {
                        throw FilesPushException(filesPushRemoteFailure(result.output))
                    }
                }
            }
            try {
                ProjectPublisher(root, guestPath, exact).publish(message, expected.branch)
            } catch (error: FilesPushException) {
                throw error
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (_: Exception) {
                // Don't put raw Git output (including possible private URLs) in the workspace UI.
                throw FilesPushException(FilesPushIssue.FAILED)
            }
        }

    private fun readDestination(): FilesPushDestination {
        checkPush(workspaceStillBound(), FilesPushIssue.CHANGED)
        val metadata = root.toPath().resolve(".git")
        checkPush(Files.isDirectory(metadata, NOFOLLOW_LINKS), FilesPushIssue.NOT_REPO)
        checkMetadata(Files.isRegularFile(metadata.resolve("config"), NOFOLLOW_LINKS), FilesPushMetadataIssue.CONFIG_FILE)
        inspectProotObjects(metadata)
        val config = listOf("config", "--file", "${guestPath}/.git/config", "--no-includes", "-z")
        val keys = run(config + listOf("--name-only", "--list"), FilesPushIssue.CONFIG_READ_FAILED)
            .split('\u0000').filter(String::isNotBlank).map { it.lowercase(java.util.Locale.ROOT) }.toSet()
        checkPush(keys.isNotEmpty() && keys.all(::allowedFilesPushConfig), FilesPushIssue.UNSAFE_CONFIG)

        // This metadata is not a target selector. Validate values which may affect remote
        // lookup without accepting remote-specific commands, helpers or URL rewriting.
        fun configValues(key: String): List<String> = run(config + listOf("--get-all", key), FilesPushIssue.UNSAFE_CONFIG)
            .split('\u0000').dropLastWhile(String::isEmpty)
        for (key in listOf("remote.origin.tagopt", "remote.upstream.tagopt")) {
            if (key in keys) {
                checkPush(configValues(key).let { it.isNotEmpty() && it.all { value -> value == "--no-tags" || value == "--tags" } },
                    FilesPushIssue.UNSAFE_CONFIG)
            }
        }
        if ("remote.upstream.url" in keys) {
            checkPush(configValues("remote.upstream.url").singleOrNull()?.let(::cleanPushRepository) != null,
                FilesPushIssue.UNSAFE_CONFIG)
        }
        if ("extensions.partialclone" in keys) {
            checkPush(configValues("extensions.partialclone").singleOrNull() == "origin", FilesPushIssue.UNSAFE_CONFIG)
        }
        val fetch = singleRepository(run(listOf("remote", "get-url", "--all", "origin"), FilesPushIssue.NO_ORIGIN))
        val push = singleRepository(run(listOf("remote", "get-url", "--push", "--all", "origin"), FilesPushIssue.NO_ORIGIN))
        checkPush(fetch.equals(push, true), FilesPushIssue.NO_ORIGIN)
        val branch = run(listOf("symbolic-ref", "--quiet", "--short", "HEAD"), FilesPushIssue.NO_BRANCH).trim()
        checkPush(branch.isNotEmpty() && branch.length <= 240 && !branch.startsWith("-") &&
            branch.none { it.isISOControl() }, FilesPushIssue.NO_BRANCH)
        run(listOf("check-ref-format", "refs/heads/$branch"), FilesPushIssue.NO_BRANCH)
        return FilesPushDestination(fetch, branch)
    }

    private fun singleRepository(output: String): String {
        val line = output.trim().lines().singleOrNull()
        return line?.let(::cleanPushRepository) ?: throw FilesPushException(FilesPushIssue.NO_ORIGIN)
    }

    private fun run(args: List<String>, issue: FilesPushIssue): String {
        val result = git.run(root, guestPath, args, emptyMap())
        checkPush(result.succeeded, issue)
        return result.output
    }
}

// Older Orqen Git invocations used PRoot --link2symlink. Git finalizes loose
// objects by linking tmp_obj_… to the hash pathname and unlinking the temporary
// name. PRoot leaves precisely a marker symlink and a one-link backing file.
// Other metadata, pack links, alternates and external targets are not migrated.
private val objectBucket = Regex("[0-9a-f]{2}")
private val looseObject = Regex("[0-9a-f]{38}|[0-9a-f]{62}")
private val prootMarker = Regex("(?:\\.proot)?\\.l2s\\.tmp_obj_[A-Za-z0-9]{6}[0-9]{4}")
private const val MAX_LOOSE_BYTES = 128L * 1024 * 1024
private const val MAX_REPAIR_BYTES = 512L * 1024 * 1024

private data class ProotLooseObject(
    val path: Path, val marker: Path, val backing: Path,
    val objectLink: Path, val markerLink: Path,
)
private data class ProotBacking(val path: Path, val target: Path)

// Stored absolute paths can be stale after relocating an app workspace. Use them
// only as strings to identify a PRoot pair, never as paths to open or follow.
private fun oldBucket(target: Path, bucket: Path): Path? {
    if (!target.isAbsolute || target != target.normalize()) return null
    val parent = target.parent ?: return null
    return parent.takeIf { it.endsWith(java.nio.file.Paths.get(".git", "objects", bucket.fileName.toString())) }
}

private fun exactLocalLink(target: Path, expected: Path): Boolean =
    target == expected || target == expected.fileName

private fun validateObjectBucket(metadata: Path, bucket: Path) {
    val objects = metadata.resolve("objects")
    checkMetadata(bucket.parent == objects && objectBucket.matches(bucket.fileName.toString()) &&
        Files.isDirectory(metadata.parent, NOFOLLOW_LINKS) && Files.isDirectory(metadata, NOFOLLOW_LINKS) &&
        Files.isDirectory(objects, NOFOLLOW_LINKS) && Files.isDirectory(bucket, NOFOLLOW_LINKS) &&
        bucket.toRealPath() == bucket, FilesPushMetadataIssue.LINK)
}

private fun confinedProotBacking(marker: Path): ProotBacking {
    val expected = marker.resolveSibling("${marker.fileName}.0001")
    checkMetadata(prootMarker.matches(marker.fileName.toString()) && Files.isSymbolicLink(marker),
        FilesPushMetadataIssue.LINK)
    val target = Files.readSymbolicLink(marker)
    checkMetadata((exactLocalLink(target, expected) ||
        (target.fileName == expected.fileName && oldBucket(target, marker.parent) != null)) &&
        Files.isRegularFile(expected, NOFOLLOW_LINKS), FilesPushMetadataIssue.LINK)
    return ProotBacking(expected, target)
}

private fun inspectProotObjects(metadata: Path, allowRelocated: Boolean = false): List<ProotLooseObject> {
    try {
        val objects = metadata.resolve("objects")
        val info = objects.resolve("info")
        for (directory in listOf(objects, info)) {
            checkMetadata(!Files.exists(directory, NOFOLLOW_LINKS) ||
                Files.isDirectory(directory, NOFOLLOW_LINKS), FilesPushMetadataIssue.LINK)
        }
        checkMetadata(!Files.exists(metadata.resolve("commondir"), NOFOLLOW_LINKS) &&
            !Files.exists(info.resolve("alternates"), NOFOLLOW_LINKS) &&
            !Files.exists(info.resolve("http-alternates"), NOFOLLOW_LINKS),
            FilesPushMetadataIssue.SHARED_OBJECTS)
        val repairs = mutableListOf<ProotLooseObject>()
        val markersInUse = mutableSetOf<Path>()
        Files.walk(metadata).use { stream ->
            val entries = stream.iterator()
            var count = 0
            while (entries.hasNext()) {
                val path = entries.next()
                checkMetadata(++count <= 80_000, FilesPushMetadataIssue.WALK_LIMIT)
                if (!Files.isSymbolicLink(path)) continue
                val bucket = path.parent
                validateObjectBucket(metadata, bucket)
                if (prootMarker.matches(path.fileName.toString())) {
                    // An inert PRoot marker can remain after converting an object.
                    // Never open a stored target, even to check whether it exists.
                    confinedProotBacking(path)
                    continue
                }
                checkMetadata(looseObject.matches(path.fileName.toString()), FilesPushMetadataIssue.LINK)
                val target = Files.readSymbolicLink(path)
                val markerName = target.fileName
                checkMetadata(markerName != null && prootMarker.matches(markerName.toString()), FilesPushMetadataIssue.LINK)
                val marker = bucket.resolve(markerName)
                checkMetadata(markersInUse.add(marker), FilesPushMetadataIssue.LINK)
                val backing = confinedProotBacking(marker)
                val local = exactLocalLink(target, marker) && exactLocalLink(backing.target, backing.path)
                val former = oldBucket(target, bucket)
                val relocated = former != null && (oldBucket(backing.target, bucket) == former ||
                    backing.target == backing.path.fileName)
                checkMetadata(local || allowRelocated && relocated, FilesPushMetadataIssue.LINK)
                repairs += ProotLooseObject(path, marker, backing.path, target, backing.target)
            }
        }
        return repairs
    } catch (error: FilesPushException) {
        throw error
    } catch (_: java.io.IOException) {
        throw FilesPushException(FilesPushIssue.UNSAFE_METADATA, FilesPushMetadataIssue.INSPECTION)
    } catch (_: java.io.UncheckedIOException) {
        throw FilesPushException(FilesPushIssue.UNSAFE_METADATA, FilesPushMetadataIssue.INSPECTION)
    }
}

/** Explicit local repair entry point: no Git subprocess, GitHub account or network. */
internal suspend fun repairWorkspaceGitLinks(root: File, backupRoot: Path, stillBound: () -> Boolean): Int =
    GitSyncLocks.global.withLock(root) {
        val metadata = root.toPath().resolve(".git")
        checkPush(stillBound(), FilesPushIssue.CHANGED)
        checkPush(Files.isDirectory(metadata, NOFOLLOW_LINKS), FilesPushIssue.NOT_REPO)
        checkMetadata(Files.isRegularFile(metadata.resolve("config"), NOFOLLOW_LINKS), FilesPushMetadataIssue.CONFIG_FILE)
        repairProotObjects(metadata, stillBound, backupRoot)
    }

private fun verifiedLooseObject(copy: Path, expected: String, decoded: (Long) -> Unit): Boolean {
    val digest = MessageDigest.getInstance(if (expected.length == 40) "SHA-1" else "SHA-256")
    InflaterInputStream(Files.newInputStream(copy, NOFOLLOW_LINKS)).use { input ->
        val header = StringBuilder()
        while (true) {
            val byte = input.read()
            if (byte == 0) break
            if (byte !in 32..126 || header.length >= 64) return false
            digest.update(byte.toByte())
            header.append(byte.toChar())
        }
        val fields = header.split(' ')
        if (fields.size != 2 || fields[0] !in setOf("blob", "tree", "commit", "tag")) return false
        val size = fields[1].toLongOrNull()?.takeIf { it in 0..MAX_LOOSE_BYTES } ?: return false
        decoded(size + header.length + 1)
        digest.update(0.toByte())
        var read = 0L
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            read += count
            if (read > size) return false
            digest.update(buffer, 0, count)
        }
        return read == size && digest.digest().joinToString("") { "%02x".format(it) } == expected
    }
}

private fun sameProotPair(repair: ProotLooseObject): Boolean =
    Files.isSymbolicLink(repair.path) && Files.readSymbolicLink(repair.path) == repair.objectLink &&
        confinedProotBacking(repair.marker).let { it.path == repair.backing && it.target == repair.markerLink }

private fun repairProotObjects(metadata: Path, stillBound: () -> Boolean, backupRoot: Path? = null): Int {
    val repairs = inspectProotObjects(metadata, allowRelocated = backupRoot != null)
    if (repairs.isEmpty()) return 0
    val prepared = mutableListOf<Pair<ProotLooseObject, Path>>()
    try {
        var total = 0L
        var totalDecoded = 0L
        for (repair in repairs) {
            checkPush(stillBound(), FilesPushIssue.CHANGED)
            validateObjectBucket(metadata, repair.path.parent)
            checkPush(sameProotPair(repair), FilesPushIssue.CHANGED)
            validateObjectBucket(metadata, repair.path.parent)
            val temp = Files.createTempFile(repair.path.parent, ".orqen-loose-", ".tmp")
            prepared += repair to temp
            validateObjectBucket(metadata, repair.path.parent)
            checkPush(Files.isRegularFile(repair.backing, NOFOLLOW_LINKS), FilesPushIssue.OBJECT_REPAIR_FAILED)
            Files.newInputStream(repair.backing, NOFOLLOW_LINKS).use { input ->
                validateObjectBucket(metadata, repair.path.parent)
                Files.newOutputStream(temp, StandardOpenOption.WRITE, NOFOLLOW_LINKS).use { output ->
                    var size = 0L
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        total += count
                        checkPush(size <= MAX_LOOSE_BYTES && total <= MAX_REPAIR_BYTES, FilesPushIssue.OBJECT_REPAIR_FAILED)
                        output.write(buffer, 0, count)
                    }
                }
            }
            validateObjectBucket(metadata, repair.path.parent)
            checkPush(verifiedLooseObject(temp, "${repair.path.parent.fileName}${repair.path.fileName}") { bytes ->
                totalDecoded += bytes
                checkPush(totalDecoded <= MAX_REPAIR_BYTES, FilesPushIssue.OBJECT_REPAIR_FAILED)
            }, FilesPushIssue.OBJECT_REPAIR_FAILED)
        }
        // Check every pair again before the first change. Neither the worktree,
        // refs, index, config, markers nor backing files are written.
        fun recheck(repair: ProotLooseObject, temp: Path) {
            validateObjectBucket(metadata, repair.path.parent)
            checkPush(Files.isRegularFile(temp, NOFOLLOW_LINKS) && stillBound() &&
                sameProotPair(repair), FilesPushIssue.CHANGED)
        }
        prepared.forEach { (repair, temp) -> recheck(repair, temp) }
        if (backupRoot != null) saveProotRecovery(metadata, backupRoot, prepared, stillBound)
        prepared.forEach { (repair, temp) ->
            recheck(repair, temp)
            // Each replacement is atomic and has the same object ID as the path it
            // replaces. An interruption leaves remaining objects retryable.
            Files.move(temp, repair.path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }
        checkPush(inspectProotObjects(metadata).isEmpty(), FilesPushIssue.OBJECT_REPAIR_FAILED)
        return prepared.size
    } catch (error: FilesPushException) {
        throw error
    } catch (_: java.io.IOException) {
        throw FilesPushException(FilesPushIssue.OBJECT_REPAIR_FAILED)
    } finally {
        prepared.forEach { (repair, temp) ->
            runCatching {
                validateObjectBucket(metadata, repair.path.parent)
                Files.deleteIfExists(temp)
            }
        }
    }
}

// The old backing files stay in place. Keep an additional verified, app-private
// copy and the original link text. No operation may publish or export this data.
private fun saveProotRecovery(
    metadata: Path, backupRoot: Path, prepared: List<Pair<ProotLooseObject, Path>>, stillBound: () -> Boolean,
) {
    checkPush(!backupRoot.startsWith(metadata.parent) &&
        Files.isDirectory(backupRoot.parent, NOFOLLOW_LINKS), FilesPushIssue.OBJECT_REPAIR_FAILED)
    if (!Files.exists(backupRoot, NOFOLLOW_LINKS)) {
        try { Files.createDirectory(backupRoot) }
        catch (_: java.nio.file.FileAlreadyExistsException) { /* another project's backup */ }
    }
    checkPush(Files.isDirectory(backupRoot, NOFOLLOW_LINKS) && backupRoot.toRealPath() == backupRoot,
        FilesPushIssue.OBJECT_REPAIR_FAILED)
    val recovery = Files.createTempDirectory(backupRoot, "git-links-")
    val manifest = Properties().apply { setProperty("workspace", metadata.parent.toString()) }
    try {
        prepared.forEachIndexed { index, (entry, temp) ->
            checkPush(stillBound(), FilesPushIssue.CHANGED)
            val oid = "${entry.path.parent.fileName}${entry.path.fileName}"
            val copy = recovery.resolve(oid)
            Files.copy(temp, copy, NOFOLLOW_LINKS)
            java.nio.channels.FileChannel.open(copy, StandardOpenOption.WRITE, NOFOLLOW_LINKS).use { it.force(true) }
            checkPush(verifiedLooseObject(copy, oid) {}, FilesPushIssue.OBJECT_REPAIR_FAILED)
            manifest.setProperty("$index.object", metadata.relativize(entry.path).toString())
            manifest.setProperty("$index.objectLink", entry.objectLink.toString())
            manifest.setProperty("$index.markerLink", entry.markerLink.toString())
        }
        val record = recovery.resolve("original-links.properties")
        Files.newOutputStream(record, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, NOFOLLOW_LINKS)
            .use { manifest.store(it, null) }
        java.nio.channels.FileChannel.open(record, StandardOpenOption.WRITE, NOFOLLOW_LINKS).use { it.force(true) }
    } catch (failure: Exception) {
        // No replacement has happened yet. Only remove this attempt's incomplete backup.
        runCatching {
            Files.newDirectoryStream(recovery).use { entries -> entries.forEach { Files.deleteIfExists(it) } }
            Files.deleteIfExists(recovery)
        }
        throw failure
    }
}

internal fun filesPushRemoteFailure(output: String): FilesPushIssue {
    val message = output.lowercase(java.util.Locale.ROOT)
    return when {
        ProjectPublisher.isWorkflowPermissionRejection(message) -> FilesPushIssue.WORKFLOW_PERMISSION
        "protected branch" in message || "gh006" in message || "gh013" in message -> FilesPushIssue.BRANCH_PROTECTION
        "non-fast-forward" in message || "(fetch first)" in message -> FilesPushIssue.REMOTE_AHEAD
        "authentication failed" in message || "could not read username" in message ||
            "repository not found" in message || "permission to " in message && "denied to " in message ||
            "returned error: 401" in message || "returned error: 403" in message -> FilesPushIssue.AUTHENTICATION
        "could not resolve host" in message || "failed to connect" in message ||
            "connection timed out" in message || "connection reset" in message -> FilesPushIssue.NETWORK
        else -> FilesPushIssue.FAILED
    }
}
