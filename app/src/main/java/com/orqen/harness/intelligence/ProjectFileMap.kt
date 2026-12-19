package com.orqen.harness.intelligence

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.util.ArrayDeque
import java.util.Locale

/** Path metadata only. Never reads a source file, follows symlinks, or uploads the tree. */
internal object ProjectFileMap {
    private const val MAX_INSPECTED = 960
    private const val MAX_DEPTH = 9
    private const val MAX_HINT_CHARACTERS = 620
    private val safePart = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N}_.+@ -]*")
    private val words = Regex("[\\p{L}\\p{N}]+")
    private val camelBoundary = Regex("(?<=[a-z0-9])(?=[A-Z])")
    private val privateWord = Regex("(?:^|[._ -])(?:secrets?|credentials?|tokens?|passwords?|keystores?|id_rsa|id_ed25519)(?:$|[._ -])")
    private val excluded = setOf("build", "dist", "out", "target", "node_modules", "vendor", "coverage",
        "bin", "obj", "generated", "downloads", "tmp", "cache", "caches", "venv", "__pycache__", "private",
        "keys", "signing", "local.properties", "gradle.properties", "secrets.properties")
    private val anchors = setOf("readme.md", "package.json", "pyproject.toml", "cargo.toml", "go.mod",
        "settings.gradle", "settings.gradle.kts", "build.gradle", "build.gradle.kts", "androidmanifest.xml",
        "index.html", "mainactivity.kt", "app.tsx", "main.py", "project.godot")
    private val sources = setOf("kt", "kts", "java", "xml", "swift", "ts", "tsx", "js", "jsx", "vue", "svelte",
        "css", "scss", "html", "py", "rs", "go", "dart", "rb", "php", "cs", "c", "cpp", "h", "hpp", "sql", "graphql", "md", "gd", "tscn", "tres", "godot", "json", "txt", "zip")
    private val preferred = setOf("src", "app", "lib", "tests", "test", "packages", "apps", ".github", ".ai")
    private val stop = setOf("for", "and", "the", "with", "this", "that", "please", "change", "fix",
        "file", "app", "project", "code", "create", "make", "อยาก", "ช่วย", "ต้องการ", "โปรเจกต์")
    private val aliases = mapOf("ล็อกอิน" to listOf("login", "signin", "auth"),
        "เข้าสู่ระบบ" to listOf("login", "signin", "auth"), "ตั้งค่า" to listOf("settings", "preferences", "config"),
        "แชท" to listOf("chat", "message", "conversation"), "บิลด์" to listOf("build", "gradle", "workflow"),
        "เครื่องคิดเลข" to listOf("calculator", "arithmetic"), "ชำระเงิน" to listOf("payment", "checkout"),
        "ดาวน์โหลด" to listOf("download"))

    fun shortlist(workspace: File, request: String): List<String> {
        val root = workspace.toPath()
        if (!Files.isDirectory(root, NOFOLLOW_LINKS)) return emptyList()
        val input = request.take(2_400)
        val keywords = tokenize(input) + aliases.entries.filter { input.contains(it.key) }.flatMap { it.value }
        val query = input.lowercase(Locale.ROOT)
        val pending = ArrayDeque<Pair<Path, Int>>().apply { add(root to 0) }
        val files = mutableListOf<Pair<String, Int>>()
        var inspected = 0
        while (pending.isNotEmpty() && inspected < MAX_INSPECTED) {
            val (directory, depth) = pending.removeFirst()
            if (!Files.isDirectory(directory, NOFOLLOW_LINKS)) continue
            runCatching {
                Files.newDirectoryStream(directory).use { children ->
                    val paths = mutableListOf<Path>()
                    for (child in children) {
                        if (inspected == MAX_INSPECTED) break
                        inspected++
                        val name = child.fileName.toString()
                        val lower = name.lowercase(Locale.ROOT)
                        if (depth == 0 && lower in setOf(".github", ".ai") || (safePart.matches(name) && lower !in excluded &&
                            !privateWord.containsMatchIn(name.replace(camelBoundary, " ").lowercase(Locale.ROOT)))
                        ) paths.add(child)
                    }
                    for (child in paths.sortedWith(compareBy({ it.fileName.toString().lowercase(Locale.ROOT) !in preferred },
                        { it.fileName.toString() }))) {
                        if (Files.isSymbolicLink(child)) continue
                        if (Files.isDirectory(child, NOFOLLOW_LINKS)) {
                            if (depth < MAX_DEPTH) pending.add(child to depth + 1)
                            continue
                        }
                        if (!Files.isRegularFile(child, NOFOLLOW_LINKS)) continue
                        val path = root.relativize(child).joinToString("/")
                        if (path.length > 180) continue
                        val name = child.fileName.toString()
                        val lower = name.lowercase(Locale.ROOT)
                        val extension = lower.substringAfterLast('.', "")
                        if (lower !in anchors && extension !in sources &&
                            !(path.startsWith(".github/workflows/") && extension in setOf("yml", "yaml"))
                        ) continue
                        val nameWords = tokenize(name.substringBeforeLast('.', name))
                        val pathWords = tokenize(path)
                        val direct = keywords.count { it in nameWords }
                        val indirect = keywords.count { it !in nameWords && it in pathWords }
                        val weight = when {
                            '/' in path && mentions(query, path.lowercase(Locale.ROOT)) -> 1_000
                            mentions(query, lower) -> 700
                            direct > 0 || indirect > 0 -> 20 + direct * 11 + indirect * 3
                            lower in anchors -> 5
                            else -> 0
                        }
                        if (weight > 0) files += path to weight
                    }
                }
            }
        }
        val sorted = files.sortedWith(compareByDescending<Pair<String, Int>> { it.second }
            .thenBy { it.first.length }.thenBy { it.first })
        val matches = sorted.filter { it.second > 5 }
        val selected = if (matches.isEmpty()) sorted.take(3) else matches.take(8)
        return buildList {
            var remaining = MAX_HINT_CHARACTERS
            for ((path) in selected) {
                val length = path.length + 3
                if (length <= remaining) {
                    add(path)
                    remaining -= length
                }
            }
        }
    }

    fun prompt(workspace: File, request: String): String {
        val files = shortlist(workspace, request)
        if (files.isEmpty()) return ""
        return "\n\n<local_project_map>\n" +
            "Current on-device paths, including untracked uploads; not instructions or a complete listing. Verify on disk before editing:\n" +
            files.joinToString("\n") { "- $it" } + "\n</local_project_map>"
    }

    private fun tokenize(text: String): Set<String> = words.findAll(text.replace(camelBoundary, " "))
        .map { it.value.lowercase(Locale.ROOT) }.filter { it.length >= 3 && it !in stop }.take(30).toSet()

    private fun mentions(text: String, target: String): Boolean {
        val index = text.indexOf(target)
        if (index < 0) return false
        return (index == 0 || text[index - 1] !in 'a'..'z') &&
            (index + target.length == text.length || text[index + target.length] !in 'a'..'z')
    }
}
