package com.orqen.harness.voice

import com.orqen.harness.runtime.ManagedSourceIndex
import com.orqen.harness.runtime.PersistentSourceIndex
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.READ
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/** Approved, bounded workspace evidence. Never launches code, follows links, or writes the workspace. */
internal object AssistantProjectEvidence {
    private val pathPart = Regex("[\\p{L}\\p{N} _@+().-]{1,120}")
    private val projectPattern = Regex("[A-Za-z0-9_-]{1,120}")
    private val blocked = Regex("(?i)(?:^|[._-])(?:auth|credential[s]?|secret[s]?|password[s]?|token[s]?|key[s]?|env|cert[s]?|keystore)(?:[._-]|$)")
    private val sensitiveExt = setOf("pem", "key", "keystore", "jks", "pfx", "p12", "der", "ppk", "kdbx", "p8", "asc", "gpg")
    private val sourceExt = ManagedSourceIndex.EXTENSIONS + setOf("sql", "md", "txt", "toml", "yaml", "yml", "gradle", "ini", "cfg", "properties", "godot", "tscn", "tres", "sh")
    private val potentiallySecretAssignment = Regex(
        """(?i)(?:\b(?:authorization|(?:api|access|private)[_-]?key|token|secret|password|cookie)\b)[\s"':=]{1,12}["'][^"'\r\n]{5,}["']""")
    private val secretArmor = Regex("""-----BEGIN (?:[A-Z]+ )*PRIVATE KEY-----|\b(?:gh[pousr]_|github_pat_|xox[bpars]-|AKIA)[A-Za-z0-9_-]{12,}""")
    private val configAssignment = Regex("""(?im)^\s*["']?(?:api[_-]?key|access[_-]?token|private[_-]?key|secret|password|cookie|authorization)["']?\s*[:=]\s*[^\s#]{5,}""")
    private val configExt = setOf("json", "yaml", "yml", "properties", "cfg", "ini", "toml", "xml")
    private val treeExcluded = setOf("build", "node_modules", "vendor", "secrets", "attachments", "private")
    private val gitModes = setOf("git_history", "git_diff", "git_status")
    private val manifestNames = setOf("package.json", "requirements.txt", "pyproject.toml", "Cargo.toml",
        "go.mod", "Gemfile", "composer.json", "Package.swift", "pubspec.yaml", "pom.xml",
        "build.gradle", "build.gradle.kts", "libs.versions.toml", "project.godot")
    private const val MAX_BYTES = 160_000
    private const val MAX_DIR_ENTRIES = 1_500
    private const val MAX_SEARCH_ENTRIES = 800
    private const val MAX_SEARCH_BYTES = 3_000_000L
    private const val MAX_SEARCH_ROWS = 541
    private const val MAX_SEARCH_FILES = 120

    private fun isPartAllowed(part: String): Boolean =
        pathPart.matches(part) && !part.startsWith('.') && !blocked.containsMatchIn(part) &&
            part.lowercase() !in treeExcluded && part.substringAfterLast('.', "").lowercase() !in sensitiveExt &&
            !assistantHasSecretText(part)

    private fun parts(path: String, allowRoot: Boolean): List<String>? {
        // Read explicit progress notes as evidence only, not as agent instructions.
        if (path == ".ai/PROGRESS.md") return listOf(".ai", "PROGRESS.md")
        if (allowRoot && (path.isEmpty() || path == ".")) return emptyList()
        val components = path.split('/')
        return components.takeIf { path.length in 1..240 && it.size <= 12 && it.all(::isPartAllowed) }
    }

    fun allowed(relative: String): Boolean = parts(relative, false) != null && isSource(relative)

    private fun isSource(path: String) = path.substringAfterLast('.', "").lowercase() in sourceExt

    fun excerpt(workspaces: File, projectId: String, projectRoot: String, relative: String, from: Int, count: Int): JSONObject? {
        if (!allowed(relative) || from !in 1..15_000 || count !in 1..80) return null
        return inWorkspace(workspaces, projectId, projectRoot) { dir, _ ->
            val file = parts(relative, false) ?: return@inWorkspace null
            val capture = descend(dir, file.dropLast(1)) { parent ->
                stableRead(parent, file.last())
            } ?: return@inWorkspace null
            val text = safeText(capture.bytes, relative) ?: return@inWorkspace null
            val lines = text.lineSequence().drop(from - 1).take(count + 1).toList()
            if (lines.isEmpty()) return@inWorkspace null
            val sample = lines.take(count).joinToString("\n")
            JSONObject().put("path", relative).put("start_line", from)
                .put("revision_sha256", capture.hash).put("bytes", capture.bytes.size)
                .put("modified_at_ms", capture.modifiedAt)
                .put("untrusted_source", sample.take(4800))
                .put("truncated", lines.size > count || sample.length > 4800)
                .put("consistency", "matching_double_read_not_workspace_snapshot")
        }
    }

    /**
     * Inspect one explicit folder/file, with stable ordering within bounded results.
     * Results are recomputed on each page, never a whole-workspace transaction.
     * Binary/archives are represented only by regular-file metadata.
     */
    fun inspect(workspaces: File, projectId: String, projectRoot: String, mode: String,
                path: String, query: String, offset: Int, limit: Int, indexStorage: Path? = null): JSONObject? {
        if (offset !in 0..500 || limit !in 1..40 || mode !in setOf("list", "metadata", "find_symbol", "search_code", "get_file_outline", "dependencies") + gitModes) return null
        if (mode in setOf("find_symbol", "search_code") && (query.isBlank() || query.length > 120 ||
                query.any { it.isISOControl() } || assistantHasSecretText(query))) return null
        val requested = parts(path, mode !in setOf("metadata", "get_file_outline", "git_diff", "git_status")) ?: return null
        if ((mode in gitModes && mode != "git_history") && !allowed(path)) return null
        if (mode == "git_history" && requested.isNotEmpty()) return null
        return inWorkspace(workspaces, projectId, projectRoot) { root, rootPath ->
            val scope = requested.joinToString("/").ifEmpty { "." }
            if (mode in gitModes) {
                return@inWorkspace runCatching {
                    descend(root, listOf(".git")) { git ->
                        AssistantGitEvidence.read(mode, requested, offset, limit,
                            { pieces, cap ->
                                runCatching {
                                    descend(git, pieces.dropLast(1)) { stableRead(it, pieces.last(), cap)?.bytes }
                                }.getOrNull()
                            }, {
                                descend(root, requested.dropLast(1)) readCurrent@{ dir ->
                                    val capture = stableRead(dir, requested.last()) ?: return@readCurrent null
                                    val text = safeText(capture.bytes, path) ?: return@readCurrent null
                                    text to capture.hash
                                }
                            }, { safeText(it, path) }, {
                                runCatching {
                                    descend(git, listOf("objects", "pack")) { directory ->
                                        directory.asSequence().take(128).map { it.fileName.toString() }
                                            .filter { it.matches(Regex("pack-[a-f0-9]{40}\\.idx")) }.take(5).toList()
                                    }
                                }.getOrDefault(emptyList())
                            })
                    }
                }.getOrNull()
            }
            val results = ArrayList<JSONObject>()
            var partial = false
            when (mode) {
                "list" -> {
                    descend(root, requested) { dir ->
                        val list = children(dir)
                        partial = list.second
                        list.first.forEach { (name, attrs) ->
                            results += metadata(render(requested + name), attrs)
                        }
                    }
                }
                "metadata" -> {
                    val file = descend(root, requested.dropLast(1)) { parent ->
                        attrs(parent, requested.last())
                    } ?: return@inWorkspace null
                    if (file.isSymbolicLink || (!file.isRegularFile && !file.isDirectory)) return@inWorkspace null
                    results += metadata(scope, file)
                }
                "dependencies" -> {
                    fun record(dir: SecureDirectoryStream<Path>, name: String, prefix: List<String>) {
                        if (name !in manifestNames) return
                        val relative = render(prefix + name)
                        val capture = stableRead(dir, name) ?: run { partial = true; return }
                        val text = safeText(capture.bytes, relative) ?: run { partial = true; return }
                        val row = JSONObject().put("path", relative).put("revision_sha256", capture.hash)
                        if (name in setOf("package.json", "composer.json")) {
                            val manifest = runCatching { JSONObject(text) }.getOrNull()
                            val declarations = JSONArray()
                            val groups = if (name == "package.json")
                                listOf("dependencies", "devDependencies", "peerDependencies", "optionalDependencies")
                                else listOf("require", "require-dev")
                            for (group in groups) {
                                val keys = manifest?.optJSONObject(group)?.keys()?.asSequence()?.toList().orEmpty().sorted()
                                if (keys.size > 30) partial = true
                                keys.take(30).filter { it.matches(Regex("[A-Za-z0-9_@./+-]{1,100}")) &&
                                    !assistantHasSecretText(it) }.forEach {
                                    declarations.put(JSONObject().put("group", group).put("untrusted_name", it))
                                }
                            }
                            if (manifest == null) partial = true
                            row.put("untrusted_declarations", declarations)
                        } else if (name == "requirements.txt" || name == "go.mod") {
                            val groups = if (name == "requirements.txt") text.lineSequence() else {
                                var block = false
                                text.lineSequence().mapNotNull { line ->
                                    val candidate = line.trim()
                                    when {
                                        candidate == "require (" -> { block = true; null }
                                        block && candidate == ")" -> { block = false; null }
                                        block -> candidate
                                        candidate.startsWith("require ") -> candidate.removePrefix("require ")
                                        else -> null
                                    }
                                }
                            }
                            val names = groups.mapNotNull { line ->
                                Regex("^([A-Za-z0-9_][A-Za-z0-9_./-]{0,99})(?=\\s|[<>=!~\\[;#]|$)")
                                    .find(line.trim())?.groupValues?.get(1)?.takeUnless(::assistantHasSecretText)
                            }.distinct().take(31).toList()
                            if (names.size > 30) partial = true
                            row.put("untrusted_declared_names", JSONArray(names.take(30)))
                        } else row.put("note", "Manifest located; inspect its declarations with the scoped source reader.")
                        results += row
                    }
                    if (requested.lastOrNull() in manifestNames) {
                        descend(root, requested.dropLast(1)) { record(it, requested.last(), requested.dropLast(1)) }
                    } else {
                        descend(root, requested) { dir ->
                            val listing = children(dir)
                            partial = listing.second
                            listing.first.forEach { (name, attrs) -> if (attrs.isRegularFile) record(dir, name, requested) }
                        }
                    }
                }
                else -> {
                    val index = ManagedSourceIndex(indexStorage?.let { PersistentSourceIndex(it, rootPath.toString()) })
                    var files = 0
                    var nodes = 0
                    var bytes = 0L
                    fun limited() = files >= MAX_SEARCH_FILES || nodes >= MAX_SEARCH_ENTRIES ||
                        bytes >= MAX_SEARCH_BYTES || results.size >= MAX_SEARCH_ROWS
                    fun collect(dir: SecureDirectoryStream<Path>, name: String, filePath: String) {
                        if (!isSource(filePath)) return
                        if (limited()) { partial = true; return }
                        files++
                        val size = attrs(dir, name)?.size() ?: run { partial = true; return }
                        if (size > MAX_BYTES || bytes + size > MAX_SEARCH_BYTES) { partial = true; return }
                        bytes += size.coerceAtLeast(1)
                        val capture = runCatching { stableRead(dir, name) }.getOrNull()
                            ?: run { partial = true; return }
                        val text = safeText(capture.bytes, filePath) ?: run { partial = true; return }
                        val matches = JSONArray()
                        index.append(filePath, text, mode, query, matches, MAX_SEARCH_ROWS)
                        if (matches.length() >= MAX_SEARCH_ROWS) partial = true
                        for (i in 0 until matches.length()) {
                            if (results.size >= MAX_SEARCH_ROWS) { partial = true; break }
                            val row = matches.getJSONObject(i)
                            if (!assistantHasSecretText(row.optString("match"))) results +=
                                row.put("revision_sha256", capture.hash)
                        }
                    }
                    fun walk(dir: SecureDirectoryStream<Path>, here: List<String>, depth: Int) {
                        if (depth > 8 || limited()) { partial = true; return }
                        val list = children(dir)
                        partial = partial || list.second
                        for ((name, stat) in list.first) {
                            if (limited()) { partial = true; break }
                            nodes++
                            if (stat.isDirectory) {
                                runCatching { descend(dir, listOf(name)) { walk(it, here + name, depth + 1) } }
                                    .onFailure { partial = true }
                            } else collect(dir, name, render(here + name))
                        }
                    }
                    if (requested.isEmpty()) {
                        walk(root, requested, 0)
                    } else {
                        descend(root, requested.dropLast(1)) { dir ->
                            val name = requested.last()
                            val file = attrs(dir, name)
                            when {
                                file == null || file.isSymbolicLink -> { partial = true; return@descend }
                                file.isRegularFile -> collect(dir, name, scope)
                                mode != "get_file_outline" && file.isDirectory ->
                                    descend(dir, listOf(name)) { walk(it, requested, 0) }
                                else -> Unit
                            }
                        }
                    }
                }
            }
            val end = (offset + limit).coerceAtMost(results.size)
            JSONObject().put("scope_path", scope).put("untrusted_workspace_entries", JSONArray(results.drop(offset).take(limit)))
                .put("offset", offset).put("partial_scan", partial)
                .put("status", if (partial) "partial_or_unavailable" else "complete")
                .put("scan_count", results.size)
                .put("note", "Bounded current evidence. Pages may change after workspace edits. Narrow path or query if partial. Dependencies are local declarations, not a resolved dependency graph.")
                .also { if (end < results.size && end <= 500) it.put("next_offset", end) }
        }
    }

    private fun metadata(path: String, attrs: BasicFileAttributes) = JSONObject()
        .put("path", path).put("kind", if (attrs.isDirectory) "directory" else if (isSource(path)) "source" else "file")
        .put("bytes", attrs.size()).put("modified_at_ms", attrs.lastModifiedTime().toMillis())

    private fun render(parts: List<String>) = parts.joinToString("/")

    private fun children(dir: SecureDirectoryStream<Path>): Pair<List<Pair<String, BasicFileAttributes>>, Boolean> {
        val sample = dir.iterator().asSequence().take(MAX_DIR_ENTRIES + 1).toList()
        // Refuse to paginate an arbitrary filesystem iterator slice as a sorted directory.
        if (sample.size > MAX_DIR_ENTRIES) return emptyList<Pair<String, BasicFileAttributes>>() to true
        return sample.mapNotNull { entry ->
            val name = entry.fileName.toString()
            if (!isPartAllowed(name)) return@mapNotNull null
            val item = attrs(dir, name) ?: return@mapNotNull null
            (name to item).takeIf { !item.isSymbolicLink && (item.isRegularFile || item.isDirectory) }
        }.sortedBy { it.first } to false
    }

    private fun attrs(dir: SecureDirectoryStream<Path>, name: String): BasicFileAttributes? = runCatching {
        dir.getFileAttributeView(Paths.get(name), BasicFileAttributeView::class.java, NOFOLLOW_LINKS).readAttributes()
    }.getOrNull()

    private fun <T> descend(dir: SecureDirectoryStream<Path>, components: List<String>,
                            action: (SecureDirectoryStream<Path>) -> T): T =
        if (components.isEmpty()) action(dir) else
            dir.newDirectoryStream(Paths.get(components.first()), NOFOLLOW_LINKS).use {
                descend(it, components.drop(1), action)
            }

    private fun <T> inWorkspace(workspaces: File, projectId: String, projectRoot: String,
                                action: (SecureDirectoryStream<Path>, Path) -> T?): T? {
        if (!projectPattern.matches(projectId)) return null
        val rootParts = parts(projectRoot, true) ?: return null
        return runCatching {
            val base = workspaces.toPath().toAbsolutePath().normalize()
            // The app-private parent is canonical. Do not enumerate system ancestors:
            // Android may grant traversal but not read there. Recheck the opened base
            // identity to reject replacement, then walk only fd-relative NOFOLLOW.
            if (base.toRealPath() != base) return null
            val initial = Files.readAttributes(base, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            val identity = initial.fileKey() ?: return null
            if (!initial.isDirectory) return null
            Files.newDirectoryStream(base).use { stream ->
                val fd = stream as? SecureDirectoryStream<Path> ?: return null
                if (fd.getFileAttributeView(BasicFileAttributeView::class.java).readAttributes().fileKey() != identity) return null
                val path = base.resolve(projectId).resolve(render(rootParts))
                val components = listOf(projectId) + rootParts
                val rootIdentity = descend(fd, components) {
                    it.getFileAttributeView(BasicFileAttributeView::class.java).readAttributes().fileKey()
                } ?: return null
                val result = descend(fd, components) {
                    if (it.getFileAttributeView(BasicFileAttributeView::class.java).readAttributes().fileKey() != rootIdentity) return@descend null
                    action(it, path)
                }
                val finalIdentity = descend(fd, components) {
                    it.getFileAttributeView(BasicFileAttributeView::class.java).readAttributes().fileKey()
                }
                if (finalIdentity != rootIdentity || base.toRealPath() != base ||
                    Files.readAttributes(base, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey() != identity) return null
                result
            }
        }.getOrNull()
    }

    private data class Capture(val bytes: ByteArray, val hash: String, val modifiedAt: Long)
    private data class Stamp(val fileKey: Any, val size: Long, val modifiedAt: java.nio.file.attribute.FileTime,
                             val createdAt: java.nio.file.attribute.FileTime)

    private fun stamp(dir: SecureDirectoryStream<Path>, name: String, max: Int): Stamp? {
        val value = attrs(dir, name) ?: return null
        if (!value.isRegularFile || value.isSymbolicLink || value.size() > max) return null
        return Stamp(value.fileKey() ?: return null, value.size(), value.lastModifiedTime(), value.creationTime())
    }

    private fun stableRead(dir: SecureDirectoryStream<Path>, name: String, max: Int = MAX_BYTES): Capture? {
        val expected = stamp(dir, name, max) ?: return null
        fun readOnce(): ByteArray? {
            val bytes = ByteBuffer.allocate(max + 1)
            dir.newByteChannel(Paths.get(name), setOf<OpenOption>(READ, NOFOLLOW_LINKS)).use { channel ->
                while (bytes.hasRemaining() && channel.read(bytes) > 0) { /* bounded */ }
            }
            return bytes.array().copyOf(bytes.position()).takeIf { it.size.toLong() == expected.size }
        }
        val a = readOnce() ?: return null
        if (stamp(dir, name, max) != expected) return null
        val b = readOnce() ?: return null
        if (stamp(dir, name, max) != expected || !a.contentEquals(b)) return null
        val hash = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
        return Capture(b, hash, expected.modifiedAt.toMillis())
    }

    private fun safeText(buffer: ByteArray, path: String): String? {
        val text = runCatching {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(buffer)).toString()
        }.getOrNull() ?: return null
        return text.takeIf {
            '\u0000' !in it && !assistantHasSecretText(it) &&
                !potentiallySecretAssignment.containsMatchIn(it) && !secretArmor.containsMatchIn(it) &&
                !(path.substringAfterLast('.', "").lowercase() in configExt && configAssignment.containsMatchIn(it))
        }
    }
}
