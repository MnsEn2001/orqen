package com.orqen.harness.runtime

/** Classify the change to existing contents, not the size of the model's tool arguments. */
internal object ManagedEditRisk {
    private val projectFiles = setOf(
        "package.json", "package-lock.json", "settings.gradle", "settings.gradle.kts",
        "build.gradle", "build.gradle.kts", "androidmanifest.xml", "dockerfile",
        "docker-compose.yml", "compose.yml", "makefile", "pyproject.toml", "cargo.toml",
        "project.godot", "export_presets.cfg", "plugin.cfg", "requirements.txt", "gradle.properties", "gradle-wrapper.properties",
    )
    private val editable = setOf(
        "css", "scss", "less", "html", "htm", "js", "mjs", "cjs", "ts", "jsx", "tsx",
        "kt", "kts", "java", "py", "go", "rs", "swift", "dart", "vue", "svelte",
        "md", "txt", "json", "xml", "yml", "yaml", "toml", "gd", "tscn", "tres",
    )

    /** Recover ordinary text and the one explicitly writable progress note, not other hidden paths. */
    fun canUseWorkspaceRecovery(path: String): Boolean {
        if (path == MANAGED_PROGRESS_NOTE) return true
        if (path.isBlank() || path.length > 350 || path.split('/').any { part ->
                part.isBlank() || part.startsWith('.') || part.any { it.isISOControl() || it == ':' || it == '\\' } ||
                    part.lowercase() in setOf("node_modules", "build", "dist") || ProtectedProjectPath.isProtected(part)
            }) return false
        val name = path.substringAfterLast('/').lowercase()
        return name in projectFiles || name.substringAfterLast('.', "") in editable + setOf("gradle", "cfg", "sh", "godot", "ini", "properties", "csv", "tsv", "sql")
    }

    /** Explicit owner consent for exact source edits only, never blanking/replacing an entire file,
     * build/dependency configuration, executable scripts or deletion. */
    fun canRememberExactEdit(path: String, before: ByteArray, after: ByteArray): Boolean {
        val name = path.substringAfterLast('/').lowercase()
        if (name in projectFiles || name.substringAfterLast('.', "") !in editable) return false
        val old = runCatching { before.decodeToString(throwOnInvalidSequence = true) }.getOrNull() ?: return false
        val new = runCatching { after.decodeToString(throwOnInvalidSequence = true) }.getOrNull() ?: return false
        if (old.isBlank() || new.isBlank()) return false
        // Bound to the existing source: do not grant blanket replacement permission.
        val prefix = old.commonPrefixWith(new).length
        val suffix = old.substring(prefix).commonSuffixWith(new.substring(prefix)).length
        val kept = prefix + suffix
        val removed = old.length - kept
        val added = new.length - kept
        return kept >= 12 && kept.toLong() * 4 >= old.length.toLong() * 3 &&
            removed <= 2_000 && added <= 3_000 && (removed != 0 || added != 0)
    }

    fun requiresApproval(path: String, before: ByteArray, after: ByteArray): Boolean {
        if (before.contentEquals(after)) return false
        val old = runCatching { before.decodeToString(throwOnInvalidSequence = true) }.getOrNull() ?: return true
        val new = runCatching { after.decodeToString(throwOnInvalidSequence = true) }.getOrNull() ?: return true
        if (new.isBlank()) return old.isNotBlank()
        val name = path.substringAfterLast('/').lowercase()
        // Build/dependency/entry configuration keeps the existing stricter replacement gate.
        if (name in projectFiles || name.substringAfterLast('.', "") !in editable) return !new.startsWith(old)
        if (new.startsWith(old)) return false
        val prefix = old.commonPrefixWith(new).length
        val suffix = old.substring(prefix).commonSuffixWith(new.substring(prefix)).length
        val kept = prefix + suffix
        val removed = old.length - kept
        val added = new.length - kept
        // Tiny exact edits in small files, and local hunks in longer files.
        if (kept >= 12 && removed <= 24 && added <= 160 && kept >= removed * 2) return false
        if (kept >= 40 && kept * 2 >= old.length && removed <= 1_400 && added <= 2_500) return false

        // A model may send the entire CSS or source file to make several small edits.
        // Look for retained nonblank lines in their original order. Blank padding or
        // duplicated short delimiters cannot make an unrelated overwrite count as safe.
        val oldLines = old.lineSequence().filter { it.trim().length >= 8 }.map(String::trim).toList()
        val newLines = new.lineSequence().filter { it.trim().length >= 8 }.map(String::trim).toList()
        val matched = orderedRetainedChars(oldLines, newLines)
        val oldChars = oldLines.sumOf(String::length)
        val newChars = newLines.sumOf(String::length)
        val preserved = matched >= 100 && matched * 4 >= oldChars * 3
        val bounded = newChars - matched <= maxOf(1_000, oldChars / 2) &&
            new.length <= old.length + maxOf(2_500, old.length / 2)
        return !preserved || !bounded
    }

    private fun orderedRetainedChars(old: List<String>, new: List<String>): Int {
        val positions = new.withIndex().groupBy({ it.value }, { it.index })
        var next = 0
        var retained = 0
        for (line in old) {
            val candidates = positions[line] ?: continue
            val found = candidates.binarySearch(next)
            val index = candidates.getOrNull(if (found >= 0) found else -found - 1) ?: continue
            retained += line.length
            next = index + 1
        }
        return retained
    }
}
