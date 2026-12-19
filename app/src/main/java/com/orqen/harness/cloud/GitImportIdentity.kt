package com.orqen.harness.cloud

import com.orqen.harness.model.projectSlug
import java.net.URI

private const val GITHUB_DESCRIPTION = "GitHub · "

internal data class GitImportIdentity(val name: String, val slug: String, val githubRepository: String?) {
    val description: String get() = githubRepository?.let { GITHUB_DESCRIPTION + it } ?: "Imported Git repository"
}

internal fun importedGitHubRepository(description: String): String? =
    description.takeIf { it.startsWith(GITHUB_DESCRIPTION) }?.removePrefix(GITHUB_DESCRIPTION)
        ?.let(ExistingGitHubRepositoryTarget::parse)

internal fun gitImportIdentity(url: String, githubFullName: String?, usedSlugs: Set<String>): GitImportIdentity {
    val uri = URI(url)
    // Parse a repository identifier only, never retain the full URL, query, or credentials as a label.
    val path = uri.path.orEmpty().trimEnd('/')
    val inferredGitHub = if (uri.scheme.equals("https", true) && uri.userInfo == null &&
        (uri.host.equals("github.com", true) || uri.host.equals("www.github.com", true)))
        ExistingGitHubRepositoryTarget.parse(path.removePrefix("/")) else null
    val fromPicker = githubFullName?.let(ExistingGitHubRepositoryTarget::parse)
    val github = fromPicker?.takeIf { it.equals(inferredGitHub, true) } ?: inferredGitHub
    val fileName = path.substringAfterLast('/').let { if (it.endsWith(".git", true)) it.dropLast(4) else it }
        .filterNot { it.isISOControl() || Character.getType(it) == Character.FORMAT.toInt() }
        .trim().take(100).takeUnless { it in setOf("", ".", "..") }
    val name = github?.substringAfter('/') ?: fileName ?: "Git repository"
    val base = projectSlug(name)
    val slug = generateSequence(1) { it + 1 }.map { if (it == 1) base else "$base-$it" }.first { it !in usedSlugs }
    return GitImportIdentity(name, slug, github)
}
