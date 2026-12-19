package com.orqen.harness.runtime

import java.io.OutputStream
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Folder export and deletion confined to a verified workspace path. Never follows links. */
internal object WorkspaceFolderArchive {
    private const val MAX_ENTRIES = 30_000
    private const val MAX_BYTES = 512L * 1024 * 1024
    private val secretWord = Regex("(?:^|[._ -])(?:secrets?|credentials?|tokens?|passwords?|keystores?|private[._ -]?keys?)(?:$|[._ -])")
    private val camelBoundary = Regex("(?<=[a-z0-9])(?=[A-Z])")
    private val blockedNames = setOf(".git", ".claude", ".claude.json", ".ssh", ".aws", ".gnupg", ".docker",
        ".netrc", "_netrc", ".npmrc", ".pypirc", ".yarnrc", ".yarnrc.yml", "local.properties", "gradle.properties",
        "key.properties", "google-services.json", "id_rsa", "id_ed25519", "id_ecdsa", "id_dsa")
    private val keySuffixes = setOf("jks", "keystore", "pfx", "p12", "key", "pem", "kdbx")

    fun archive(workspace: Path, folderRelative: String, destination: OutputStream,
        checkActive: () -> Unit = {}): Int {
        val root = workspace.toRealPath()
        val folder = resolveEntry(root, folderRelative)
        require(Files.isDirectory(folder, NOFOLLOW_LINKS) && archiveAllowed(root.relativize(folder))) {
            "Folder is not available for ZIP export"
        }
        var visits = 0
        var files = 0
        var bytes = 0L
        fun step() {
            checkActive()
            check(++visits <= MAX_ENTRIES) { "Folder has too many entries" }
        }
        ZipOutputStream(destination.buffered()).use { zip ->
            Files.walkFileTree(folder, object : SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                    step()
                    if (!archiveAllowed(root.relativize(dir))) return FileVisitResult.SKIP_SUBTREE
                    require(!Files.isSymbolicLink(dir) && dir.toRealPath().startsWith(folder))
                    zip.putNextEntry(ZipEntry(entryName(folder, dir) + "/"))
                    zip.closeEntry()
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    step()
                    if (!attrs.isRegularFile || attrs.isSymbolicLink || !archiveAllowed(root.relativize(file))) {
                        return FileVisitResult.CONTINUE
                    }
                    require(file.toRealPath().startsWith(folder))
                    zip.putNextEntry(ZipEntry(entryName(folder, file)))
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    Files.newInputStream(file, StandardOpenOption.READ, NOFOLLOW_LINKS).use { input ->
                        while (true) {
                            checkActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            bytes += count
                            check(bytes <= MAX_BYTES) { "Folder exceeds the 512 MB ZIP limit" }
                            zip.write(buffer, 0, count)
                        }
                    }
                    zip.closeEntry()
                    files++
                    return FileVisitResult.CONTINUE
                }
            })
        }
        return files
    }

    fun deleteEntry(workspace: Path, relative: String) {
        val root = workspace.toRealPath()
        val target = resolveEntry(root, relative)
        Files.walkFileTree(target, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                // A link nested somewhere inside a deleted folder is removed as a link.
                Files.delete(file)
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, error: java.io.IOException?): FileVisitResult {
                if (error != null) throw error
                Files.delete(dir)
                return FileVisitResult.CONTINUE
            }
        })
    }

    private fun entryName(root: Path, path: Path): String {
        val prefix = root.fileName.toString()
        val relative = root.relativize(path).toString()
        return if (relative.isEmpty()) prefix else "$prefix/$relative"
    }

    private fun resolveEntry(root: Path, relative: String): Path {
        val pieces = relative.split('/')
        require(pieces.all(::validSegment)) { "Invalid workspace path" }
        var path = root
        for (part in pieces) {
            path = path.resolve(part)
            require(!Files.isSymbolicLink(path)) { "Symbolic links are not supported" }
        }
        return path.toRealPath().also { require(it.startsWith(root) && it != root) }
    }

    private fun validSegment(segment: String): Boolean =
        segment.isNotBlank() && segment != "." && segment != ".." &&
            segment.none { it == '\\' || it == ':' || it.isISOControl() }

    private fun archiveAllowed(path: Path): Boolean {
        val segments = path.map { it.toString() }
        if (segments.size > 48) return false
        val lower = segments.map { it.lowercase(Locale.ROOT) }
        if (lower.zipWithNext().any { (prior, next) -> prior == ".orqen" && next in setOf("state", "logs", "cache") }) return false
        return segments.zip(lower).all { (segment, name) ->
            validSegment(segment) && name !in blockedNames && !name.startsWith(".env") &&
                name.substringAfterLast('.', "") !in keySuffixes &&
                !secretWord.containsMatchIn(segment.replace(camelBoundary, " ").lowercase(Locale.ROOT))
        }
    }
}
