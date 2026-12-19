package com.orqen.harness.ui

import android.content.ContentResolver
import android.net.Uri
import com.orqen.harness.runtime.LargeWorkspaceZip
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.TRUNCATE_EXISTING
import java.nio.file.StandardOpenOption.WRITE

/** Never read the whole document into memory. Caller owns the target and the URI permission. */
internal fun copyDocumentTo(resolver: ContentResolver, uri: Uri, output: Path, sizeLimit: Long,
    reserve: Boolean, alreadyCreated: Boolean = false, checkpoint: () -> Unit = {}): Long {
    val limit = if (reserve) minOf(sizeLimit, (output.parent.toFile().usableSpace - LargeWorkspaceZip.SPACE_RESERVE)
        .coerceAtLeast(0)) else sizeLimit
    var created = alreadyCreated
    var copied = 0L
    try {
        val source = resolver.openInputStream(uri) ?: error("The selected document could not be opened.")
        source.use { input ->
            Files.newOutputStream(output, if (alreadyCreated) TRUNCATE_EXISTING else CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { out ->
                created = true
                val buffer = ByteArray(LargeWorkspaceZip.BUFFER_SIZE)
                while (true) {
                    checkpoint()
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(n.toLong() <= limit - copied) { "The file exceeds its size limit or storage is full." }
                    out.write(buffer, 0, n)
                    copied += n
                }
            }
        }
        return copied
    } catch (failure: Throwable) {
        if (created) runCatching { Files.deleteIfExists(output) }
        throw failure
    }
}
