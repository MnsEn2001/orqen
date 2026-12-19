package com.orqen.harness.runtime

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE

/** Read only the user-selected document tree, retaining relative paths and empty directories. */
internal object WorkspaceFolderImport {
    const val MIME = "application/vnd.orqen.folder"
    private val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)

    data class Row(val id: String, val name: String, val folder: Boolean)
    data class Copied(val files: Int, val bytes: Long)

    private fun readRow(cursor: android.database.Cursor): Row =
        Row(cursor.getString(0) ?: error("Document ID missing."),
            cursor.getString(1) ?: error("Document name missing."),
            cursor.getString(2) == Document.MIME_TYPE_DIR)

    fun root(resolver: ContentResolver, tree: Uri): Row {
        require(tree.scheme == "content" && DocumentsContract.isTreeUri(tree))
        val id = DocumentsContract.getTreeDocumentId(tree)
        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
        return resolver.query(uri, columns, null, null, null)?.use {
            check(it.moveToFirst())
            readRow(it).also { row -> require(row.id == id && row.folder) }
        } ?: error("Cannot open the selected folder.")
    }

    /** Keep the picker name (including Unicode), without replacing existing workspace data. */
    fun workspaceDestination(root: Path, relativeParent: String, name: String): Path {
        require(relativeParent.isEmpty() ||
            LargeWorkspaceZip.safeMember(relativeParent) && !LargeWorkspaceZip.protectedMember(relativeParent)) {
            "Choose an ordinary project folder."
        }
        require('/' !in name && LargeWorkspaceZip.safeMember(name) && !LargeWorkspaceZip.protectedMember(name)) {
            "The selected folder name is unsafe or reserved."
        }
        val parent = ProjectLocalFiles.resolve(root, relativeParent)
            ?.takeIf { Files.isDirectory(it, NOFOLLOW_LINKS) } ?: error("The project folder no longer exists.")
        val candidate = parent.resolve(name)
        if (Files.notExists(candidate, NOFOLLOW_LINKS)) return candidate
        return (2..50_000).asSequence().map { parent.resolve(name.take(60) + "-$it") }
            .firstOrNull { Files.notExists(it, NOFOLLOW_LINKS) } ?: error("No unused folder name is available.")
    }

    fun copyIntoWorkspace(resolver: ContentResolver, tree: Uri, root: Path, relativeParent: String,
                          check: () -> Unit, beforePublish: () -> Unit): String {
        val picked = root(resolver, tree)
        val destination = workspaceDestination(root, relativeParent, picked.name)
        val parent = destination.parent
        val identity = Files.readAttributes(parent, java.nio.file.attribute.BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        copy(resolver, tree, picked, destination, beforePublish = {
            beforePublish()
            val current = ProjectLocalFiles.resolve(root, relativeParent)
            require(current == parent) { "The project folder changed." }
            val actual = Files.readAttributes(parent, java.nio.file.attribute.BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            require(actual.isDirectory && actual.fileKey() == identity.fileKey() &&
                actual.creationTime() == identity.creationTime()) { "The project folder changed." }
        }, check = check)
        return destination.fileName.toString()
    }

    fun copy(resolver: ContentResolver, tree: Uri, root: Row, destination: Path,
             beforePublish: () -> Unit = {}, check: () -> Unit = {}): Copied = copyTree(root.id, destination, check, beforePublish = beforePublish,
        children = { id, visit ->
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
            val cursor = resolver.query(uri, columns, null, null, null) ?: error("Cannot list this folder.")
            cursor.use { while (it.moveToNext()) visit(readRow(it)) }
        }, open = { id ->
            resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, id))
                ?: error("Cannot read a selected file.")
        })

    internal fun copyTree(rootId: String, destination: Path, check: () -> Unit = {},
                          children: (String, (Row) -> Unit) -> Unit,
                          beforePublish: () -> Unit = {},
                          open: (String) -> java.io.InputStream): Copied {
        val parent = destination.parent
        require(parent.toRealPath() == parent && !Files.exists(destination, NOFOLLOW_LINKS)) { "Choose a new workspace folder." }
        val limit = (parent.toFile().usableSpace - LargeWorkspaceZip.SPACE_RESERVE)
            .coerceIn(0L, LargeWorkspaceZip.MAX_ARCHIVE_BYTES)
        val stage = Files.createTempDirectory(parent, ".orqen-folder-")
        val buffer = ByteArray(LargeWorkspaceZip.BUFFER_SIZE)
        val seen = mutableSetOf(rootId)
        var files = 0
        var bytes = 0L
        fun visit(id: String, folder: Path, depth: Int) {
            require(depth <= 32) { "Folder nesting exceeds 32 levels." }
            children(id) { row ->
                check()
                require(seen.size <= LargeWorkspaceZip.MAX_ENTRIES && seen.add(row.id)) {
                    "Too many files or an invalid repeated document."
                }
                require('/' !in row.name && LargeWorkspaceZip.safeMember(row.name)) { "Unsafe folder entry name." }
                if (!LargeWorkspaceZip.protectedMember(row.name)) {
                    val output = folder.resolve(row.name)
                    if (row.folder) {
                        Files.createDirectory(output)
                        visit(row.id, output, depth + 1)
                    } else {
                        Files.newOutputStream(output, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { sink ->
                            open(row.id).use { input ->
                                while (true) {
                                    check()
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    require(n.toLong() <= limit - bytes) { "The folder exceeds 10 GiB or device storage is full." }
                                    sink.write(buffer, 0, n)
                                    bytes += n
                                }
                            }
                        }
                        files++
                    }
                }
            }
        }
        try {
            visit(rootId, stage, 0)
            check()
            require(parent.toRealPath() == parent) { "The workspace folder changed." }
            beforePublish()
            Files.move(stage, destination)
            return Copied(files, bytes)
        } finally {
            stage.toFile().deleteRecursively()
        }
    }
}
