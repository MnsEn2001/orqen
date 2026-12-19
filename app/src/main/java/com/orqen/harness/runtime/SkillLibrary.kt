package com.orqen.harness.runtime

import android.content.Context
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.READ
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.UUID
import java.nio.file.StandardCopyOption
import org.apache.commons.compress.archivers.zip.ZipFile
import org.json.JSONObject
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

internal data class InstalledSkill(
    val name: String,
    val description: String,
    val source: String,
    val directory: File,
    val projectId: String?,
    val enabled: Boolean,
)

internal data class FeaturedSkill(
    val title: String,
    val name: String,
    val publisher: String,
    val description: String,
    val url: String,
    val requirement: String? = null,
)

internal const val REA_SKILL = "reverse-engineer-anything"

internal val featuredSkills = listOf(
    FeaturedSkill("REA", REA_SKILL, "morluto", "Inspect project artifacts from chat.", "https://github.com/morluto/rea", "REA runtime"),
    FeaturedSkill("Frontend Design", "frontend-design", "Anthropic", "Design and build web interfaces.",
        "https://github.com/anthropics/skills/tree/e4bb5d960d87126ff3b3a8af1a104b7db67560ba/skills/frontend-design"),
    FeaturedSkill("React Best Practices", "vercel-react-best-practices", "Vercel", "Review React and Next.js performance.",
        "https://github.com/vercel-labs/agent-skills/tree/5a37a6329fbad3666c3207392a6a7c0110e92efb/skills/react-best-practices"),
    FeaturedSkill("Systematic Debugging", "systematic-debugging", "Superpowers", "Find the root cause of bugs.",
        "https://github.com/obra/superpowers/tree/22f0b463e7a5e579904dd6211a520321035526f7/skills/systematic-debugging"),
    FeaturedSkill("Test-Driven Development", "test-driven-development", "Superpowers", "Write and verify changes with tests.",
        "https://github.com/obra/superpowers/tree/22f0b463e7a5e579904dd6211a520321035526f7/skills/test-driven-development"),
    FeaturedSkill("Web App Testing", "webapp-testing", "Anthropic", "Exercise local web apps with Playwright.",
        "https://github.com/anthropics/skills/tree/e4bb5d960d87126ff3b3a8af1a104b7db67560ba/skills/webapp-testing", "Playwright browser"),
)

internal data class SkillImport(val directory: File, val choices: List<File>, val source: String) : AutoCloseable {
    override fun close() { directory.deleteRecursively() }
}

internal class SkillLibrary(private val root: File, private val cache: File) {
    constructor(context: Context) : this(File(context.filesDir, "skills"), context.cacheDir)

    fun installed(): List<InstalledSkill> = synchronized(lock) {
        val folders = root.listFiles().orEmpty()
        for (backup in folders) {
            val name = backup.name.removePrefix(updatePrefix)
            if (backup.name.startsWith(updatePrefix) && validName(name) &&
                !Files.exists(File(root, name).toPath(), NOFOLLOW_LINKS) &&
                Files.isDirectory(backup.toPath(), NOFOLLOW_LINKS)) {
                // A killed process may have moved the prior revision aside before promoting.
                Files.move(backup.toPath(), File(root, name).toPath(), StandardCopyOption.ATOMIC_MOVE)
            }
        }
        root.listFiles().orEmpty().mapNotNull { folder ->
            if (!validName(folder.name)) return@mapNotNull null
            runCatching {
                val metadataFile = File(folder, "metadata.json")
                val content = File(folder, "content")
                require(Files.isDirectory(folder.toPath(), NOFOLLOW_LINKS) &&
                    Files.isDirectory(content.toPath(), NOFOLLOW_LINKS) &&
                    Files.isRegularFile(metadataFile.toPath(), NOFOLLOW_LINKS) && metadataFile.length() in 1L..4096L)
                val metadata = JSONObject(metadataFile.readText())
                InstalledSkill(folder.name, readSkill(content).second, metadata.getString("source"), content,
                    metadata.optString("projectId").ifEmpty { null }, metadata.optBoolean("enabled", true))
            }.getOrNull()
        }.sortedBy { it.name }
    }

    fun stageZip(openArchive: () -> InputStream): SkillImport =
        stage("ZIP import") { file ->
            openArchive().use { it.copyBounded(file, MAX_ARCHIVE) }
            null
        }

    fun enabled(projectId: String): List<InstalledSkill> =
        installed().filter { it.enabled && (it.projectId == null || it.projectId == projectId) }

    fun stageGitHub(address: String, requestedSkill: String? = null): SkillImport {
        val url = URI(address.trim())
        val parts = url.path.orEmpty().trim('/').split('/')
        require(url.scheme == "https" && url.host == "github.com" && url.port == -1 && url.userInfo == null &&
            url.query == null && url.fragment == null && parts.size >= 2 && parts.all(::safeSegment) &&
            (parts.size == 2 || parts.size >= 4 && parts[2] == "tree")) { "Enter a public GitHub repository or skill folder URL." }
        val owner = parts[0]
        val repo = parts[1].removeSuffix(".git")
        require(safeSegment(repo)) { "Invalid repository name." }
        val snapshot = parts.getOrNull(3) ?: "HEAD"
        val path = parts.drop(4).joinToString("/")
        return stage(address.trim(), requestedSkill) { archive ->
            val connection = URI("https://codeload.github.com/$owner/$repo/zip/$snapshot").toURL()
                .openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                check(connection.responseCode == 200) { "GitHub returned HTTP ${connection.responseCode}." }
                connection.inputStream.use { it.copyBounded(archive, MAX_ARCHIVE) }
            } finally {
                connection.disconnect()
            }
            path
        }
    }

    private fun stage(source: String, requestedSkill: String? = null, fetch: (File) -> String?): SkillImport {
        val job = Files.createTempDirectory(cache.toPath(), "skill-import-").toFile()
        try {
            val archive = File(job, "source.zip")
            val subpath = fetch(archive)
            val contents = File(job, "unpacked").apply { mkdir() }
            unpackSkillArchive(archive, contents, subpath)
            val search = if (subpath == null) contents else {
                val repository = requireNotNull(contents.listFiles()?.singleOrNull()) { "Invalid GitHub archive." }
                File(repository, subpath)
            }
            val choices = search.walkTopDown().maxDepth(12)
                .filter { it.isDirectory && File(it, "SKILL.md").isFile }
                .filter { directory ->
                    val name = runCatching { readSkill(directory).first }.getOrNull()
                    name != null && (requestedSkill == null || name == requestedSkill || directory.name == requestedSkill)
                }
                .take(200).toList()
            require(choices.isNotEmpty()) {
                if (requestedSkill == null) "No valid SKILL.md was found."
                else "This skill could not be found in its source repository."
            }
            return SkillImport(job, choices, source)
        } catch (failure: Exception) {
            job.deleteRecursively()
            throw failure
        }
    }

    fun install(directory: File, source: String, projectId: String?) = synchronized(lock) {
        val (name, _) = readSkill(directory)
        root.mkdirs()
        val destination = File(root, name)
        require(!destination.exists()) { "A skill named $name is already installed." }
        val staging = Files.createTempDirectory(root.toPath(), ".install-").toFile()
        try {
            copySkillDirectory(directory, File(staging, "content"))
            File(staging, "metadata.json").writeText(metadata(source, projectId, true))
            Files.move(staging.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally {
            staging.deleteRecursively()
        }
    }

    fun configure(skill: InstalledSkill, projectId: String?, enabled: Boolean): Unit = synchronized(lock) {
        check(installed().singleOrNull { it == skill } != null) { "The skill changed. Refresh before changing its configuration." }
        val folder = File(root, skill.name)
        check(folder.isDirectory)
        val staging = File(folder, "metadata.tmp")
        staging.writeText(metadata(skill.source, projectId, enabled))
        Files.move(staging.toPath(), File(folder, "metadata.json").toPath(),
            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    /** Assistant approval is for an exact installed name and requested state. Never alter scope. */
    internal fun configureEnabledByName(name: String, enabled: Boolean): InstalledSkill? = synchronized(lock) {
        if (!validName(name)) return@synchronized null
        val current = installed().singleOrNull { it.name == name } ?: return@synchronized null
        if (current.enabled != enabled) configure(current, current.projectId, enabled)
        installed().singleOrNull { it.name == name && it.enabled == enabled && it.projectId == current.projectId }
    }

    internal fun verifyAppSkill(name: String): SkillRevision? = synchronized(lock) {
        if (!validName(name)) return@synchronized null
        val skill = installed().singleOrNull { it.name == name && it.projectId == null } ?: return@synchronized null
        val fingerprint = runCatching { fingerprint(skill) }.getOrNull() ?: return@synchronized null
        SkillRevision(skill, fingerprint.first, fingerprint.second)
    }

    /** Only an explicitly approved exact app-wide revision may be removed. */
    internal fun uninstallReviewed(name: String, revision: String, checkActive: () -> Unit = {}): Boolean = synchronized(lock) {
        if (!revision.matches(skillRevisionPattern)) return@synchronized false
        val checked = verifyAppSkill(name) ?: return@synchronized false
        if (checked.revision != revision) return@synchronized false
        checkActive()
        deleteTreeWithoutLinks(File(root, "$updatePrefix$name").toPath())
        val tombstone = File(root, ".removed-${UUID.randomUUID()}")
        checkActive()
        Files.move(File(root, name).toPath(), tombstone.toPath(), StandardCopyOption.ATOMIC_MOVE)
        // Do not follow links even if a file appeared in the private directory after verification.
        runCatching { deleteTreeWithoutLinks(tombstone.toPath()) }
        !Files.exists(File(root, name).toPath(), NOFOLLOW_LINKS)
    }

    /** Resolve a reviewed update only against the app's pinned catalog, never a model URL. */
    internal fun reviewedFeaturedUpdate(name: String, revision: String): FeaturedSkill? = synchronized(lock) {
        if (!revision.matches(skillRevisionPattern)) return@synchronized null
        val checked = verifyAppSkill(name) ?: return@synchronized null
        if (checked.revision != revision) return@synchronized null
        featuredSkills.singleOrNull { entry ->
            entry.name == name && pinnedSkillFamily(entry.url) != null &&
                pinnedSkillFamily(checked.skill.source) == pinnedSkillFamily(entry.url) &&
                checked.skill.source != entry.url
        }
    }

    internal fun replaceReviewedFeatured(
        directory: File,
        name: String,
        revision: String,
        source: String,
        checkActive: () -> Unit = {},
    ): Boolean =
        synchronized(lock) {
            val entry = reviewedFeaturedUpdate(name, revision) ?: return@synchronized false
            if (entry.url != source || readSkill(directory).first != name) return@synchronized false
            val staging = Files.createTempDirectory(root.toPath(), ".update-").toFile()
            val destination = File(root, name)
            val backup = File(root, "$updatePrefix$name")
            try {
                val content = File(staging, "content")
                copySkillDirectory(directory, content)
                val candidate = InstalledSkill(name, "", source, content, null, false)
                val digest = fingerprint(candidate).first
                File(staging, "metadata.json").writeText(metadata(source, null, false))
                if (Files.exists(backup.toPath(), NOFOLLOW_LINKS)) deleteTreeWithoutLinks(backup.toPath())
                checkActive()
                Files.move(destination.toPath(), backup.toPath(), StandardCopyOption.ATOMIC_MOVE)
                try {
                    Files.move(staging.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE)
                    check(verifyAppSkill(name)?.let { it.revision == digest && !it.skill.enabled } == true)
                } catch (failure: Exception) {
                    if (Files.exists(destination.toPath(), NOFOLLOW_LINKS)) {
                        Files.move(destination.toPath(), staging.toPath(), StandardCopyOption.ATOMIC_MOVE)
                    }
                    Files.move(backup.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE)
                    throw failure
                }
                // Commit succeeded. A cleanup error must not misreport the actual update.
                runCatching { deleteTreeWithoutLinks(backup.toPath()) }
                true
            } finally {
                runCatching { deleteTreeWithoutLinks(staging.toPath()) }
            }
        }

    /** Snapshot an installed skill consistently while update/removal is serialized. */
    internal fun copyInstalled(skill: InstalledSkill, target: File): Boolean = synchronized(lock) {
        val current = installed().singleOrNull { it == skill && it.enabled } ?: return@synchronized false
        copySkillDirectory(current.directory, target)
        true
    }

    fun uninstall(skill: InstalledSkill): Unit = synchronized(lock) {
        require(validName(skill.name))
        check(installed().singleOrNull { it == skill } != null) { "The skill changed. Review its removal again." }
        deleteTreeWithoutLinks(File(root, "$updatePrefix${skill.name}").toPath())
        deleteTreeWithoutLinks(File(root, skill.name).toPath())
    }

    private fun metadata(source: String, projectId: String?, enabled: Boolean) = JSONObject()
        .put("source", source).put("projectId", projectId.orEmpty()).put("enabled", enabled).toString()

    companion object {
        private val lock = Any()
        private const val updatePrefix = ".featured-prior-"
        private const val MAX_ARCHIVE = 32L * 1024 * 1024
    }
}

private fun safeSegment(value: String) =
    value.matches(Regex("[A-Za-z0-9._-]+")) && value !in setOf(".", "..")

private fun validName(name: String) = name.length in 1..64 && name.matches(Regex("[a-z0-9]+(?:-[a-z0-9]+)*"))

internal fun readSkill(directory: File): Pair<String, String> {
    val skillFile = File(directory, "SKILL.md")
    require(Files.isRegularFile(skillFile.toPath(), NOFOLLOW_LINKS) && skillFile.length() <= 512 * 1024)
    val source = skillFile.readText().removePrefix("\uFEFF").replace("\r\n", "\n")
    require(source.startsWith("---\n")) { "SKILL.md needs YAML frontmatter." }
    val end = source.indexOf("\n---\n", 4)
    require(end in 4..16_384) { "Invalid skill frontmatter." }
    val options = LoaderOptions().apply { maxAliasesForCollections = 0; nestingDepthLimit = 12 }
    val header = Yaml(SafeConstructor(options)).load<Any>(source.substring(4, end)) as? Map<*, *>
    val name = header?.get("name") as? String
    val description = header?.get("description") as? String
    require(name != null && validName(name) && !description.isNullOrBlank() && description.length <= 1024) {
        "Provide a valid name and description in SKILL.md."
    }
    return name to description
}

internal fun copySkillDirectory(source: File, destination: File) {
    check(source.copyRecursively(destination)) { "Could not copy the skill files." }
    source.walkTopDown().filter { it.isFile && it.canExecute() }.forEach {
        check(File(destination, it.relativeTo(source).path).setExecutable(true, true))
    }
}

internal fun unpackSkillArchive(archive: File, root: File, githubSubpath: String? = null) {
    val rootPath = root.canonicalFile.toPath()
    var count = 0
    var remaining = 64L * 1024 * 1024
    ZipFile.builder().setFile(archive).get().use { zip ->
        for (entry in zip.entries) {
            require(++count <= 10_000) { "The ZIP contains too many entries." }
            val path = entry.name
            require(path.isNotEmpty() && !path.startsWith('/') && '\\' !in path &&
                path.trimEnd('/').split('/').none { it.isEmpty() || it == "." || it == ".." || ':' in it }) {
                "The ZIP contains an unsafe path."
            }
            val repositoryPath = path.substringAfter('/', "").trimEnd('/')
            if (!githubSubpath.isNullOrEmpty() &&
                repositoryPath != githubSubpath && !repositoryPath.startsWith("$githubSubpath/")) continue
            // A whole repository may have unrelated symlinks. Exact skill and ZIP imports reject them.
            if (githubSubpath == "" && entry.isUnixSymlink) continue
            require(!entry.isUnixSymlink && zip.canReadEntryData(entry)) { "Unsupported ZIP entry." }
            val output = File(root, path).canonicalFile
            require(output.toPath().startsWith(rootPath) && output.toPath() != rootPath)
            if (entry.isDirectory) {
                check(output.isDirectory || output.mkdirs()) { "The ZIP contains conflicting paths." }
            } else {
                output.parentFile?.mkdirs()
                require(output.createNewFile()) { "The ZIP contains duplicate paths." }
                remaining -= zip.getInputStream(entry).use { it.copyBounded(output, remaining) }
                if (entry.unixMode and 0b001001001 != 0) output.setExecutable(true, true)
            }
        }
    }
}

private fun InputStream.copyBounded(output: File, limit: Long): Long = output.outputStream().use { target ->
    var size = 0L
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        size += count
        require(size <= limit) { "The skill archive exceeds the size limit." }
        target.write(buffer, 0, count)
    }
    size
}


internal data class SkillRevision(val skill: InstalledSkill, val revision: String, val fileCount: Int)

private val skillRevisionPattern = Regex("[0-9a-f]{64}")
private val pinnedSkillPattern = Regex("""https://github\.com/([A-Za-z0-9._-]+/[A-Za-z0-9._-]+)/tree/[0-9a-f]{40}/([A-Za-z0-9._/-]+)""")
private fun pinnedSkillFamily(source: String): Pair<String, String>? =
    pinnedSkillPattern.matchEntire(source)?.let { result ->
        val repo = result.groupValues[1]
        val directory = result.groupValues[2]
        if ((repo.split('/') + directory.split('/')).all(::safeSegment)) repo to directory else null
    }

private fun deleteTreeWithoutLinks(root: Path) {
    if (!Files.exists(root, NOFOLLOW_LINKS)) return
    Files.walk(root).use { paths ->
        paths.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
    }
}

/** Reads bounded bytes locally only; never returns content or paths to the assistant. */
private fun fingerprint(skill: InstalledSkill): Pair<String, Int> {
    val digest = MessageDigest.getInstance("SHA-256")
    fun part(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        digest.update(bytes.size.toString().toByteArray(Charsets.US_ASCII))
        digest.update(0.toByte())
        digest.update(bytes)
    }
    listOf("orqen-skill-revision-v1", skill.name, skill.source, skill.projectId.orEmpty(), skill.enabled.toString()).forEach(::part)
    val root = skill.directory.toPath()
    require(Files.isDirectory(root, NOFOLLOW_LINKS))
    val paths = Files.walk(root, 64).use { it.limit(10_002L).iterator().asSequence().toList() }.sorted()
    require(paths.size <= 10_001)
    var files = 0
    var remaining = 64L * 1024 * 1024
    val buffer = ByteArray(32 * 1024)
    for (path in paths) {
        val attributes = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        require(attributes.isDirectory || attributes.isRegularFile)
        part(root.relativize(path).toString())
        part(if (attributes.isDirectory) "dir" else "file")
        if (attributes.isDirectory) {
            require(root.relativize(path).nameCount < 64)
            continue
        }
        files++
        part(Files.isExecutable(path).toString())
        part(attributes.size().toString())
        var read = 0L
        Files.newInputStream(path, READ, NOFOLLOW_LINKS).use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                read += count
                remaining -= count
                require(remaining >= 0 && read <= attributes.size())
                digest.update(buffer, 0, count)
            }
        }
        val after = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        require(after.isRegularFile && read == attributes.size() && after.size() == read &&
            after.lastModifiedTime() == attributes.lastModifiedTime() && after.fileKey() == attributes.fileKey())
    }
    return digest.digest().joinToString("") { "%02x".format(it) } to files
}
