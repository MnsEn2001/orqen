package com.orqen.harness.runtime

import com.orqen.harness.data.CheckpointFileEffect
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.channels.FileChannel
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.FileAlreadyExistsException
import java.nio.file.FileSystemException
import java.nio.file.attribute.PosixFileAttributeView
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import org.json.JSONObject

/** Managed tools use bounded file operations and a fixed non-executing syntax checker. */
internal const val MANAGED_PROGRESS_NOTE = ".ai/PROGRESS.md"
internal const val MANAGED_EXACT_SOURCE_BYTES = 512 * 1024
internal const val MANAGED_PROTECTED_LAYOUT_DENIED =
    "Managed moves and directory creation do not modify protected dot paths. Nothing moved; leave the layout step blocked if it requires them."

/** Fixed, safe-to-display tool errors. Never include the document, user excerpts or filesystem paths. */
internal class ManagedExactEditFailure(message: String) : IllegalArgumentException(message)

internal class ManagedProjectTools(
    workspace: Path,
    projectBase: Path = workspace,
    indexStorage: Path? = null,
    workspaceMutation: ManagedWorkspaceMutation = ManagedWorkspaceNative,
    private val syntaxCheck: (ManagedSyntaxPlan, ByteArray) -> String = { _, _ -> "Syntax checker unavailable." },
) {
    private var scopedSyntaxBinding: (() -> Boolean)? = null
    fun restrictSyntaxToJson(binding: () -> Boolean) { scopedSyntaxBinding = binding }

    private val root = workspace.toRealPath()
    private val base = projectBase.toRealPath().also { require(root.startsWith(it)) }
    private val layout = ManagedWorkspaceMoves(root, ::valid, workspaceMutation)
    private val sourceIndex = ManagedSourceIndex(indexStorage?.let { PersistentSourceIndex(it, root.toString()) })
    private fun label(path: Path): String = (if (path.startsWith(root)) root else base).relativize(path).toString()
    data class Action(
        val tool: String,
        val path: String,
        val category: PermissionCategory,
        val reason: String,
        val alwaysAsk: Boolean,
        val perform: () -> String,
    ) {
        var changesBytesOnSuccess: Boolean = false
        var fileEffect: CheckpointFileEffect? = null
        var rememberProjectEdit: Boolean = false
        var sourcePath: String? = null
        var layoutReceipt: ManagedLayoutReceipt? = null
        var guardedPerform: ((() -> Boolean) -> String)? = null
    }

    private fun valid(path: String): Boolean = path.length <= 350 &&
        path.split('/').all { part ->
            part.isNotBlank() && !part.startsWith('.') && '\\' !in part &&
                part.none { it.isISOControl() || it == ':' } &&
                part.lowercase() !in setOf("node_modules", "build", "dist") &&
                !ProtectedProjectPath.isProtected(part)
        }

    private fun readablePath(path: String): Boolean {
        if (path.length > 350) return false
        val parts = path.split('/')
        return parts.withIndex().all { (index, part) ->
            val name = part.lowercase()
            when {
                name in HIDDEN_READ_DIRS -> true
                name in HIDDEN_READ_FILES -> index == parts.lastIndex
                !valid(part) -> false
                else -> true
            }
        }
    }

    private fun resolve(path: String, readOnly: Boolean = false, allowProgressNote: Boolean = false): Path {
        if (path == ".") return root
        require(if (readOnly) readablePath(path) else valid(path) || allowProgressNote && path == MANAGED_PROGRESS_NOTE) {
            "The requested path is outside allowed source files. Only .ai/PROGRESS.md is writable among hidden paths."
        }
        if (!readOnly && allowProgressNote && path == MANAGED_PROGRESS_NOTE && root != base) {
            require(Files.exists(root.resolve(".ai"), NOFOLLOW_LINKS) ||
                !Files.exists(base.resolve(".ai"), NOFOLLOW_LINKS)) {
                "Create or update the progress note from the repository root; a subfolder must not shadow the inherited import area."
            }
        }
        fun under(start: Path): Path {
            var current = start
            for (part in path.split('/')) {
                current = current.resolve(part)
                require(!Files.isSymbolicLink(current)) { "Symbolic links are not accessible." }
            }
            return current
        }
        val local = under(root)
        // Only the app-owned import area may be outside the selected working subdirectory.
        // Never open a sibling source tree or fall back when the selected root owns .ai.
        return if (readOnly && root != base && (path == ".ai" || path.startsWith(".ai/")) &&
            !Files.exists(root.resolve(".ai"), NOFOLLOW_LINKS)) under(base) else local
    }

    private fun bytes(path: Path, limit: Int = MAX_FILE): ByteArray {
        require(Files.isRegularFile(path, NOFOLLOW_LINKS) && Files.size(path) <= limit) {
            "Only small regular text files are supported."
        }
        return Files.newInputStream(path, NOFOLLOW_LINKS).use { input ->
            val output = java.io.ByteArrayOutputStream()
            val chunk = ByteArray(4096)
            while (output.size() <= limit) {
                val n = input.read(chunk, 0, minOf(chunk.size, limit + 1 - output.size()))
                if (n <= 0) break
                output.write(chunk, 0, n)
            }
            output.toByteArray()
        }
            .also { require(it.size <= limit && it.none { byte -> byte == 0.toByte() }) { "Not a supported text file." } }
    }

    /** Publish a complete sibling file; the checkpoint is settled only after checking visible bytes. */
    private fun persistText(path: String, expectedBefore: ByteArray?, content: ByteArray, limit: Int = MAX_FILE) {
        val target = resolve(path, allowProgressNote = true)
        Files.createDirectories(target.parent)
        val temporary = Files.createTempFile(target.parent, ".orqen-pending-", null)
        try {
            FileChannel.open(temporary, StandardOpenOption.WRITE, NOFOLLOW_LINKS).use { channel ->
                val buffer = ByteBuffer.wrap(content)
                while (buffer.hasRemaining()) channel.write(buffer)
                channel.force(true)
            }
            val fresh = resolve(path, allowProgressNote = true)
            require(target == fresh)
            if (expectedBefore == null) {
                // Hard linking publishes fully written bytes atomically and cannot clobber
                // a file someone just created. For filesystems without hard links use the
                // provider's same-directory no-replace move, never ATOMIC_MOVE here:
                // with ATOMIC_MOVE Java allows an implementation to replace the target.
                try {
                    Files.createLink(fresh, temporary)
                } catch (taken: FileAlreadyExistsException) {
                    throw taken
                } catch (_: UnsupportedOperationException) {
                    Files.move(temporary, fresh)
                } catch (_: FileSystemException) {
                    Files.move(temporary, fresh)
                }
            } else {
                Files.getFileAttributeView(fresh, PosixFileAttributeView::class.java, NOFOLLOW_LINKS)?.let {
                    Files.setPosixFilePermissions(temporary, it.readAttributes().permissions())
                }
                require(bytes(resolve(path, allowProgressNote = true), limit).contentEquals(expectedBefore)) { "The file changed after approval." }
                Files.move(temporary, fresh, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            }
            check(bytes(resolve(path, allowProgressNote = true), limit).contentEquals(content)) { "Could not verify saved file." }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun readProjectFile(path: String, startLine: Int?, endLine: Int?, indexRead: Boolean = false): String {
        val target = resolve(path, readOnly = true)
        val attributes = Files.readAttributes(target, java.nio.file.attribute.BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        require(attributes.isRegularFile && !attributes.isSymbolicLink) { "The requested path is not a regular file." }
        val size = attributes.size()
        fun metadata(kind: String, note: String): String {
            require(!indexRead) { "Not searchable text." }
            return JSONObject().put("path", path).put("size_bytes", size).put("kind", kind).put("note", note).toString()
        }
        if (path.substringAfterLast('.', "").lowercase() in BINARY_EXTENSIONS) {
            return metadata("binary", "Binary contents are not sent to the model.")
        }
        val partial = startLine != null || endLine != null
        // Default reads maintain their original UTF-8 response shape for existing small text files.
        if (!partial && size > MAX_FILE) return metadata("large", "Use start_line and end_line to request a bounded UTF-8 excerpt.")
        val budget = if (partial) MAX_SCAN else MAX_FILE
        val available = Files.newInputStream(target, NOFOLLOW_LINKS).use { input ->
            val buffer = ByteArray(budget + 1)
            var count = 0
            while (count < buffer.size) {
                val next = input.read(buffer, count, buffer.size - count)
                if (next <= 0) break
                count += next
            }
            buffer.copyOf(count)
        }
        val clipped = available.size > budget
        val decoded = try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            val text = CharBuffer.allocate(minOf(available.size, budget))
            val result = decoder.decode(ByteBuffer.wrap(available, 0, minOf(available.size, budget)), text, !clipped)
            if (result.isError) result.throwException()
            text.flip()
            text.toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            return metadata("binary", "This file is not valid UTF-8; contents were not sent.")
        }
        if (decoded.any { it.isISOControl() && it !in ALLOWED_CONTROLS }) {
            return metadata("binary", "This file contains binary data; contents were not sent.")
        }
        require(!SENSITIVE_VALUE.containsMatchIn(decoded) && !KNOWN_TOKEN.containsMatchIn(decoded)) {
            "The requested text contains likely credentials and was not shared."
        }
        if (!partial) {
            if (clipped) return metadata("large", "Use start_line and end_line to request a bounded UTF-8 excerpt.")
            return decoded
        }
        val from = startLine ?: 1
        val to = endLine ?: minOf(Int.MAX_VALUE.toLong(), from.toLong() + MAX_LINES - 1).toInt()
        val stable = if (clipped) {
            val boundary = maxOf(decoded.lastIndexOf('\n'), decoded.lastIndexOf('\r'))
            if (boundary < 0) "" else decoded.substring(0, boundary)
        } else decoded
        val excerpt = StringBuilder()
        var returned = 0
        for ((index, line) in stable.lineSequence().withIndex()) {
            if (index + 1 < from) continue
            if (index + 1 > to) break
            if (excerpt.length + line.length + 1 > MAX_FILE) break
            if (returned > 0) excerpt.append('\n')
            excerpt.append(line)
            returned++
        }
        if (returned == 0) return metadata(
            "range_unavailable",
            "Requested lines are outside this file or the safe scan limit; an individual line may be too long.",
        )
        val content = excerpt.toString()
        if (content.encodeToByteArray().size > MAX_FILE) {
            return metadata("range_unavailable", "This UTF-8 excerpt exceeds the byte limit; request fewer lines.")
        }
        return JSONObject().put("path", path).put("size_bytes", size).put("kind", "text")
            .put("start_line", from).put("end_line", from + returned - 1).put("content", content).toString()
    }

    private fun readZipText(path: String, entryName: String?, prefix: String?, offset: Int): String {
        val archivePath = resolve(path, readOnly = true)
        LargeWorkspaceZip.validateIndex(archivePath)
        require(prefix == null || LargeWorkspaceZip.safeMember(prefix) && !LargeWorkspaceZip.protectedMember(prefix))
        fun supported(name: String): Boolean =
            name.length <= 240 && name.split('/').size <= 12 && readablePath(name) &&
                name.substringAfterLast('.').lowercase() in ZIP_TEXT_TYPES
        return java.util.zip.ZipFile(archivePath.toFile()).use { zip ->
            require(zip.size() in 1..LargeWorkspaceZip.MAX_ENTRIES) { "The ZIP is empty or has too many entries." }
            if (entryName == null) {
                val members = zip.entries().asSequence().filter { !it.isDirectory &&
                    supported(it.name) && it.size in 1L..MAX_FILE.toLong() }
                    .map { it.name }.toList().groupingBy { it }.eachCount()
                    .filterValues { it == 1 }.keys.sorted()
                val assets = zip.entries().asSequence().filter { !it.isDirectory &&
                    (prefix == null || it.name.startsWith("$prefix/")) && readablePath(it.name) &&
                    LargeWorkspaceZip.safeMember(it.name) && !LargeWorkspaceZip.protectedMember(it.name) }
                    .drop(offset).take(81).map { it.name }.toList()
                return@use JSONObject().put("path", path)
                    .put("entries", org.json.JSONArray(members.asSequence().filter { prefix == null || it.startsWith("$prefix/") }.drop(offset).take(80).toList()))
                    .put("asset_entries", org.json.JSONArray(assets.take(80)))
                    .put("next_offset", (offset + 80).takeIf { assets.size > 80 })
                    .put("truncated", assets.size > 80)
                    .put("note", "Read exact small text entries with entry. Use extract_zip to copy assets into a new workspace folder.").toString()
            }
            require(supported(entryName)) { "This ZIP member is not a supported source or patch text file." }
            val member = zip.entries().asSequence().filter { it.name == entryName }
                .take(2).toList().singleOrNull()
            require(member != null && !member.isDirectory && member.size in 1L..MAX_FILE.toLong()) {
                "Use one uniquely named ZIP member up to 96 KiB."
            }
            val data = zip.getInputStream(member).use { input ->
                val output = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                while (true) {
                    val size = input.read(chunk)
                    if (size < 0) break
                    require(output.size() + size <= MAX_FILE) { "ZIP member exceeds the text byte limit." }
                    output.write(chunk, 0, size)
                }
                output.toByteArray()
            }
            require(data.size.toLong() == member.size &&
                java.util.zip.CRC32().apply { update(data) }.value == member.crc) { "ZIP member failed integrity validation." }
            val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(data)).toString()
            require(text.none { it.isISOControl() && it !in ALLOWED_CONTROLS } &&
                !SENSITIVE_VALUE.containsMatchIn(text) && !KNOWN_TOKEN.containsMatchIn(text)) {
                "ZIP member is binary or contains likely credentials."
            }
            text
        }
    }

    fun expandZip(source: String, destination: String, prefix: String?, check: () -> Unit, progress: (Long) -> Unit):
        LargeWorkspaceZip.Extraction {
        require(source.endsWith(".zip", true) && destination != "." && valid(destination)) {
            "Use a workspace ZIP and a new relative destination folder."
        }
        val archive = resolve(source, readOnly = true)
        val target = resolve(destination)
        return LargeWorkspaceZip.extract(archive, target, prefix, check, progress)
    }

    private fun lookupSource(path: String, mode: String, query: String): String {
        val root = resolve(path, readOnly = true)
        val results = org.json.JSONArray()
        var examined = 0
        var skipped = 0
        var searched = 0
        var limited = false
        var scannedBytes = 0L
        fun inspect(file: Path) {
            val relative = label(file)
            val extension = relative.substringAfterLast('.', "").lowercase()
            if (extension !in ManagedSourceIndex.EXTENSIONS && (mode != "search_code" || extension !in ManagedSourceIndex.TEXT_SEARCH_EXTENSIONS)) {
                if (file == root) skipped++
                return
            }
            val safe = try {
                val target = resolve(relative, readOnly = true)
                val size = Files.size(target)
                if (size > MAX_FILE) null else if (scannedBytes + size > 8L * 1024 * 1024) {
                    limited = true
                    null
                } else {
                    scannedBytes += size
                    readProjectFile(relative, null, null, indexRead = true)
                }
            } catch (_: java.io.IOException) { null }
              catch (_: IllegalArgumentException) { null }
              catch (_: SecurityException) { null }
            if (safe == null) skipped++ else {
                searched++
                sourceIndex.append(relative, safe, mode, query, results)
            }
        }
        if (Files.isRegularFile(root, NOFOLLOW_LINKS)) inspect(root)
        else {
            if (mode == "get_file_outline" || !Files.isDirectory(root, NOFOLLOW_LINKS)) {
                return JSONObject().put("results", results).put("status", "unavailable")
                    .put("partial", true).put("skipped_unavailable", 1)
                    .put("note", "Requested search target is unavailable or not a suitable source file.").toString()
            }
            Files.walkFileTree(root, setOf(), 20, object : java.nio.file.SimpleFileVisitor<Path>() {
                override fun preVisitDirectory(dir: Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult =
                    if (dir != root && !readablePath(label(dir))) java.nio.file.FileVisitResult.SKIP_SUBTREE
                    else if (++examined > 1_500) { limited = true; java.nio.file.FileVisitResult.TERMINATE }
                    else java.nio.file.FileVisitResult.CONTINUE

                override fun visitFile(file: Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                    if (++examined > 1_500 || limited || results.length() >= ManagedSourceIndex.LIMIT) {
                        limited = true
                        return java.nio.file.FileVisitResult.TERMINATE
                    }
                    if (attrs.isRegularFile && readablePath(label(file))) inspect(file)
                    return java.nio.file.FileVisitResult.CONTINUE
                }
                override fun visitFileFailed(file: Path, e: java.io.IOException): java.nio.file.FileVisitResult {
                    skipped++
                    return java.nio.file.FileVisitResult.CONTINUE
                }
            })
        }
        val partial = limited || skipped > 0 || results.length() >= ManagedSourceIndex.LIMIT
        return JSONObject().put("results", results).put("partial", partial)
            .put("status", when {
                partial && searched == 0 -> "unavailable"
                partial -> "partial"
                else -> "complete"
            })
            .put("searched_files", searched).put("skipped_unavailable", skipped)
            .put("note", "Only complete scans can establish no matches within the requested supported source scope.").toString()
    }

    private fun readLineArgument(args: JSONObject, key: String): Int? {
        if (!args.has(key)) return null
        val value = args.get(key)
        require(value is Number && value.toLong() in 1..Int.MAX_VALUE.toLong() &&
            value.toDouble() == value.toLong().toDouble()) { "$key must be a positive integer." }
        return value.toInt()
    }

    fun prepare(name: String, args: JSONObject): Action {
        val path = args.getString("path")
        val readOnly = name in setOf("list_files", "inspect_project", "read_file", "read_zip") || name in ManagedSourceIndex.TOOLS
        val progressNoteEdit = path == MANAGED_PROGRESS_NOTE && name in setOf("write_file", "edit_file")
        if (name in MANAGED_LAYOUT_TOOLS) {
            val source = if (name == MANAGED_MOVE_PATH) args.optString("source") else ""
            if (listOf(path, source).any { candidate -> candidate != "." && candidate.split('/').any { it.startsWith('.') } })
                throw ManagedExactEditFailure(MANAGED_PROTECTED_LAYOUT_DENIED)
        }
        val target = resolve(path, readOnly, allowProgressNote = progressNoteEdit)
        val reason = args.optString("reason").trim().take(180)
        fun read(block: () -> String) = Action(name, path, PermissionCategory.FILE_READ, reason, false, block)
        return when (name) {
            "search_code", "find_symbol", "get_file_outline" -> {
                val query = args.optString("query").trim()
                require(name == "get_file_outline" || query.length in 1..160)
                read { lookupSource(path, name, query) }
            }
            "list_files" -> read {
                val fresh = resolve(path, readOnly = true)
                require(Files.isDirectory(fresh, NOFOLLOW_LINKS))
                Files.newDirectoryStream(fresh).use { entries ->
                    entries.asSequence().filter { file ->
                        readablePath(label(file)) &&
                            (Files.isDirectory(file, NOFOLLOW_LINKS) || Files.isRegularFile(file, NOFOLLOW_LINKS))
                    }.take(200).map { it.fileName.toString() + if (Files.isDirectory(it, NOFOLLOW_LINKS)) "/" else "" }
                        .toList().let { listed ->
                            if (path == "." && root != base && !Files.exists(root.resolve(".ai"), NOFOLLOW_LINKS) &&
                                Files.isDirectory(base.resolve(".ai"), NOFOLLOW_LINKS)) listed + ".ai/" else listed
                        }.sorted().joinToString("\n")
                }
            }
            "inspect_project" -> read {
                val start = resolve(path, readOnly = true)
                require(Files.isDirectory(start, NOFOLLOW_LINKS))
                val queue = java.util.ArrayDeque<Pair<Path, Int>>()
                val sources = mutableListOf<String>()
                var inspected = 0
                queue.add(start to 0)
                if (path == "." && root != base && !Files.exists(root.resolve(".ai"), NOFOLLOW_LINKS) &&
                    Files.isDirectory(base.resolve(".ai"), NOFOLLOW_LINKS)) queue.add(base.resolve(".ai") to 1)
                while (queue.isNotEmpty() && inspected < 320 && sources.size < 120) {
                    val (dir, depth) = queue.removeFirst()
                    val fresh = resolve(label(dir).ifEmpty { "." }, readOnly = true)
                    if (!Files.isDirectory(fresh, NOFOLLOW_LINKS)) continue
                    Files.newDirectoryStream(fresh).use { entries ->
                        for (entry in entries) {
                            if (++inspected > 320 || sources.size >= 120) break
                            if (!readablePath(label(entry)) || Files.isSymbolicLink(entry)) continue
                            if (Files.isDirectory(entry, NOFOLLOW_LINKS) && depth < 5) queue.add(entry to depth + 1)
                            else if (Files.isRegularFile(entry, NOFOLLOW_LINKS)) sources.add(label(entry))
                        }
                    }
                }
                sources.sorted().joinToString("\n").ifBlank { "(No visible project files.)" } +
                    if (queue.isNotEmpty() || inspected > 320 || sources.size >= 120) "\n(Partial project map.)" else ""
            }
            "read_file" -> {
                val startLine = readLineArgument(args, "start_line")
                val endLine = readLineArgument(args, "end_line")
                val first = startLine ?: 1
                require(endLine == null || endLine >= first && endLine.toLong() - first + 1 <= MAX_LINES) {
                    "Request at most $MAX_LINES lines, using 1-based inclusive line numbers."
                }
                read { readProjectFile(path, startLine, endLine) }
            }
            "read_zip" -> {
                require(path.endsWith(".zip", true) && args.keys().asSequence().all { it in setOf("path", "entry", "prefix", "offset", "reason") })
                val entry = if (args.has("entry")) (args.get("entry") as? String)?.takeIf(String::isNotBlank)
                    ?: error("Use an exact ZIP entry name.") else null
                val offset = if (args.has("offset")) (args.opt("offset") as? Number)?.toInt()
                    ?.takeIf { it in 0..LargeWorkspaceZip.MAX_ENTRIES && args.getDouble("offset") == it.toDouble() }
                    ?: error("Invalid ZIP list offset.") else 0
                val prefix = if (args.has("prefix")) (args.opt("prefix") as? String)?.takeIf(String::isNotBlank)
                    ?: error("Use an exact ZIP folder prefix.") else null
                read { readZipText(path, entry, prefix, offset) }
            }
            "check_syntax" -> {
                val bound = scopedSyntaxBinding
                if (bound != null) {
                    require(path.endsWith(".json", true) && valid(path))
                    Action(name, path, PermissionCategory.FILE_READ, "Parse strict JSON without executing code.", false) {
                        ScopedJsonSyntax.check(root, path, bound)
                    }
                } else if (path.substringAfterLast('.', "").lowercase() in setOf("yaml", "yml")) {
                    read { ManagedYamlSyntax.check(bytes(resolve(path, readOnly = true))) }
                } else if (ManagedSyntaxPlan.isGodotPath(path)) {
                    Action(name, path, PermissionCategory.FILE_READ, "Check Godot verification capability.", false) {
                        require(Files.isRegularFile(resolve(path), NOFOLLOW_LINKS))
                        ManagedSyntaxPlan.GODOT_UNAVAILABLE
                    }
                } else if (ManagedSyntaxPlan.isKotlinPath(path)) {
                    Action(name, path, PermissionCategory.FILE_READ, "Check syntax capability.", false) {
                        require(Files.isRegularFile(resolve(path), NOFOLLOW_LINKS))
                        ManagedSyntaxPlan.KOTLIN_UNAVAILABLE
                    }
                } else {
                    val plan = ManagedSyntaxPlan.forPath(path)
                    Action(name, path, PermissionCategory.FILE_READ, "Parse this file without running it.", false) {
                        syntaxCheck(plan, bytes(resolve(path)))
                    }
                }
            }
            MANAGED_MOVE_PATH, MANAGED_CREATE_DIRECTORY -> {
                val moving = name == MANAGED_MOVE_PATH
                val fields = if (moving) setOf("source", "path", "reason") else setOf("path", "reason")
                require(args.keys().asSequence().toSet() == fields && reason.isNotBlank())
                val source = if (moving) args.getString("source") else null
                val plan = layout.plan(source, path)
                // Lower modes review the exact source and destination. The dispatcher may
                // admit the same confined operation under a live, explicit maximum grant.
                val approvalReason = if (moving) "Move one project ${if (plan.before.directory) "folder" else "file"} without overwriting: $reason"
                    else reason
                Action(name, path, PermissionCategory.FILE_WRITE, approvalReason, alwaysAsk = moving) {
                    error("Workspace layout operations require a live project guard.")
                }.apply {
                    sourcePath = source
                    changesBytesOnSuccess = true
                    fileEffect = CheckpointFileEffect(path, "missing", plan.before.sha256)
                    guardedPerform = { checkBound ->
                        val evidence = layout.publish(plan, checkBound)
                        if (source != null) layoutReceipt = ManagedLayoutReceipt(source, path, evidence.sha256)
                        JSONObject().put("status", "verified").put("operation", name)
                            .put("destination", path).put("kind", if (evidence.directory) "directory" else "file")
                            .put("verified_entries", evidence.entries).put("verified_bytes", evidence.bytes)
                            .put("sha256", evidence.sha256).apply {
                                if (source != null) put("source", source).put("source_absent", true)
                            }.put("note", "Local file layout verified; no build, tests or Git command ran.").toString()
                    }
                }
            }
            "copy_file" -> {
                // Copy imported text data locally, without asking the model to reproduce every byte.
                // Restrict source to the app-owned import area. A differing destination requires explicit one-time approval.
                val source = args.getString("source")
                require(source.startsWith(".ai/") && source.endsWith(".json", true) && path.endsWith(".json", true))
                require(target != root)
                val content = bytes(resolve(source, readOnly = true))
                val text = content.decodeToString(throwOnInvalidSequence = true)
                require(!SENSITIVE_VALUE.containsMatchIn(text) && !KNOWN_TOKEN.containsMatchIn(text))
                val before = if (Files.exists(target, NOFOLLOW_LINKS)) bytes(target) else null
                val replacing = before != null && !before.contentEquals(content)
                Action(name, path, if (replacing) PermissionCategory.FILE_DELETE else PermissionCategory.FILE_WRITE,
                    "Copy imported JSON: $source", replacing) action@{
                    val fresh = resolve(path)
                    require(bytes(resolve(source, readOnly = true)).contentEquals(content)) { "Import changed before copying." }
                    require(Files.exists(fresh, NOFOLLOW_LINKS) == (before != null))
                    if (before != null) {
                        require(bytes(fresh).contentEquals(before)) { "Destination changed before copying." }
                        if (!replacing) return@action "Destination already matches imported data (SHA-256 ${fingerprint(content)})."
                    }
                    persistText(path, before, content)
                    "Copied ${content.size} bytes; destination SHA-256 ${fingerprint(content)}. JSON syntax not verified."
                }.markMutation(before, content).apply { sourcePath = source }
            }
            "write_file" -> {
                require(target != root)
                val content = args.getString("content").encodeToByteArray()
                require(content.size <= MAX_FILE && content.none { it == 0.toByte() })
                if (progressNoteEdit) requireSafeProgressNote(content)
                val existed = Files.exists(target, NOFOLLOW_LINKS)
                val before = if (existed) bytes(target) else null
                val destructive = before != null && ManagedEditRisk.requiresApproval(path, before, content)
                require(!destructive || reason.isNotBlank()) { "Explain why this file must be replaced." }
                Action(name, path, if (destructive) PermissionCategory.FILE_DELETE else PermissionCategory.FILE_WRITE,
                    reason, destructive) action@{
                    val fresh = resolve(path, allowProgressNote = progressNoteEdit)
                    require(Files.exists(fresh, NOFOLLOW_LINKS) == existed)
                    require(before == null || bytes(fresh).contentEquals(before)) { "The file changed after approval." }
                    if (before != null && content.contentEquals(before)) return@action "File already has the requested contents."
                    persistText(path, before, content)
                    "Saved ${content.size} bytes."
                }.markMutation(before, content)
            }
            "edit_file" -> {
                val oldText = args.getString("old_text")
                val newText = args.getString("new_text")
                if (oldText.isBlank() || oldText.length > MAX_FILE || newText.length > MAX_FILE)
                    throw ManagedExactEditFailure("Use a non-empty exact old_text and a bounded replacement; split larger edits.")
                val limit = editLimit(path)
                if (!Files.isRegularFile(target, NOFOLLOW_LINKS))
                    throw ManagedExactEditFailure("The edit target is not an existing regular file in this workspace.")
                if (Files.size(target) > limit)
                    throw ManagedExactEditFailure("The file exceeds the ${limit / 1024} KiB limit for exact edits on this target.")
                val before = try {
                    bytes(target, limit)
                } catch (_: IllegalArgumentException) {
                    throw ManagedExactEditFailure("This edit only supports bounded, non-binary files.")
                }
                val text = try {
                    before.decodeToString(throwOnInvalidSequence = true)
                } catch (_: java.nio.charset.CharacterCodingException) {
                    throw ManagedExactEditFailure("This edit only supports valid UTF-8 text files.")
                }
                val index = text.indexOf(oldText)
                if (index < 0) throw ManagedExactEditFailure("old_text is not present. Read the relevant lines again and copy the exact original text.")
                if (text.indexOf(oldText, index + 1) >= 0)
                    throw ManagedExactEditFailure("old_text matches more than once. Include nearby lines to identify exactly one occurrence.")
                val output = text.replaceRange(index, index + oldText.length, newText).encodeToByteArray()
                if (output.size > limit || output.any { it == 0.toByte() })
                    throw ManagedExactEditFailure("The result would exceed the ${limit / 1024} KiB edit limit or contain binary data.")
                if (progressNoteEdit) requireSafeProgressNote(output)
                val destructive = ManagedEditRisk.requiresApproval(path, before, output)
                val scopedExactEdit = oldText.length < text.length && ManagedEditRisk.canRememberExactEdit(path, before, output)
                if (destructive && reason.isBlank()) throw ManagedExactEditFailure("Include a reason for this substantial edit; use a smaller exact edit if possible.")
                Action(name, path, if (destructive && !scopedExactEdit) PermissionCategory.FILE_DELETE else PermissionCategory.FILE_WRITE,
                    reason, destructive) action@{
                    val fresh = resolve(path, allowProgressNote = progressNoteEdit)
                    if (!bytes(fresh, limit).contentEquals(before))
                        throw ManagedExactEditFailure("The file changed after approval. Read the updated lines before trying again.")
                    if (output.contentEquals(before)) return@action "No change: the replacement matches the existing text."
                    persistText(path, before, output, limit)
                    "Applied one exact edit."
                }.markMutation(before, output).apply {
                    rememberProjectEdit = scopedExactEdit
                }
            }
            "delete_file" -> {
                require(reason.isNotBlank()) { "Explain why file deletion is needed." }
                val before = bytes(target)
                Action(name, path, PermissionCategory.FILE_DELETE, reason, true) {
                    val fresh = resolve(path)
                    require(bytes(fresh).contentEquals(before)) { "The file changed after approval." }
                    Files.delete(fresh)
                    "Deleted the approved file."
                }.markMutation(before, null)
            }
            else -> error("Tool is not available in managed mode.")
        }
    }

    // A planned mutation counts only after perform() has returned successfully.
    private fun Action.markMutation(before: ByteArray?, after: ByteArray?) = apply {
        val old = fingerprint(before)
        val new = fingerprint(after)
        changesBytesOnSuccess = old != new
        if (changesBytesOnSuccess) fileEffect = CheckpointFileEffect(path, old, new)
    }

    private fun editLimit(path: String): Int =
        if (ManagedEditRisk.canUseWorkspaceRecovery(path)) MANAGED_EXACT_SOURCE_BYTES else MAX_FILE

    private fun requireSafeProgressNote(content: ByteArray) {
        val text = content.decodeToString(throwOnInvalidSequence = true)
        require(!SENSITIVE_VALUE.containsMatchIn(text) && !KNOWN_TOKEN.containsMatchIn(text)) {
            "Progress notes must not contain credentials."
        }
    }

    fun fingerprintPath(path: String): String {
        val target = resolve(path, allowProgressNote = true)
        return fingerprint(if (Files.exists(target, NOFOLLOW_LINKS)) bytes(target, editLimit(path)) else null)
    }

    fun layoutFingerprint(path: String): String {
        val target = resolve(path)
        if (Files.notExists(target, NOFOLLOW_LINKS)) return "missing"
        return layout.evidence(path).sha256
    }

    fun matchesLayoutReceipt(receipt: ManagedLayoutReceipt): Boolean =
        Files.notExists(resolve(receipt.source), NOFOLLOW_LINKS) &&
            layoutFingerprint(receipt.destination) == receipt.sha256

    private fun fingerprint(data: ByteArray?): String = data?.let {
        java.security.MessageDigest.getInstance("SHA-256").digest(it)
            .joinToString("") { byte -> "%02x".format(byte) }
    } ?: "missing"

    private companion object {
        val ZIP_TEXT_TYPES = setOf("patch", "diff", "gd", "tscn", "tres", "godot", "cfg", "json",
            "md", "txt", "kt", "kts", "java", "xml", "js", "ts", "css", "html", "yml", "yaml")
        const val MAX_FILE = 96 * 1024
        const val MAX_SCAN = 2 * 1024 * 1024
        const val MAX_LINES = 200
        val HIDDEN_READ_DIRS = setOf(".ai", ".github", ".docs", ".well-known")
        val HIDDEN_READ_FILES = setOf(".gitignore", ".gitattributes", ".editorconfig", ".dockerignore", ".nojekyll")
        val BINARY_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "avif", "ico", "bmp", "pdf", "zip", "jar",
            "aar", "apk", "aab", "woff", "woff2", "ttf", "otf", "mp3", "mp4", "wav", "so", "dex", "class", "db", "sqlite")
        val ALLOWED_CONTROLS = setOf('\t', '\n', '\r', '\u000c')
        val KNOWN_TOKEN = Regex("""-----BEGIN [A-Z ]*PRIVATE KEY-----|\b(?:gh[pousr]_[A-Za-z0-9]{16,}|github_pat_[A-Za-z0-9_]{16,}|sk-(?:proj-)?[A-Za-z0-9_-]{16,}|xox[baprs]-[A-Za-z0-9-]{12,}|(?:AKIA|ASIA)[0-9A-Z]{16})\b""")
        val SENSITIVE_VALUE = Regex("""(?im)\b(?:api[_-]?key|access[_-]?token|client[_-]?secret|password|private[_-]?key|authorization)["']?\s*[:=]\s*(?:"[^"\r\n]{8,}"|'[^'\r\n]{8,}'|(?:Bearer\s+)?[A-Za-z0-9_.+/=-]{12,})""")
    }
}
