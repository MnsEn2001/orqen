package com.orqen.harness.cloud

import com.orqen.harness.runtime.GitSyncLocks
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS

data class FilesPushDestination(val repository: String, val branch: String) {
    internal val httpsUrl: String get() = "https://github.com/$repository.git"
}

internal enum class FilesPushIssue { NOT_REPO, UNSAFE_CONFIG, NO_ORIGIN, NO_BRANCH, CHANGED, PRIVATE_FILES, FAILED }
internal class FilesPushException(val issue: FilesPushIssue) : IllegalStateException(issue.name)

private fun checkPush(allowed: Boolean, failure: FilesPushIssue) {
    if (!allowed) throw FilesPushException(failure)
}

internal fun cleanPushRepository(raw: String): String? = runCatching {
    val uri = URI(raw)
    if (!uri.scheme.equals("https", true) || !uri.host.equals("github.com", true) || uri.port != -1 ||
        uri.rawUserInfo != null || uri.rawFragment != null || uri.rawQuery != null ||
        !uri.rawPath.orEmpty().matches(Regex("/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/?"))) return@runCatching null
    val repo = GitHubRemote.fullName(raw) ?: return@runCatching null
    repo.takeUnless { it.substringBefore('/') in setOf(".", "..") }
}.getOrNull()

/** Do not let checkout-controlled Git configuration run helpers or redirect a confirmed push. */
internal fun allowedFilesPushConfig(key: String): Boolean {
    val lower = key.lowercase(java.util.Locale.ROOT)
    return lower in setOf(
        "core.repositoryformatversion", "core.filemode", "core.bare", "core.logallrefupdates",
        "core.ignorecase", "core.precomposeunicode", "core.symlinks", "core.autocrlf", "core.eol",
        "remote.origin.url", "remote.origin.fetch", "remote.origin.pushurl", "remote.origin.promisor",
        "remote.origin.partialclonefilter", "remote.origin.gh-resolved", "extensions.objectformat", "extensions.partialclone",
        "user.name", "user.email",
    ) || lower.startsWith("branch.") &&
        lower.substringAfterLast('.') in setOf("remote", "merge", "rebase")
}

internal fun isPrivateFilesPushPath(path: String): Boolean {
    val items = path.lowercase(java.util.Locale.ROOT).split('/')
    return items.any { it in setOf(".ssh", ".aws", ".kube", ".netrc", ".npmrc", ".pypirc", "auth.json",
        "token.json", "tokens.json", "id_rsa", "id_ed25519") } ||
        items.size >= 3 && items[0] == "attachments" &&
            items[1].matches(Regex("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}"))
}

internal class ScopedFilesPush(
    private val root: File,
    private val guestPath: String,
    private val git: GitRunner,
    private val workspaceStillBound: () -> Boolean,
) {
    suspend fun preview(): FilesPushDestination = GitSyncLocks.global.withLock(root) { readDestination() }

    suspend fun commitAndPush(expected: FilesPushDestination, message: String): Pair<String, Boolean> =
        GitSyncLocks.global.withLock(root) {
            checkPush(readDestination() == expected, FilesPushIssue.CHANGED)
            // Reuse the app's staging exclusions and non-force publisher. Bind the push
            // itself to a verified, explicit URL, not an unreviewed pushurl or remote alias.
            val exact = GitRunner { directory, guest, args, environment ->
                checkPush(directory == root && guest == guestPath && workspaceStillBound(), FilesPushIssue.CHANGED)
                val command = if (args.firstOrNull() == "push") {
                    checkPush(readDestination() == expected, FilesPushIssue.CHANGED)
                    listOf("push", "--porcelain", "--recurse-submodules=no", expected.httpsUrl,
                        "HEAD:refs/heads/${expected.branch}")
                } else args
                if (args.firstOrNull() == "commit" || args.getOrNull(4) == "commit") {
                    val staged = run(listOf("diff", "--cached", "--name-only", "-z"), FilesPushIssue.FAILED)
                    checkPush(staged.split('\u0000').none(::isPrivateFilesPushPath), FilesPushIssue.PRIVATE_FILES)
                }
                git.run(root, guestPath, command, environment)
            }
            try {
                ProjectPublisher(root, guestPath, exact).publish(message, expected.branch)
            } catch (error: FilesPushException) {
                throw error
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (_: Exception) {
                // Don't put raw Git output (including possible private URLs) in the workspace UI.
                throw FilesPushException(FilesPushIssue.FAILED)
            }
        }

    private fun readDestination(): FilesPushDestination {
        checkPush(workspaceStillBound(), FilesPushIssue.CHANGED)
        val metadata = root.toPath().resolve(".git")
        checkPush(Files.isDirectory(metadata, NOFOLLOW_LINKS), FilesPushIssue.NOT_REPO)
        checkPush(Files.isRegularFile(metadata.resolve("config"), NOFOLLOW_LINKS), FilesPushIssue.UNSAFE_CONFIG)
        checkPush(!Files.exists(metadata.resolve("commondir"), NOFOLLOW_LINKS) &&
            !Files.exists(metadata.resolve("objects/info/alternates"), NOFOLLOW_LINKS) &&
            !Files.exists(metadata.resolve("objects/info/http-alternates"), NOFOLLOW_LINKS), FilesPushIssue.UNSAFE_CONFIG)
        checkPush(Files.walk(metadata).use { files ->
            var visited = 0
            files.noneMatch { ++visited > 80_000 || Files.isSymbolicLink(it) }
        }, FilesPushIssue.UNSAFE_CONFIG)
        val keys = run(listOf("config", "--file", "${guestPath}/.git/config", "--no-includes", "--name-only", "--list", "-z"),
            FilesPushIssue.UNSAFE_CONFIG).split('\u0000').filter(String::isNotBlank)
        checkPush(keys.isNotEmpty() && keys.all(::allowedFilesPushConfig), FilesPushIssue.UNSAFE_CONFIG)
        val fetch = singleRepository(run(listOf("remote", "get-url", "--all", "origin"), FilesPushIssue.NO_ORIGIN))
        val push = singleRepository(run(listOf("remote", "get-url", "--push", "--all", "origin"), FilesPushIssue.NO_ORIGIN))
        checkPush(fetch.equals(push, true), FilesPushIssue.NO_ORIGIN)
        val branch = run(listOf("symbolic-ref", "--quiet", "--short", "HEAD"), FilesPushIssue.NO_BRANCH).trim()
        checkPush(branch.isNotEmpty() && branch.length <= 240 && !branch.startsWith("-") &&
            branch.none { it.isISOControl() }, FilesPushIssue.NO_BRANCH)
        run(listOf("check-ref-format", "refs/heads/$branch"), FilesPushIssue.NO_BRANCH)
        return FilesPushDestination(fetch, branch)
    }

    private fun singleRepository(output: String): String {
        val line = output.trim().lines().singleOrNull()
        return line?.let(::cleanPushRepository) ?: throw FilesPushException(FilesPushIssue.NO_ORIGIN)
    }

    private fun run(args: List<String>, issue: FilesPushIssue): String {
        val result = git.run(root, guestPath, args, emptyMap())
        checkPush(result.succeeded, issue)
        return result.output
    }
}
