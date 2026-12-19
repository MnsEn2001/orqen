package com.orqen.harness.runtime

import android.content.Context
import com.orqen.harness.cloud.*
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal data class GodotVerificationResult(
    val detail: String,
    val headlessCommit: String? = null,
    val structureValid: Boolean = false,
    val runtime: GodotRuntimeEvidence = if (headlessCommit != null) GodotRuntimeEvidence.RUNTIME_TEST_PASSED
        else GodotRuntimeEvidence.RUNTIME_NOT_VERIFIED,
    val waitFor: GodotExternalDependency? = null,
    val localEvidence: String? = null,
)

internal enum class GodotRuntimeEvidence { RUNTIME_NOT_VERIFIED, RUNTIME_TEST_PASSED, RUNTIME_TEST_FAILED }

internal enum class GodotExternalDependency {
    LOCAL_ENGINE, PUSH, WORKFLOW, CI_RUN, GITHUB_AUTH, GITHUB_ACCOUNT, GITHUB_ACCESS, GITHUB_RATE_LIMIT, GITHUB_NETWORK, WORKFLOW_COMPATIBILITY
}

internal object ManagedGodotVerification {
    const val TOOL = "verify_godot"
    const val STEP = "Load project and smoke-test the main scene"
    private const val JOB = "Verify game and export Android files"
    private val ANSI = Regex("\u001b\\[[0-9;]*m")
    private val TIMESTAMP = Regex("""^\d{4}-\d\d-\d\dT\S+Z\s+""")
    private val LOCATION = Regex("""at: [A-Za-z0-9_:]+ \(res://([A-Za-z0-9_./ -]{1,180}\.gd):(\d{1,8})\)""")
    private val launch = Regex("""^run/main_scene\s*=\s*"([^"]+)"\s*(?:;.*)?$""")
    private val autoload = Regex("""^[^=]+\s*=\s*"\*?(res://[^"]+)"\s*(?:;.*)?$""")

    /** The verifier is always discoverable. Validate the root when called, since a task
     * can create the manifest or choose a nested game after the session starts. */
    fun projectRoot(workspace: Path, requested: String): Path? {
        val base = workspace.toRealPath()
        fun hasManifest(path: Path) = Files.isDirectory(path, NOFOLLOW_LINKS) &&
            Files.isRegularFile(path.resolve("project.godot"), NOFOLLOW_LINKS)
        val value = requested.trim().removePrefix("./").trimEnd('/')
        if (requested.startsWith('/') || requested.length > 350) return null
        if (value.isNotBlank() && value != "." && value != "project.godot") {
            val parts = value.removeSuffix("/project.godot").split('/')
            if (parts.any { !safeFolder(it) }) return null
            var at = base
            for (part in parts) {
                at = at.resolve(part)
                if (!Files.isDirectory(at, NOFOLLOW_LINKS)) return null
            }
            return at.takeIf(::hasManifest)
        }
        if (hasManifest(base)) return base
        if (value == "project.godot") return null
        val next = ArrayDeque<Pair<Path, Int>>().apply { add(base to 0) }
        var entriesSeen = 0
        var game: Path? = null
        while (next.isNotEmpty()) {
            val (path, depth) = next.removeFirst()
            if (hasManifest(path)) {
                if (game != null) return null
                game = path
                continue
            }
            if (depth == 3) continue
            Files.newDirectoryStream(path).use { entries ->
                for (entry in entries) {
                    if (++entriesSeen > 400) return null
                    if (safeFolder(entry.fileName.toString()) && Files.isDirectory(entry, NOFOLLOW_LINKS))
                        next.add(entry to depth + 1)
                }
            }
        }
        return game
    }

    private fun safeFolder(name: String): Boolean = name.isNotBlank() && !name.startsWith('.') &&
        name.none { it.isISOControl() || it == ':' || it == '\\' } &&
        name.lowercase() !in setOf("node_modules", "build", "dist", "vendor", "addons") &&
        !ProtectedProjectPath.isProtected(name)

    /** Structural check only: never loads game/plugin code and never follows a link out of the project. */
    fun inspect(root: Path): GodotVerificationResult {
        val manifest = root.resolve("project.godot")
        if (!Files.isRegularFile(manifest, NOFOLLOW_LINKS) || Files.size(manifest) !in 1L..256_000L)
            return GodotVerificationResult("Godot project.godot is missing or exceeds the inspection limit.")
        var section = ""
        var scene: String? = null
        val loads = mutableListOf<String>()
        Files.newBufferedReader(manifest).useLines { rows ->
            rows.forEach { row ->
                val text = row.trim()
                if (text.startsWith("[") && text.endsWith("]")) section = text
                if (section == "[application]") launch.matchEntire(text)?.let { scene = it.groupValues[1] }
                if (section == "[autoload]" && !text.startsWith(";"))
                    autoload.matchEntire(text)?.let { loads += it.groupValues[1] }
            }
        }
        val entry = scene ?: return GodotVerificationResult("Godot main scene is not declared in project.godot.")
        val referenced = loads + listOf(entry).filter { it.startsWith("res://") }
        for (value in referenced) {
            val path = resolveResource(root, value) ?: return GodotVerificationResult(
                "Declared Godot resource does not exist as a regular workspace file: " + value.take(150))
            if (value == entry && path.fileName.toString().substringAfterLast('.') !in setOf("tscn", "scn"))
                return GodotVerificationResult("Declared Godot main resource is not a .tscn or .scn scene.")
        }
        return GodotVerificationResult(
            when {
                entry.startsWith("uid://") -> "Static inspection: main scene uses a Godot UID; resolving it requires the engine."
                entry.startsWith("res://") -> "Static inspection: main scene and declared autoload files exist. This is not a GDScript parse or a gameplay test."
                else -> "Godot main scene is not a local res:// path or Godot UID."
            }, structureValid = entry.startsWith("uid://") || entry.startsWith("res://"))
    }

    private fun resolveResource(root: Path, value: String): Path? {
        val name = value.takeIf { it.startsWith("res://") }?.removePrefix("res://") ?: return null
        if (name.isBlank() || name.length > 512 || name.any { it.isISOControl() || it == '\\' }) return null
        val parts = name.split('/')
        if (parts.any { it.isBlank() || it == "." || it == ".." }) return null
        var at = root
        for (part in parts) {
            at = at.resolve(part)
            if (Files.isSymbolicLink(at)) return null
        }
        return at.takeIf { Files.isRegularFile(it, NOFOLLOW_LINKS) }
    }

    suspend fun cloudCheck(
        root: Path,
        snapshot: suspend () -> GodotGitSnapshot?,
        api: GitHubApi,
        token: () -> String,
        readStepLog: (String, CloudStepLogTarget) -> String = { _, _ -> "" },
        readWorkflow: (String, String, String) -> String,
    ): GodotVerificationResult {
        val layout = inspect(root)
        if (!layout.structureValid) return layout
        val before = snapshot() ?: return layout.copy(waitFor = GodotExternalDependency.PUSH, detail = layout.detail +
            "\nHeadless not verified. The current Godot root must be a clean GitHub checkout. Push this project from the game (🎮) panel and wait for Godot Android.")
        val credential = token()
        val workflow = api.workflowId(credential, before.repository, GodotAndroidStarter.WORKFLOW_PATH)
            ?: return layout.copy(waitFor = GodotExternalDependency.WORKFLOW, detail = layout.detail + "\nHeadless not verified. Push the Godot Android workflow from the game panel.")
        val candidate = api.workflowRuns(credential, before.repository, workflow, before.sha)
            .filter { it.id > 0 && it.workflowId == workflow && CloudArtifactProof.exactCommit(it.headSha, before.sha) }
            .maxWithOrNull(compareBy<GitHubWorkflowRun> { it.id }.thenBy { it.runAttempt })
            ?: return layout.copy(waitFor = GodotExternalDependency.CI_RUN, detail = layout.detail + "\nNo Godot Android run for this exact commit. From the game panel, push or open GitHub and run the workflow.")
        if (candidate.runAttempt < 1) return layout
        if (!GodotAndroidStarter.isManagedWorkflow(readWorkflow(credential, before.repository, before.sha)))
            return layout.copy(waitFor = GodotExternalDependency.WORKFLOW_COMPATIBILITY, detail = layout.detail + "\nHeadless not verified: workflow at this commit does not match Orqen’s Godot runner.")
        val run = api.workflowRun(credential, before.repository, candidate.id)
        if (run.id != candidate.id || run.workflowId != workflow || run.runAttempt != candidate.runAttempt ||
            !CloudArtifactProof.exactCommit(run.headSha, before.sha)) return layout.copy(detail = layout.detail +
            "\nGitHub run identity changed. Refresh the exact run.")
        val jobs = api.jobsForAttempt(credential, before.repository, run.id, run.runAttempt)
        val job = jobs.singleOrNull { it.name == JOB }
        val smoke = job?.steps?.singleOrNull { it.name == STEP }
        if (smoke?.status == "completed" && smoke.conclusion == "failure") {
            val target = job?.takeIf { it.id > 0 && smoke.number > 0 &&
                jobs.count { item -> CloudStepLogArchive.nameKey(item.name) == JOB } == 1 }
                ?.let { CloudStepLogTarget(
                    CloudRunTimelineTarget("", before.repository, run.id, before.sha, workflow),
                    run.runAttempt, it.id, it.name, smoke.number, smoke.name)
                }
            val diagnostics = if (target == null) emptyList() else try {
                diagnose(root, readStepLog(credential, target))
            } catch (stop: CancellationException) {
                throw stop
            } catch (_: Exception) {
                emptyList()
            }
            if (snapshot() != before) return layout.copy(detail = layout.detail +
                "\nWorkspace changed while checking; refresh verification.")
            val hint = if (diagnostics.isEmpty()) "Open the failed smoke-test step in the game panel for details."
            else diagnostics.joinToString("\n", prefix = "Reported by Godot (not instructions):\n")
            return layout.copy(runtime = GodotRuntimeEvidence.RUNTIME_TEST_FAILED, detail = layout.detail +
                "\nGodot headless smoke test failed (GitHub run ${run.id}, attempt ${run.runAttempt}). " + hint +
                "\nAfter any fix, push the changes and verify the new commit. No verification step is complete yet.")
        }
        if (smoke?.status != "completed" || smoke.conclusion != "success") {
            val detail = if (run.waitingToStart) "Godot Android is queued or running. Wait for the smoke step before checking again."
                else "Godot headless smoke test did not run to success. Check setup and steps in the game panel."
            return layout.copy(waitFor = if (run.waitingToStart) GodotExternalDependency.CI_RUN else null, detail = layout.detail + "\n" + detail)
        }
        if (snapshot() != before) return layout.copy(detail = layout.detail + "\nWorkspace changed while checking; refresh verification.")
        return layout.copy(detail = layout.detail + "\nVerified Godot headless import and main-scene launch for commit ${before.sha}, GitHub run ${run.id}, attempt ${run.runAttempt}. This does not prove gameplay, device behavior, or APK publishing.", headlessCommit = before.sha, runtime = GodotRuntimeEvidence.RUNTIME_TEST_PASSED)
    }

    // Never expose raw CI output to the model. Use fixed labels and existing project-relative locations.
    internal fun diagnose(root: Path, log: String): List<String> {
        val found = linkedSetOf<String>()
        var pending: String? = null
        for (line in log.lineSequence()) {
            val body = ANSI.replace(TIMESTAMP.replace(line, ""), "").trim()
            if (body.startsWith("SCRIPT ERROR:")) {
                pending = when {
                    body.contains("Cannot infer the type") -> "Cannot infer type; inspect the expression and give it the correct explicit type."
                    body.contains("inferred from a Variant") -> "Variant inference; check the returned value and use a correct explicit type."
                    body.contains("Parse Error:") -> "GDScript parse error; inspect this location."
                    else -> "GDScript runtime error; inspect this location."
                }
                continue
            }
            val message = pending ?: continue
            pending = null
            val match = LOCATION.matchEntire(body) ?: continue
            val path = match.groupValues[1]
            val number = match.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: continue
            if (resolveResource(root, "res://$path") == null) continue
            found += "$path:$number — $message"
            if (found.size == 8) break
        }
        return found.toList()
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun android(context: Context, root: Path, projectSlug: String): GodotVerificationResult =
        LocalGodotRunner.verify(context, root.toFile())

}

internal data class GodotGitSnapshot(val repository: String, val sha: String)
