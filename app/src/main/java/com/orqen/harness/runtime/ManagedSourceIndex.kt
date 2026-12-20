package com.orqen.harness.runtime

import com.orqen.harness.intelligence.ContextIntelligence
import org.json.JSONArray
import org.json.JSONObject

/** Bounded file revisions with optional persistent symbol metadata. Advisory, not a compiler. */
internal class ManagedSourceIndex(private val disk: PersistentSourceIndex? = null) {
    private data class Indexed(val revision: String, val lines: List<String>, val symbols: List<IndexedSymbol>, val chars: Int)
    private val entries = LinkedHashMap<String, Indexed>(32, .75f, true)
    private var retained = 0
    private fun index(path: String, text: String): Indexed {
        val revision = ContextIntelligence.hash(text)
        entries[path]?.takeIf { it.revision == revision }?.let { return it }
        val lines = text.lines()
        val symbols = disk?.read(path, revision) ?: lines.mapIndexedNotNull { i, line ->
            val name = patterns.firstNotNullOfOrNull { it.find(line)?.groupValues?.get(1) }
            name?.take(160)?.let { IndexedSymbol(it, i + 1) }
        }.also { disk?.write(path, revision, it) }
        val item = Indexed(revision, lines, symbols, text.length)
        retained += item.chars - (entries.put(path, item)?.chars ?: 0)
        val cursor = entries.entries.iterator()
        while ((retained > 800_000 || entries.size > 96) && cursor.hasNext()) {
            retained -= cursor.next().value.chars
            cursor.remove()
        }
        return item
    }

    fun append(path: String, text: String, mode: String, query: String, results: JSONArray, maxResults: Int = LIMIT) {
        val entry = index(path, text)
        fun append(line: Int, match: String) {
            results.put(JSONObject().put("path", path).put("line", line).put("match", match.take(280)))
        }
        when (mode) {
            "get_file_outline", "find_symbol" -> entry.symbols.asSequence()
                .filter { mode == "get_file_outline" || it.name.equals(query, ignoreCase = true) }
                .take((maxResults.coerceIn(1, 541) - results.length()).coerceAtLeast(0)).forEach { append(it.line, it.name) }
            else -> entry.lines.asSequence().withIndex()
                .filter { it.value.contains(query, ignoreCase = true) }
                .take((maxResults.coerceIn(1, 541) - results.length()).coerceAtLeast(0)).forEach { append(it.index + 1, it.value.trim()) }
        }
    }

    companion object {
        const val LIMIT = 40
        val TOOLS = setOf("search_code", "find_symbol", "get_file_outline")
        val TEXT_SEARCH_EXTENSIONS = setOf("md", "txt", "csv", "tsv", "yaml", "yml", "toml", "ini", "sql", "mjs", "cjs")
        val EXTENSIONS = setOf("kt", "kts", "java", "py", "js", "jsx", "ts", "tsx", "gd", "xml", "json", "go", "rs", "c", "cpp", "h", "swift", "rb", "html", "css", "vue", "svelte")
        private val patterns = listOf(
            Regex("""^\s*(?:(?:export|default|public|private|protected|internal|static|open|final|abstract|sealed|data|enum|async|suspend|override|inline)\s+)*(?:class|interface|object|record|def|fun|func|function|struct|trait|module|namespace|const|type|signal|class_name)\s+([\w$.-]+)"""),
            Regex("""^\s*(?:(?:public|private|protected|static|final|synchronized|abstract)\s+)+[\w<>,.?\[\]]+\s+([\w$]+)\s*\("""),
            Regex("""^\s*["']([^"']{1,140})["']\s*:"""),
            Regex("""^\s*<([\w:.-]+)(?:\s|>|/)"""),
        )
    }
}
