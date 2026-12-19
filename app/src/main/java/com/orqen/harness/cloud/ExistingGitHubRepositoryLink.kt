package com.orqen.harness.cloud

import java.io.File
import java.nio.file.Files

/** Input is a repository identity, never an arbitrary remote URL or a credential. */
internal object ExistingGitHubRepositoryTarget {
    private val name = Regex("[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})/[A-Za-z0-9._-]{1,100}")
    private val github = Regex("https://(?:www\\.)?github\\.com/([A-Za-z0-9-]+/[A-Za-z0-9._-]+)/?", RegexOption.IGNORE_CASE)
    fun parse(raw: String): String? {
        val value = raw.trim()
        val path = github.matchEntire(value)?.groupValues?.get(1) ?: value
        val fullName = if (path.endsWith(".git", ignoreCase = true)) path.dropLast(4) else path
        return fullName.takeIf { name.matches(it) && it.substringAfter('/') !in setOf(".", "..") }
    }
}

internal class ExistingGitHubRepositoryLink(
    private val root: File,
    private val guestPath: String,
    private val git: GitRunner,
) {
    enum class Result { LINKED, CONFLICT, FAILED }

    /** Changes local Git metadata only. Never clones, stages, fetches, merges, pushes or edits source. */
    fun attach(fullName: String, branch: String): Result {
        if (ExistingGitHubRepositoryTarget.parse(fullName) != fullName ||
            branch.isBlank() || branch.startsWith('-') || !root.isDirectory ||
            Files.isSymbolicLink(root.toPath())) return Result.FAILED
        val gitDir = File(root, ".git")
        val gitConfig = File(gitDir, "config")
        if (Files.isSymbolicLink(gitDir.toPath()) || Files.isSymbolicLink(gitConfig.toPath()) ||
            (gitDir.exists() && (!gitDir.isDirectory || !gitConfig.isFile))) return Result.CONFLICT

        fun run(vararg args: String) = git.run(root, guestPath, args.toList(), emptyMap())
        if (!run("check-ref-format", "refs/heads/$branch").succeeded) return Result.FAILED
        if (!gitDir.isDirectory &&
            !run("init", "--template=", "-b", branch, ".").succeeded) return Result.FAILED

        val top = run("rev-parse", "--show-toplevel")
        if (!top.succeeded || top.output.trim().trimEnd('/') !in
            setOf(root.canonicalPath.trimEnd('/'), guestPath.trimEnd('/'))) return Result.CONFLICT

        val remotes = run("remote")
        if (!remotes.succeeded) return Result.FAILED
        val present = remotes.output.lineSequence().any { it.trim() == "origin" }
        val cloneUrl = "${GitHubRemote.htmlUrl(fullName)}.git"

        fun effectiveOriginMatches(): Boolean {
            val urls = listOf(
                run("remote", "get-url", "--all", "origin"),
                run("remote", "get-url", "--push", "--all", "origin"),
            )
            return urls.all { result ->
                val lines = result.output.lineSequence().map(String::trim).filter { it.isNotEmpty() }.toList()
                result.succeeded && lines.isNotEmpty() && lines.all {
                    (it.startsWith("https://github.com/", ignoreCase = true) ||
                        it.startsWith("git@github.com:", ignoreCase = true) ||
                        it.startsWith("ssh://git@github.com/", ignoreCase = true)) &&
                        GitHubRemote.fullName(it)?.equals(fullName, ignoreCase = true) == true
                }
            }
        }
        if (present) return if (effectiveOriginMatches()) Result.LINKED else Result.CONFLICT
        if (!run("remote", "add", "origin", cloneUrl).succeeded) return Result.FAILED
        // Global Git rewrite rules may target a different destination even after adding origin.
        // Undo only the exact local URL written here, never other origin values or refs.
        if (!effectiveOriginMatches()) {
            val local = run("config", "--local", "--no-includes", "--get-all", "remote.origin.url")
            if (local.succeeded && local.output.trim() == cloneUrl) {
                run("config", "--local", "--fixed-value", "--unset", "remote.origin.url", cloneUrl)
                run("config", "--local", "--fixed-value", "--unset", "remote.origin.fetch",
                    "+refs/heads/*:refs/remotes/origin/*")
            }
            return Result.CONFLICT
        }
        return Result.LINKED
    }
}
