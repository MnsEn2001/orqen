package com.orqen.harness.runtime

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

/** Independent web capability: a repository can contain web and Android at the same time. */
internal object WebsiteProjectMarkers {
    private val ignored = setOf("node_modules", "build", "dist", "target", "vendor", "test", "tests", "androidTest")
    private val markers = setOf("vite.config.js", "vite.config.ts", "vite.config.mjs", "next.config.js", "next.config.ts",
        "next.config.mjs", "nuxt.config.ts", "astro.config.mjs", "svelte.config.js", "angular.json")
    private val webPackages = Regex("""(?i)"(?:vite|next|react|react-dom|vue|nuxt|@angular/core|@sveltejs/kit|svelte|astro)"\s*:""")

    fun detect(root: File, includeNested: Boolean = true): Boolean {
        val pending = ArrayDeque<Pair<Path, Int>>()
        pending.add(root.toPath() to 0)
        var visited = 0
        var scanned = 0
        while (pending.isNotEmpty() && visited++ < 80 && scanned < 800) {
            val (path, depth) = pending.removeFirst()
            if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) continue
            try {
                Files.newDirectoryStream(path).use { paths ->
                    for (child in paths) {
                        if (scanned++ >= 800) break
                        val name = child.fileName.toString()
                        if (name.startsWith('.') || name in ignored || Files.isSymbolicLink(child)) continue
                        if (Files.isDirectory(child, LinkOption.NOFOLLOW_LINKS) && includeNested && depth < 2) pending.add(child to depth + 1)
                        if (!Files.isRegularFile(child, LinkOption.NOFOLLOW_LINKS)) continue
                        if (name == "index.html" || name in markers) return true
                        if (name == "package.json" && Files.size(child) <= 65_536L &&
                            webPackages.containsMatchIn(Files.newInputStream(child).bufferedReader().use { it.readText() })) return true
                    }
                }
            } catch (_: Exception) {
                // A missing or unreadable marker is not evidence of a web app.
            }
        }
        return false
    }
}
