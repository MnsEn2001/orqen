package com.orqen.harness.cloud

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class GitCommandResult(val exitCode: Int, val output: String) {
    val succeeded: Boolean get() = exitCode == 0
}

/** Runs git inside the project workspace (PRoot in production, a fake in tests). */
fun interface GitRunner {
    fun run(root: File, guestPath: String, arguments: List<String>, environment: Map<String, String>): GitCommandResult
}

class ProcessGitRunner(
    private val execute: (root: File, guestPath: String, arguments: List<String>, environment: Map<String, String>) -> GitCommandResult,
) : GitRunner {
    override fun run(root: File, guestPath: String, arguments: List<String>, environment: Map<String, String>): GitCommandResult =
        execute(root, guestPath, arguments, environment)
}

/**
 * Publishes a completed project to its GitHub repository.
 *
 * Safety guarantees:
 * * never forces a push;
 * * never overwrites a different `origin` remote;
 * * excludes generated APKs, build outputs, keystores and local credentials;
 * * creates no commit when nothing changed;
 * * serialises all git operations for one workspace behind a mutex.
 */
class WorkflowWritePermissionException : IllegalStateException(
    "GitHub refused to accept the build workflow because the connected account may not edit files under " +
        ".github/workflows. Reconnect GitHub and grant workflow permission (fine-grained: Contents and Workflows, Read and write).",
)

class ProjectPublisher(
    private val root: File,
    private val guestPath: String,
    private val git: GitRunner,
    private val authorName: String = "Orqen",
    private val authorEmail: String = "orqen@users.noreply.github.com",
) {
    private val mutex = Mutex()

    suspend fun prepareRepository(originUrl: String, defaultBranch: String, workflow: String? = null): Unit = mutex.withLock {
        initIfNeeded(defaultBranch)
        ensureGitignore()
        configureOrigin(originUrl)
        if (workflow != null) writeWorkflow(workflow)
    }

    /** Returns the pushed commit SHA, or the current HEAD when nothing changed. */
    suspend fun publish(commitMessage: String, defaultBranch: String, initialPushOnly: Boolean = false): Pair<String, Boolean> = mutex.withLock {
        val godot = GodotBuildMonitor.isAvailable(root)
        val privateImports = gitForce("ls-files", "-z", "--", ".orqen/imports/")
        check(privateImports.succeeded && privateImports.output.isBlank()) {
            "The original import archive is already tracked or the Git index could not be checked. No push was made."
        }
        if (!godot && File(root, ".ai/chat-attachments").exists()) {
            val trackedAttachments = gitForce("ls-files", "-z", "--", ".ai/chat-attachments/")
            check(trackedAttachments.succeeded && trackedAttachments.output.isBlank()) {
                "Private chat attachments are already tracked or the Git index could not be checked. No push was made."
            }
        }
        if (godot) {
            val trackedPrivate = gitForce("ls-files", "-z", "--", ".ai/", ".godot/", "export_credentials.cfg")
            check(trackedPrivate.succeeded && trackedPrivate.output.isBlank()) {
                "Private Godot files are already tracked or the Git index could not be checked. No push was made."
            }
        }
        ensureGitignore(godot)
        stageAll(godot)
        val staged = stagedPaths()
        val hasChanges = staged.isNotEmpty()
        if (hasChanges || initialPushOnly) {
            // Godot already ships its APK workflow. Suppressing the initial push skips the very first build.
            val args = if (initialPushOnly) arrayOf("commit", "--allow-empty", "-m",
                if (godot) commitMessage else "$commitMessage [skip ci]")
                else arrayOf("commit", "-m", commitMessage)
            val commit = gitWithIdentity(*args)
            check(commit.succeeded) { "Git could not commit the project: ${lastLine(commit.output)}" }
        }
        val branch = defaultBranch.ifBlank { ProjectRepository.DEFAULT_BRANCH }
        // Publish the workspace commit as-is. A non-fast-forward rejection must not
        // pull, rebase or replace local files, and must never overwrite the remote.
        val push = gitForce("push", "--porcelain", "origin", "HEAD:refs/heads/$branch")
        if (!push.succeeded && isWorkflowPermissionRejection(push.output)) throw WorkflowWritePermissionException()
        check(push.succeeded) { describePushFailure(push.output, branch) }
        val sha = headSha() ?: error("Git could not resolve the pushed commit")
        // After an auth rejection the commit already exists locally. A successful push
        // can advance the remote even when no new commit was made on this retry.
        val update = push.output.lineSequence().firstOrNull {
            it.length > 2 && it[1] == '\t' && it[0] in " =*+"
        }
        sha to (update?.let { it[0] != '=' } ?: (hasChanges || initialPushOnly))
    }

    /** Explains a rejected push in terms the user can act on. */
    private fun describePushFailure(output: String, branch: String): String {
        val lower = output.lowercase()
        return when {
            "protected branch" in lower ->
                "The branch $branch is protected and does not allow this push. Allow pushes from the " +
                    "connected account or build from a branch that accepts them."
            "non-fast-forward" in lower || "fetch first" in lower ->
                "GitHub branch $branch has different commits. Your local work is saved and was not merged, " +
                    "replaced, or pushed. Reconcile the branches explicitly before building again."
            else -> "Git could not push to $branch: ${lastLine(output)}"
        }
    }

    suspend fun currentHead(): String? = mutex.withLock { headSha() }

    suspend fun remoteUrl(): String? = mutex.withLock {
        val result = gitForce("remote", "get-url", "origin")
        if (result.succeeded) result.output.trim().lineSequence().firstOrNull() else null
    }

    internal suspend fun checkedAndroidBuildRoot(
        repository: ProjectRepository, stillBound: () -> Boolean,
    ): String {
        val destination = ScopedFilesPush(root, guestPath, git, stillBound).preview()
        check(destination.branch == repository.defaultBranch &&
            destination.repository.equals(repository.fullName, true)) {
            "The linked repository or default branch does not match this workspace."
        }
        check(stillBound()) { "The project changed before the Android build." }
        return currentHead() ?: error("Could not verify the workspace commit.")
    }

    internal suspend fun publishScopedAndroid(
        message: String, repository: ProjectRepository, stillBound: () -> Boolean,
    ): Pair<String, Boolean> {
        val publisher = ScopedFilesPush(root, guestPath, git, stillBound)
        val target = publisher.preview()
        check(target.branch == repository.defaultBranch && target.repository.equals(repository.fullName, true)) {
            "The linked repository or default branch changed before publishing."
        }
        return publisher.commitAndPush(target, message)
    }

    internal suspend fun checkPendingAndroidHistory(remoteHead: String) = mutex.withLock {
        check(CloudArtifactProof.exactCommit(remoteHead, remoteHead)) { "Invalid remote build commit." }
        val paths = gitForce("log", "--format=", "--name-only", "--no-renames", "-z", "$remoteHead..HEAD", "--")
        check(paths.succeeded && paths.output.split('\u0000').map { it.trimStart('\n') }
            .none { isForbidden(it) || isPrivateFilesPushPath(it) }) {
            "Local commit history could not be verified, or may contain protected files. No rebuild push was made."
        }
    }

    internal suspend fun safeAndroidRepairChanges(): Boolean = mutex.withLock {
        val status = gitForce("status", "--porcelain=v1", "-z", "--no-renames", "--untracked-files=all", "--ignore-submodules=none")
        if (!status.succeeded) return@withLock false
        val entries = status.output.split('\u0000').filter(String::isNotBlank)
        entries.isNotEmpty() && entries.all { item ->
            item.length > 3 && item[2] == ' ' && AndroidRebuildEvidence.repairMayPublish(item.substring(3))
        }
    }

    internal suspend fun checkedAndroidBuildChanges(): Boolean = mutex.withLock {
        val status = gitForce("status", "--porcelain=v1", "-z", "--no-renames", "--untracked-files=all", "--ignore-submodules=none")
        check(status.succeeded) { "Could not verify workspace changes." }
        status.output.split('\u0000').filter(String::isNotBlank).any {
            it.length <= 3 || it[2] != ' ' || !isForbidden(it.substring(3))
        }
    }

    suspend fun hasUncommittedChanges(): Boolean = mutex.withLock {
        if (!File(root, ".git").exists()) return@withLock false
        val status = gitForce("status", "--porcelain=v1", "--untracked-files=normal", "--ignore-submodules=all")
        status.succeeded && status.output.lineSequence().any { it.isNotBlank() }
    }

    private fun initIfNeeded(defaultBranch: String) {
        if (File(root, ".git").exists()) return
        // -b sets the primary branch in one step; older git builds ignore it.
        val init = gitForce("init", "-b", defaultBranch)
        if (!init.succeeded) {
            val fallback = gitForce("init")
            check(fallback.succeeded) { "Git could not initialise the repository: ${lastLine(fallback.output)}" }
            runCatching { gitForce("symbolic-ref", "HEAD", "refs/heads/$defaultBranch") }
        }
    }

    private fun ensureGitignore(godot: Boolean = GodotBuildMonitor.isAvailable(root)) {
        val file = File(root, ".gitignore")
        check(!Files.isSymbolicLink(file.toPath())) { "Cannot modify a symbolic-link .gitignore." }
        val required = listOf(
            "# Orqen cloud build exclusions",
            ".orqen/artifacts/",
            ".orqen/imports/",
            "apk/",
            "*.apk",
            "*.apk.sha256",
            "*.aab",
            "build/",
            ".gradle/",
            ".idea/",
            "local.properties",
            ".signing/",
            "*.jks",
            "*.bks",
            "*.keystore",
            "*.p12",
            "*.pfx",
            "*.pk8",
            "*.pem",
            "*.key",
            ".env",
            ".env.*",
        ) + if (godot) listOf("/.ai/", "/.godot/", "/export_credentials.cfg")
            else if (File(root, ".ai/chat-attachments").exists()) listOf("/.ai/chat-attachments/") else emptyList()
        val existing = runCatching { file.readText() }.getOrDefault("")
        val present = existing.lineSequence().map(String::trim).toSet()
        val missing = required.filter { entry -> entry !in present }
        if (missing.isEmpty()) return
        val prefix = if (existing.isBlank()) "" else if (existing.endsWith("\n")) "" else "\n"
        file.appendText(prefix + missing.joinToString("\n") + "\n")
    }

    private fun configureOrigin(originUrl: String) {
        val existing = gitForce("remote", "get-url", "origin")
        if (existing.succeeded) {
            val current = existing.output.trim()
            check(current == originUrl || GitHubRemote.fullName(current)?.equals(GitHubRemote.fullName(originUrl), ignoreCase = true) == true) {
                "This project is already linked to a different GitHub repository ($current). " +
                    "Orqen will not retarget it automatically."
            }
            return
        }
        val add = gitForce("remote", "add", "origin", originUrl)
        check(add.succeeded) { "Git could not configure the origin remote: ${lastLine(add.output)}" }
    }

    private fun writeWorkflow(workflow: String) {
        // Reuse any existing Android APK auto-build workflow in .github/workflows/
        // so Orqen NEVER creates a second duplicate workflow alongside the repo's own CI.
        val existingAuto = WorkflowTriggerInspector.findExistingAutoBuildWorkflow(root)
        val workflowPath = when {
            existingAuto == null -> AndroidWorkflowTemplate.FIRST_WORKFLOW_PATH
            existingAuto.workflowPath == AndroidWorkflowTemplate.WORKFLOW_PATH ||
                existingAuto.workflowPath == AndroidWorkflowTemplate.FIRST_WORKFLOW_PATH -> existingAuto.workflowPath
            existingAuto.hasPushTrigger || existingAuto.hasManualDispatch -> {
                val existingFile = File(root, existingAuto.workflowPath)
                val existingContent = runCatching { existingFile.readText() }.getOrNull() ?: return
                if (existingFile.name !in setOf("gradle-build.yaml", "android-build.yaml") ||
                    !isOrqenManagedWorkflow(existingContent)) return
                existingAuto.workflowPath
            }
            else -> error("The existing Android workflow cannot start on push or workflow_dispatch.")
        }
        val file = File(root, workflowPath)
        val workflowRoot = root.canonicalFile
        // Do not follow repo-controlled symlinks when writing privileged CI configuration.
        check(listOf(file, file.parentFile, file.parentFile?.parentFile).none {
            it != null && java.nio.file.Files.isSymbolicLink(it.toPath())
        } && file.canonicalFile.toPath().startsWith(workflowRoot.toPath())) {
            "Cannot prepare a workflow outside the current project or through a symbolic link."
        }
        val current = if (file.exists()) file.readText() else null
        if (current == workflow) return
        file.parentFile?.mkdirs()
        // A repository may already run its own Android pipeline. Replacing it would
        // silently break releases Orqen knows nothing about, so keep it — as long as
        // it can actually start a build — and let the build engine drive it.
        if (current != null && !isOrqenManagedWorkflow(current) && isRunnableWorkflow(current)) {
            return
        }
        if (current != null && !isOrqenManagedWorkflow(current)) {
            throw IllegalStateException(
                "This repository already has its own $workflowPath that " +
                    "Orqen cannot start: it has no push or workflow_dispatch trigger. Rename that " +
                    "workflow, or remove it so Orqen can install its own.",
            )
        }
        val replacement = if (current != null && isOrqenManagedWorkflow(current) &&
            AndroidWorkflowTemplate.SIGNING_MARKER in workflow
        ) preserveManagedTriggers(current, workflow) else workflow
        if (current != replacement) {
            val staged = File.createTempFile(".orqen-workflow-", ".tmp", file.parentFile)
            try {
                staged.writeText(replacement)
                java.nio.file.Files.move(
                    staged.toPath(), file.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            } finally {
                staged.delete()
            }
        }
    }

    /**
     * Upgrades managed signing without widening when CI can be started: keep an existing
     * push-only workflow push-only, including its branches and path filters. If the old
     * trigger cannot be isolated reliably, require a manual migration instead of guessing.
     */
    private fun preserveManagedTriggers(existing: String, rendered: String): String {
        val previous = topLevelTriggerRange(existing) ?: throw IllegalStateException(
            "Cannot safely migrate this managed workflow's triggers. Keep its existing on: block and update signing manually."
        )
        val next = topLevelTriggerRange(rendered) ?: error("Generated workflow triggers were unavailable")
        val block = existing.substring(previous).trimEnd() + "\n\n"
        return rendered.replaceRange(next, block)
    }

    private fun topLevelTriggerRange(source: String): IntRange? {
        val trigger = Regex("(?m)^on:[^\\r\\n]*(?:\\r?\\n|\\z)").findAll(source).toList().singleOrNull()
            ?: return null
        val next = Regex("(?m)^[A-Za-z_][A-Za-z0-9_-]*[ \t]*:").find(source, trigger.range.last + 1)
        return trigger.range.first until (next?.range?.first ?: source.length)
    }

    /** True when an existing workflow can be triggered by a push or manually. */
    private fun isRunnableWorkflow(workflow: String): Boolean {
        val trigger = WorkflowTriggerInspector.parseYaml(AndroidWorkflowTemplate.WORKFLOW_PATH, workflow)
        return trigger.hasPushTrigger || trigger.hasManualDispatch
    }

    private fun stageAll(godot: Boolean) {
        val add = gitForce("add", "-A", "--", ".")
        check(add.succeeded) { "Git could not stage the project: ${lastLine(add.output)}" }
        // Defence in depth: never publish build outputs or credentials even when a
        // project's own .gitignore misses them.
        stagedPaths().filter { isForbidden(it) || godot && isPrivateGodotPath(it) }.forEach { path ->
            check(gitForce("reset", "-q", "--", path).succeeded) { "Git could not unstage an excluded file." }
        }
    }

    /** Parses `git diff --cached --name-only -z`; NUL records only. */
    private fun stagedPaths(): List<String> {
        val result = gitForce("diff", "--cached", "--name-only", "-z")
        check(result.succeeded) { "Git could not inspect staged files." }
        return result.output.split('\u0000').filter(String::isNotBlank)
    }

    private fun isPrivateGodotPath(path: String): Boolean =
        path == "export_credentials.cfg" || path.startsWith(".ai/") || path.startsWith(".godot/")

    private fun isForbidden(path: String): Boolean {
        val normalized = path.lowercase()
        if (normalized.startsWith(".ai/chat-attachments/")) return true
        val segments = normalized.split('/')
        if (segments.firstOrNull() == ".orqen" && segments.getOrNull(1) in setOf("artifacts", "imports")) return true
        if (".signing" in segments || "build" in segments || ".gradle" in segments || ".idea" in segments) return true
        if (normalized.endsWith(".apk") || normalized.endsWith(".apk.sha256") || normalized.endsWith(".aab")) return true
        if (listOf(".jks", ".keystore", ".p12", ".pfx", ".pk8", ".bks").any(normalized::endsWith)) return true
        if (normalized.endsWith(".pem") || normalized.endsWith(".key")) return true
        if (segments.lastOrNull() == "local.properties") return true
        return segments.lastOrNull()?.startsWith(".env") == true
    }

    private fun headSha(): String? {
        val result = gitForce("rev-parse", "HEAD")
        return if (result.succeeded) result.output.trim().lineSequence().firstOrNull()?.takeIf(String::isNotBlank) else null
    }

    private fun gitForce(vararg arguments: String): GitCommandResult = git.run(
        root,
        guestPath,
        arguments.toList(),
        mapOf(
            "GIT_TERMINAL_PROMPT" to "0",
            "GIT_ASKPASS" to "/bin/true",
        ),
    )

    private fun gitWithIdentity(vararg arguments: String): GitCommandResult = git.run(
        root,
        guestPath,
        listOf(
            "-c", "user.name=$authorName",
            "-c", "user.email=$authorEmail",
        ) + arguments.toList(),
        mapOf("GIT_TERMINAL_PROMPT" to "0"),
    )

    private fun lastLine(output: String): String =
        output.lineSequence().map(String::trim).lastOrNull(String::isNotBlank).orEmpty()

    companion object {
        fun isWorkflowPermissionRejection(output: String): Boolean {
            val lower = output.lowercase()
            return "workflow" in lower && listOf("refusing to allow", "refused to accept the build workflow", "workflow scope", "workflows permission",
                "workflows: read and write", "without `workflow`").any(lower::contains)
        }

        /** Marker every workflow Orqen renders carries; see [AndroidWorkflowTemplate.render]. */
        const val WORKFLOW_MARKER = "Generated by Orqen"

        internal fun isOrqenManagedWorkflow(workflow: String): Boolean {
            val marker = workflow.lineSequence().take(12).any {
                it.trimStart().startsWith("# $WORKFLOW_MARKER", ignoreCase = true)
            }
            return marker && (
                AndroidWorkflowTemplate.SIGNING_MARKER in workflow ||
                    "Restore per-project debug signing key" in workflow ||
                    "Install the pinned debug signing key" in workflow
                )
        }
    }
}
