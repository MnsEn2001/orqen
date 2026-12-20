package com.orqen.harness.browser

import java.io.File
import java.net.URI

/** Project preview selection. A phone's listening loopback ports have no project ownership. */
object DevServerManager {
    private val loopback = setOf("127.0.0.1", "localhost", "[::1]", "::1")

    fun detectFramework(projectRoot: File?): WebFrameworkKind {
        if (projectRoot == null || !projectRoot.isDirectory) return WebFrameworkKind.UNKNOWN
        val pkgJson = File(projectRoot, "package.json")
        if (pkgJson.isFile) {
            val content = runCatching { pkgJson.readText().lowercase() }.getOrDefault("")
            return when {
                "\"next\"" in content -> WebFrameworkKind.NEXTJS
                "\"nuxt\"" in content -> WebFrameworkKind.NUXT
                "\"astro\"" in content -> WebFrameworkKind.ASTRO
                "\"@angular/core\"" in content -> WebFrameworkKind.ANGULAR
                "\"svelte\"" in content -> WebFrameworkKind.SVELTE
                "\"vue\"" in content -> WebFrameworkKind.VUE
                "\"vite\"" in content -> WebFrameworkKind.VITE
                "\"react\"" in content -> WebFrameworkKind.REACT
                "\"express\"" in content -> WebFrameworkKind.EXPRESS
                else -> WebFrameworkKind.VITE
            }
        }
        val pyProject = File(projectRoot, "pyproject.toml").takeIf(File::isFile)
            ?: File(projectRoot, "requirements.txt").takeIf(File::isFile)
        if (pyProject != null) {
            val content = runCatching { pyProject.readText().lowercase() }.getOrDefault("")
            return when {
                "fastapi" in content -> WebFrameworkKind.FASTAPI
                "django" in content -> WebFrameworkKind.DJANGO
                "flask" in content -> WebFrameworkKind.FLASK
                else -> WebFrameworkKind.UNKNOWN
            }
        }
        if (File(projectRoot, "manage.py").isFile) return WebFrameworkKind.DJANGO
        if (findStaticEntryHtml(projectRoot) != null) return WebFrameworkKind.STATIC_HTML
        return WebFrameworkKind.UNKNOWN
    }

    fun findStaticEntryHtml(projectRoot: File?): String? {
        if (projectRoot == null || !projectRoot.isDirectory) return null
        val candidates = listOf("index.html", "public/index.html", "dist/index.html", "build/index.html", "docs/index.html")
        return candidates.firstOrNull { File(projectRoot, it).isFile }
    }

    /**
     * Prefer the already scoped project-terminal URL or an explicit game entry supplied by
     * the workspace screen. Do not scan the device's shared ports or infer ownership from
     * a server's framework, response, or use of a common port.
     */
    fun resolveBestPreviewUrl(projectRoot: File?, scopedPreviewUrl: String? = null): String? {
        if (projectRoot?.isDirectory != true) return null
        scopedPreviewUrl?.takeIf(::isScopedPreviewUrl)?.let { return it }
        return findStaticEntryHtml(projectRoot)?.let(WorkspacePathHandler::buildWorkspaceUrl)
    }

    private fun isScopedPreviewUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        if (uri.userInfo != null) return false
        return ((scheme == "http" || scheme == "https") && host in loopback && uri.port in 1..65535) ||
            scheme == "https" && host == WorkspacePathHandler.HOST && uri.port == -1 &&
            uri.path?.startsWith(WorkspacePathHandler.PATH_PREFIX) == true &&
            WorkspacePathHandler.sanitizeRelPath(uri.path) != null
    }
}
