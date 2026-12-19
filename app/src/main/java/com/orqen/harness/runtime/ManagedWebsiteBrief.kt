package com.orqen.harness.runtime

internal object ManagedWebsiteBrief {
    const val REQUEST_FILES = "[Orqen check: this is a website creation task; actual site source files are required.]"

    fun hasWebsiteSource(root: java.nio.file.Path): Boolean {
        val list = java.util.ArrayDeque<Pair<java.nio.file.Path, Int>>()
        var visited = 0
        list.add(root to 0)
        while (list.isNotEmpty() && visited < 1600) {
            val (dir, depth) = list.removeFirst()
            java.nio.file.Files.newDirectoryStream(dir).use { entries ->
                for (path in entries) {
                    if (++visited > 1600) break
                    val name = path.fileName.toString().lowercase()
                    if (name.startsWith('.') || name in setOf("node_modules", "build", "dist", "vendor")) continue
                    val attrs = java.nio.file.Files.readAttributes(path, java.nio.file.attribute.BasicFileAttributes::class.java,
                        java.nio.file.LinkOption.NOFOLLOW_LINKS)
                    if (attrs.isDirectory && depth < 4) list.add(path to depth + 1)
                    if (attrs.isRegularFile && attrs.size() > 0L &&
                        (name.endsWith(".html") || Regex("""(?:page|app|main|index)\.(?:tsx?|jsx|vue|svelte|astro)""").matches(name)))
                        return true
                }
            }
        }
        return false
    }

    const val instructions = "This is a WEBSITE, not Android. Do not add Gradle, an APK workflow, or require GitHub. " +
        "On a new empty website, when asked to implement and no framework/backend was specified, " +
        "create a working root index.html plus local CSS and JavaScript as needed. Use relative asset URLs. " +
        "Write the actual files and read back the entry point before reporting completion. " +
        "Honor any requested framework; preserve existing project structure. Report unrun build, browser and functional checks honestly."
}
