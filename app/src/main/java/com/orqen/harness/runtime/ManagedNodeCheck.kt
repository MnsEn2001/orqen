package com.orqen.harness.runtime

import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONObject

/** Fixed local checks. The provider does not supply a shell command, flags, environment, or URL. */
internal object ManagedNodeCheck {
    const val TOOL = "run_project_check"
    private const val TSC = "typescript/bin/tsc"
    private const val VITEST = "vitest/vitest.mjs"
    private const val NODE = "/usr/local/bin/node"
    private val safeSegment = Regex("[A-Za-z0-9_@][A-Za-z0-9_.@-]{0,99}")
    private val testFile = Regex(".+[.](test|spec)[.](cjs|mjs|js|jsx|cts|mts|ts|tsx)")
    private val externalSuite = Regex("(?i)(^|[/_.-])(integration|e2e|end-to-end|production|prod|deploy|migration[s]?)([/_.-]|$)")
    private val testCounts = Regex("""^\s*(Tests|Test Files)\s+((?:[0-9]{1,7} (?:passed|failed|skipped|todo)(?: [+] )?){1,4})(?: \([0-9]{1,7}\))?\s*$""")
    private val tsCode = Regex("""\berror (TS[0-9]{3,6}):""")
    private val tsLocation = Regex("""^([A-Za-z0-9_@][A-Za-z0-9_@./-]{0,200})\(([0-9]{1,6}),([0-9]{1,5})\): error (TS[0-9]{3,6}):""")
    private val runnerEnvironment = mapOf(
        "CI" to "true", "NO_COLOR" to "1", "FORCE_COLOR" to "0",
        "NODE_ENV" to "test", "NODE_OPTIONS" to "--max-old-space-size=1024", "HOME" to "/orqen-check-home",
        "XDG_CONFIG_HOME" to "/orqen-check-home/config", "XDG_CACHE_HOME" to "/orqen-check-home/cache",
        "TMPDIR" to "/orqen-check-home/tmp",
    )
    val environment: Map<String, String> get() = runnerEnvironment

    fun definition() = JSONObject().put("type", "function").put("function", JSONObject()
        .put("name", TOOL)
        .put("description", "With one-time owner review, run real TypeScript typecheck or Vitest for one exact trusted unit test file. " +
            "Use the selected project package directory or '.'. For unit_test provide test_file relative to that package. " +
            "Requires already installed local project dependencies. Cannot install packages, run integrations/migrations, choose shell commands, push, or deploy. Logs are not sent to the provider; inspect actual exit status and bounded diagnostics.")
        .put("parameters", JSONObject().put("type", "object").put("additionalProperties", false)
            .put("required", JSONArray(listOf("check", "package_path")))
            .put("properties", JSONObject()
                .put("check", JSONObject().put("type", "string").put("enum", JSONArray(listOf("typecheck", "unit_test"))))
                .put("package_path", JSONObject().put("type", "string"))
                .put("test_file", JSONObject().put("type", "string")))))

    data class Stamp(val path: Path, val real: Path, val identity: String, val hash: String)
    data class Plan(
        val workspace: Path, val check: String, val packagePath: String, val testFile: String?,
        val entry: String, val files: List<Stamp>,
    ) {
        val target: String get() = if (testFile == null) packagePath else
            if (packagePath == ".") testFile else "$packagePath/$testFile"
        val title: String get() = if (check == "typecheck") "Typecheck: $packagePath" else "Vitest: $target"
        val guestCwd: String get() = if (packagePath == ".") "/workspace" else "/workspace/$packagePath"
        val args: List<String> get() = if (check == "typecheck")
            listOf(NODE, "/workspace/$entry", "--noEmit", "--pretty", "false", "--project", "tsconfig.json")
        else listOf(NODE, "/workspace/$entry", "run", "--maxWorkers=1", "--no-file-parallelism",
            "--reporter=default", "--passWithNoTests=false", "./$testFile")
    }

    class Unavailable(val code: String) : IllegalStateException(code)

    private fun parts(value: String): List<String> {
        if (value.isEmpty() || value.length > 240) throw Unavailable("invalid_project_path")
        return value.split('/').also {
            if (it.size > 20 || it.any { p -> !safeSegment.matches(p) || p in setOf("node_modules", ".git") })
                throw Unavailable("invalid_project_path")
        }
    }

    private fun child(root: Path, relative: String, directory: Boolean): Path {
        val path = parts(relative).fold(root) { base, next ->
            val resolved = base.resolve(next)
            if (Files.isSymbolicLink(resolved)) throw Unavailable("linked_project_path")
            resolved
        }
        if (if (directory) !Files.isDirectory(path, NOFOLLOW_LINKS) else !Files.isRegularFile(path, NOFOLLOW_LINKS))
            throw Unavailable("required_project_file_missing")
        if (path.toRealPath() != path) throw Unavailable("linked_project_path")
        return path
    }

    private fun stamp(path: Path, expected: Path = path): Stamp {
        val attrs = Files.readAttributes(expected, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        if (!attrs.isRegularFile || attrs.size() > 2_000_000L) throw Unavailable("file_not_reviewable")
        val bytes = Files.newInputStream(expected, NOFOLLOW_LINKS).use { input ->
            val buffer = ByteArray(8192)
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > 2_000_000L) throw Unavailable("file_not_reviewable")
                digest.update(buffer, 0, count)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
        return Stamp(path, expected, attrs.fileKey()?.toString() ?: attrs.creationTime().toString(), bytes)
    }

    fun prepare(root: Path, arguments: String): Plan {
        if (arguments.length > 1200) throw Unavailable("invalid_arguments")
        val args = runCatching { JSONObject(arguments) }.getOrElse { throw Unavailable("invalid_arguments") }
        if (!args.keys().asSequence().all { it in setOf("check", "package_path", "test_file") })
            throw Unavailable("invalid_arguments")
        val kind = args.opt("check") as? String ?: throw Unavailable("invalid_arguments")
        val packagePath = args.opt("package_path") as? String ?: throw Unavailable("invalid_arguments")
        if (kind !in setOf("typecheck", "unit_test")) throw Unavailable("unsupported_check")
        if (kind == "typecheck" && args.has("test_file")) throw Unavailable("invalid_arguments")
        val workspace = root.toAbsolutePath().normalize()
        if (workspace.toRealPath() != workspace || !Files.isDirectory(workspace, NOFOLLOW_LINKS))
            throw Unavailable("workspace_changed")
        val pkg = if (packagePath == ".") workspace else child(workspace, packagePath, true)
        val manifests = linkedSetOf(stamp(child(pkg, "package.json", false)))
        if (pkg != workspace && Files.isRegularFile(workspace.resolve("package.json"), NOFOLLOW_LINKS))
            manifests += stamp(child(workspace, "package.json", false))
        val target = if (kind == "typecheck") {
            manifests += stamp(child(pkg, "tsconfig.json", false))
            null
        } else {
            val file = args.opt("test_file") as? String ?: throw Unavailable("test_file_required")
            if (!testFile.matches(file) || externalSuite.containsMatchIn("$packagePath/$file"))
                throw Unavailable("select_one_unit_test_file")
            manifests += stamp(child(pkg, file, false))
            file
        }
        if (kind == "unit_test") {
            for (location in setOf(workspace, pkg)) {
                for (prefix in listOf("vitest.config", "vite.config")) {
                    for (ext in listOf("ts", "mts", "cts", "js", "mjs", "cjs")) {
                        val name = "$prefix.$ext"
                        if (Files.exists(location.resolve(name), NOFOLLOW_LINKS))
                            manifests += stamp(child(location, name, false))
                    }
                }
            }
        }
        val launcher = if (kind == "typecheck") TSC else VITEST
        var base: Path? = pkg
        var selected: Stamp? = null
        while (base != null && base.startsWith(workspace)) {
            val nodeModules = base.resolve("node_modules")
            val candidate = nodeModules.resolve(launcher)
            if (Files.isDirectory(nodeModules, NOFOLLOW_LINKS) && Files.isRegularFile(candidate)) {
                // pnpm uses links into the project's local dependency store. Never execute
                // package binaries resolving outside the selected workspace.
                val real = candidate.toRealPath()
                if (!real.startsWith(workspace) ||
                    workspace.relativize(real).none { it.toString() == "node_modules" })
                    throw Unavailable("dependency_outside_project")
                selected = stamp(candidate, real)
                break
            }
            base = base.parent
        }
        val entry = selected ?: throw Unavailable("local_dependencies_missing")
        return Plan(workspace, kind, packagePath, target, workspace.relativize(entry.real).toString(),
            manifests.toList() + entry)
    }

    fun stillMatches(plan: Plan, originalArguments: String): Boolean =
        runCatching { prepare(plan.workspace, originalArguments) == plan }.getOrDefault(false)

    data class Result(val status: String, val exitCode: Int? = null, val summary: List<String> = emptyList()) {
        val passed: Boolean get() = status == "passed" && exitCode == 0
        fun wire(plan: Plan): String = JSONObject().put("status", status)
            .put("check", plan.check)
            .put("target", plan.target)
            .put("exit_code", exitCode ?: JSONObject.NULL)
            .put("diagnostics", JSONArray(summary))
            .put("scope", if (plan.check == "typecheck") "one package, no emit" else "one selected unit test file")
            .toString()
    }

    fun outcome(plan: Plan, exit: Int, summary: List<String>): Result {
        val passedTests = summary.any { it.startsWith("Tests: ") &&
            Regex("\\b[1-9][0-9]{0,6} passed\\b").containsMatchIn(it) &&
            !Regex("\\b[1-9][0-9]{0,6} failed\\b").containsMatchIn(it) }
        val oneFile = summary.any { it == "Test Files: 1 passed" } &&
            summary.any { it == "Verified file: " + plan.testFile }
        val status = when {
            exit != 0 -> "failed"
            plan.check == "unit_test" && (!passedTests || !oneFile) -> "test_execution_unconfirmed"
            else -> "passed"
        }
        return Result(status, exit, summary)
    }

    fun diagnosticsFor(plan: Plan, text: String): List<String> {
        val result = diagnostics(text)
        val expected = plan.testFile ?: return result
        val sawExpected = text.lineSequence().take(6000).any { it.trimStart().startsWith("✓ $expected (") }
        return if (sawExpected) result + "Verified file: $expected" else result
    }

    /** Do not include arbitrary test output, environment, URLs, file contents or secrets. */
    fun diagnostics(text: String): List<String> = text.lineSequence().take(6000).flatMap { line ->
        sequence {
            val count = testCounts.matchEntire(line)
            if (count != null) yield("${count.groupValues[1]}: ${count.groupValues[2].trim()}")
            val position = tsLocation.find(line)
            if (position != null && runCatching { parts(position.groupValues[1]) }.isSuccess) {
                val (_, path, row, column, code) = position.groupValues
                yield("$code $path:$row:$column")
            } else tsCode.find(line)?.groupValues?.get(1)?.let { yield(it) }
        }
    }.distinct().take(20).toList()
}
