package com.orqen.harness.backup

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupSourceChangedException : IOException("Files changed while creating the backup")

class FullRestoreRequiresEmptyInstallException : IOException("Full restore requires an empty project list")

class NotEnoughSpaceException(val requiredBytes: Long) : IOException("Not enough free storage to restore this backup")

/** App data the backup reads and replaces that is not plain files (SharedPreferences, Keystore vault). */
interface BackupStores {
    fun exportPrefs(): JSONObject
    fun importPrefs(prefs: JSONObject)
    fun exportSecrets(): JSONObject
    fun importSecrets(secrets: JSONObject)
    fun exportPortableSettings(): JSONObject = JSONObject()
    fun importPortableSettings(settings: JSONObject) = Unit
    fun exportRunHistory(destination: File, checkCancelled: () -> Unit): Boolean = false
    fun restoreRunHistory(source: File) = Unit
}

enum class BackupStage { SCANNING, WRITING, READING, APPLYING }

data class BackupProgress(val stage: BackupStage, val doneBytes: Long = 0, val totalBytes: Long = 0, val files: Int = 0)

data class BackupSummary(
    val projects: Int,
    val files: Int,
    val bytes: Long,
    val includesSecrets: Boolean,
    /** Linux login files waiting for the runtime to be installed before they can be copied in. */
    val homePending: Boolean = false,
    val fullSnapshot: Boolean = false,
)

/**
 * Builds and restores `.mhbackup` files: projects, chats, settings and — only when the
 * backup is password protected — API keys plus the Linux login files listed in [HOME_ENTRIES].
 */
class BackupManager(
    private val filesDir: File,
    private val stores: BackupStores,
    private val appVersionName: String,
    private val appVersionCode: Int,
    /** Appended to a restored project's name when the same project is already on the phone. */
    private val restoredNameSuffix: String = " (restored)",
    private val privateDir: File? = null,
) {
    private data class Item(
        val name: String, val file: File,
        val bytes: Long = file.length(), val modifiedAt: Long = file.lastModified(),
    ) {
        fun isUnchanged() = file.isFile && !Files.isSymbolicLink(file.toPath()) &&
            file.length() == bytes && file.lastModified() == modifiedAt
    }

    fun createBackup(
        output: OutputStream,
        password: CharArray?,
        checkCancelled: () -> Unit = {},
        progress: (BackupProgress) -> Unit = {},
    ): BackupSummary {
        progress(BackupProgress(BackupStage.SCANNING))
        val history = if (password != null) File.createTempFile("orqen-backup-history-", ".tmp", filesDir) else null
        try {
            val historyItem = history?.takeIf { stores.exportRunHistory(it, checkCancelled) }
                ?.let { Item(RUN_HISTORY, it) }
            return writeBackup(output, password, checkCancelled, progress, historyItem)
        } finally {
            history?.delete()
        }
    }

    private fun writeBackup(
        output: OutputStream, password: CharArray?, checkCancelled: () -> Unit,
        progress: (BackupProgress) -> Unit, history: Item?,
    ): BackupSummary {
        val includeSecrets = password != null
        val directories = mutableListOf<String>()
        val items = collect(includeSecrets, directories, checkCancelled) + listOfNotNull(history)
        val total = items.sumOf { it.bytes }
        val prefs = stores.exportPrefs()
        val projects = projectCount(prefs)
        val executables = JSONArray()
        var done = 0L
        var written = 0
        ZipOutputStream(BackupCrypto.openWriter(output.buffered(), password)).use { zip ->
            zip.setLevel(Deflater.BEST_SPEED)
            zip.putJson(
                MANIFEST,
                JSONObject()
                    .put("formatVersion", BackupCrypto.FORMAT_VERSION)
                    .put("appVersionName", appVersionName)
                    .put("appVersionCode", appVersionCode)
                    .put("createdAtMillis", System.currentTimeMillis())
                    .put("includesSecrets", includeSecrets)
                    .put("portableSnapshot", includeSecrets)
                    .put("projects", projects)
                    .put("files", items.size)
                    .put("totalBytes", total),
            )
            zip.putJson(PREFS, prefs)
            if (includeSecrets) {
                zip.putJson(SECRETS, stores.exportSecrets())
                zip.putJson(PORTABLE_SETTINGS, stores.exportPortableSettings())
            }
            directories.forEach { name ->
                zip.putNextEntry(ZipEntry("$name/"))
                zip.closeEntry()
            }
            progress(BackupProgress(BackupStage.WRITING, 0, total, 0))
            items.forEach { item ->
                checkCancelled()
                if (!item.isUnchanged()) throw BackupSourceChangedException()
                zip.putNextEntry(ZipEntry(item.name).apply { time = item.modifiedAt })
                var copied = 0L
                item.file.inputStream().buffered().use { source ->
                    copy(source, zip, checkCancelled) { count ->
                        copied += count
                        if (copied > item.bytes) throw BackupSourceChangedException()
                        done += count
                        progress(BackupProgress(BackupStage.WRITING, done, total, written))
                    }
                }
                zip.closeEntry()
                if (copied != item.bytes || !item.isUnchanged()) throw BackupSourceChangedException()
                if (item.file.canExecute()) executables.put(item.name)
                written++
            }
            val finalDirectories = mutableListOf<String>()
            val finalItems = collect(includeSecrets, finalDirectories, checkCancelled) + listOfNotNull(history)
            if (finalItems.toSet() != items.toSet() || finalDirectories.toSet() != directories.toSet()) throw BackupSourceChangedException()
            zip.putJson(FINISH, JSONObject().put("files", written).put("executables", executables))
        }
        return BackupSummary(projects, written, done, includeSecrets, fullSnapshot = includeSecrets)
    }

    /**
     * Adds the backup's projects (files, chats, terminal history, build records) next to the
     * ones already here; nothing on the phone is deleted. Settings, API keys and Linux logins
     * replace this phone's only when [includeSettings] is set.
     */
    fun restore(
        input: InputStream,
        password: CharArray?,
        includeSettings: Boolean = false,
        checkCancelled: () -> Unit = {},
        progress: (BackupProgress) -> Unit = {},
    ): BackupSummary {
        progress(BackupProgress(BackupStage.READING))
        val staging = File(filesDir, STAGING_DIR)
        staging.deleteRecursively()
        staging.mkdirs()
        val stagingPath = staging.canonicalFile.toPath()
        try {
            var manifest: JSONObject? = null
            var prefs: JSONObject? = null
            var secrets: JSONObject? = null
            var finish: JSONObject? = null
            var portableSettings: JSONObject? = null
            var total = 0L
            var done = 0L
            var files = 0
            val buffered = input.buffered()
            buffered.mark(64)
            val encrypted = BackupCrypto.readHeader(buffered).encrypted
            buffered.reset()
            val plain = BackupCrypto.openReader(buffered, password)
            val zip = ZipInputStream(plain)
            val seen = mutableSetOf<String>()
            while (true) {
                checkCancelled()
                val entry = zip.nextEntry ?: break
                val name = entry.name
                if (name.isBlank() || '\u0000' in name || '\\' in name ||
                    name.trimEnd('/').split('/').any { it.isEmpty() || it == "." || it == ".." } ||
                    !seen.add(name.trimEnd('/'))) throw InvalidBackupException("Unsafe or duplicate path in backup")
                when {
                    name == MANIFEST -> {
                        manifest = zip.readJson().also { value ->
                            if (value.optInt("formatVersion") > BackupCrypto.FORMAT_VERSION) throw NewerBackupException()
                            total = value.optLong("totalBytes")
                            if (total !in 0L..(Long.MAX_VALUE / 2)) throw InvalidBackupException("Invalid backup size")
                            val required = total + total / 10
                            if (staging.usableSpace in 0 until required) throw NotEnoughSpaceException(required)
                        }
                        progress(BackupProgress(BackupStage.READING, 0, total, 0))
                    }
                    name == PREFS -> prefs = zip.readJson()
                    name == SECRETS -> {
                        if (!encrypted) throw InvalidBackupException("Unprotected credentials")
                        secrets = zip.readJson()
                    }
                    name == PORTABLE_SETTINGS -> {
                        if (!encrypted) throw InvalidBackupException("Unprotected full snapshot")
                        portableSettings = zip.readJson()
                    }
                    name == FINISH -> finish = zip.readJson()
                    allowedEntry(name, encrypted) -> {
                        if (manifest == null) throw InvalidBackupException("Backup file is damaged")
                        val target = File(staging, name).canonicalFile
                        require(target.toPath().startsWith(stagingPath)) { "Unsafe path in backup" }
                        if (entry.isDirectory) {
                            target.mkdirs()
                        } else {
                            target.parentFile?.mkdirs()
                            target.outputStream().buffered().use { output ->
                                copy(zip, output, checkCancelled) { count ->
                                    done += count
                                    if (done > total) throw InvalidBackupException("Payload exceeds declared size")
                                    progress(BackupProgress(BackupStage.READING, done, total, files))
                                }
                            }
                            if (entry.time > 0) target.setLastModified(entry.time)
                            files++
                        }
                    }
                    else -> throw InvalidBackupException("Unrecognized backup entry")
                }
                zip.closeEntry()
            }
            // Read past the zip's central directory so the final encrypted segment is verified.
            val sink = ByteArray(DEFAULT_BUFFER_SIZE)
            while (plain.read(sink) >= 0) Unit
            plain.close()

            val restoredPrefs = prefs
            if (manifest == null || restoredPrefs == null || finish == null || finish.optInt("files", -1) != files) {
                throw InvalidBackupException("Backup file is incomplete")
            }
            val snapshot = manifest.optBoolean("portableSnapshot")
            if (snapshot && (!encrypted || portableSettings == null || secrets == null ||
                    done != total || files != manifest.optInt("files", -1))) {
                throw InvalidBackupException("Full backup file is incomplete")
            }
            checkCancelled()
            finish.optJSONArray("executables")?.let { list ->
                for (index in 0 until list.length()) {
                    val file = File(staging, list.optString(index)).canonicalFile
                    if (file.toPath().startsWith(stagingPath) && file.isFile) file.setExecutable(true, false)
                }
            }

            // Everything is verified and on disk. From here on the restore must not stop halfway.
            progress(BackupProgress(BackupStage.APPLYING, total, total, files))
            val currentPrefs = stores.exportPrefs()
            if (includeSettings && snapshot && projects(currentPrefs).isNotEmpty()) {
                throw FullRestoreRequiresEmptyInstallException()
            }
            val fullRestore = includeSettings && snapshot
            // Project-copy mode retains the existing restore behavior. Portable identity-bound
            // state is only applied on a fresh install; never bind it to copied project IDs.
            if (fullRestore) {
                return applyFullRestore(staging, restoredPrefs, portableSettings!!, secrets!!, currentPrefs, files, done)
            }
            val merged = JSONArray()
            projects(currentPrefs).forEach { merged.put(it) }
            val usedIds = projects(currentPrefs).mapTo(mutableSetOf()) { it.optString("id") }
            var added = 0
            projects(restoredPrefs).forEach { project ->
                val oldId = project.optString("id")
                if (oldId.isBlank() || !isSafeId(oldId)) return@forEach
                val copy = oldId in usedIds
                val newId = if (copy) UUID.randomUUID().toString() else oldId
                usedIds += newId
                val entry = JSONObject(project.toString()).put("id", newId)
                if (copy) {
                    entry.put("name", project.optString("name") + restoredNameSuffix)
                    entry.remove("slug") // Re-derived from the new name; the loader keeps slugs unique.
                }
                moveProject(staging, oldId, newId)
                merged.put(entry)
                added++
            }

            val finalPrefs = if (includeSettings) restoredPrefs else currentPrefs
            if (includeSettings) {
                // Keep agent sessions of the projects that were already on this phone.
                currentPrefs.keys().forEach { key ->
                    if (key.startsWith("agent_conversation_") && !finalPrefs.has(key)) finalPrefs.put(key, currentPrefs.get(key))
                }
            }
            finalPrefs.put("projects_json", JSONObject().put("t", "string").put("v", merged.toString()))
            stores.importPrefs(finalPrefs)

            var homePending = false
            if (includeSettings) {
                secrets?.let(stores::importSecrets)
                val stagedHome = File(staging, HOME_PREFIX)
                if (stagedHome.isDirectory) {
                    val pending = File(filesDir, PENDING_HOME_DIR)
                    pending.deleteRecursively()
                    pending.parentFile?.mkdirs()
                    check(stagedHome.renameTo(pending)) { "Could not save Linux login files" }
                    homePending = !applyPendingHome(filesDir)
                }
            }
            return BackupSummary(added, files, done, includeSettings && secrets != null, homePending)
        } finally {
            staging.deleteRecursively()
        }
    }

    /** Moves one project's staged data into place under [newId]. */
    private fun moveProject(staging: File, oldId: String, newId: String) {
        val staged = File(staging, FILES_PREFIX)
        listOf(
            "workspaces/$oldId" to "workspaces/$newId",
            "chats/$oldId" to "chats/$newId",
            "chats/$oldId.json" to "chats/$newId.json",
            "terminal-history/$oldId.json" to "terminal-history/$newId.json",
            "android-builds/$oldId.json" to "android-builds/$newId.json",
        ).forEach { (from, to) ->
            val source = File(staged, from)
            val destination = File(filesDir, to)
            if (!source.exists()) return@forEach
            destination.deleteRecursively() // Only a leftover with no project entry can sit here.
            destination.parentFile?.mkdirs()
            if (!source.renameTo(destination)) {
                check(source.copyRecursively(destination, overwrite = true)) { "Could not restore $to" }
            }
        }
        File(filesDir, "workspaces/$newId").mkdirs()
    }

    private fun projects(prefs: JSONObject): List<JSONObject> = runCatching {
        val array = JSONArray(prefs.getJSONObject("projects_json").getString("v"))
        (0 until array.length()).mapNotNull(array::optJSONObject)
    }.getOrDefault(emptyList())

    private fun isSafeId(id: String) = id.none { it == '/' || it == '\\' || it == '\u0000' } && id != "." && id != ".."

    private fun collect(includeHome: Boolean, directories: MutableList<String>, checkCancelled: () -> Unit): List<Item> {
        val items = mutableListOf<Item>()
        DATA_DIRS.forEach { directory ->
            val root = File(filesDir, directory)
            if (!root.isDirectory) return@forEach
            walk(root, "$FILES_PREFIX/$directory", items, directories, checkCancelled) { dir ->
                !(directory == "workspaces" && dir.parentFile == root && dir.name in SCRATCH_WORKSPACES) && !isRegenerable(dir)
            }
        }
        if (includeHome) {
            collectPortable(filesDir, PORTABLE_FILES_PREFIX, PORTABLE_FILES, items, directories, checkCancelled)
            privateDir?.let { collectPortable(it, PRIVATE_PREFIX, PORTABLE_PRIVATE, items, directories, checkCancelled) }
            val home = File(filesDir, RUNTIME_HOME)
            if (home.isDirectory) {
                HOME_ENTRIES.forEach { relative ->
                    val source = File(home, relative)
                    when {
                        Files.isSymbolicLink(source.toPath()) -> Unit
                        source.isFile -> items += Item("$HOME_PREFIX/$relative", source)
                        source.isDirectory -> walk(source, "$HOME_PREFIX/$relative", items, directories, checkCancelled) { dir ->
                            dir.name !in HOME_SKIPPED_DIRECTORIES
                        }
                    }
                }
            }
        }
        return items
    }

    private fun collectPortable(
        base: File, prefix: String, roots: List<String>, items: MutableList<Item>,
        directories: MutableList<String>, checkCancelled: () -> Unit,
    ) {
        for (relative in roots) {
            val file = File(base, relative)
            if (!file.canonicalFile.toPath().startsWith(base.canonicalFile.toPath()) ||
                Files.isSymbolicLink(file.toPath())) continue
            if (file.isDirectory) walk(file, "$prefix/$relative", items, directories, checkCancelled) { !isRegenerable(it) }
            else if (file.isFile) items += Item("$prefix/$relative", file)
        }
    }

    private fun allowedEntry(name: String, encrypted: Boolean): Boolean {
        if (name == RUN_HISTORY) return encrypted
        val parts = name.split('/', limit = 2)
        val relative = parts.getOrNull(1)?.trimEnd('/') ?: return false
        if (relative.split('/').any { it == ".signing" }) return false
        fun inside(roots: List<String>) = roots.any { relative == it || relative.startsWith("$it/") }
        return when (parts[0]) {
            FILES_PREFIX -> inside(DATA_DIRS)
            PORTABLE_FILES_PREFIX -> encrypted && inside(PORTABLE_FILES)
            PRIVATE_PREFIX -> encrypted && inside(PORTABLE_PRIVATE)
            HOME_PREFIX -> encrypted && inside(HOME_ENTRIES)
            else -> false
        }
    }

    private fun applyFullRestore(
        staging: File, prefs: JSONObject, portable: JSONObject, keys: JSONObject,
        previousPrefs: JSONObject, files: Int, done: Long,
    ): BackupSummary {
        val projectIds = projects(prefs).map { it.optString("id") }
        if (projectIds.any { it.isBlank() || !isSafeId(it) || it in SCRATCH_WORKSPACES } ||
            projectIds.size != projectIds.toSet().size) throw InvalidBackupException("Invalid project identities")
        val pendingHome = File(filesDir, PENDING_HOME_DIR)
        val moves = buildList {
            fun append(source: File, base: File, path: String) {
                if (!source.exists()) return
                val target = File(base, path)
                if (!target.canonicalFile.toPath().startsWith(base.canonicalFile.toPath()) ||
                    target.exists() && !(target.isDirectory && target.list()?.isEmpty() == true && source.isDirectory)) {
                    throw FullRestoreRequiresEmptyInstallException()
                }
                add(source to target)
            }
            DATA_DIRS.forEach { path -> append(File(staging, "$FILES_PREFIX/$path"), filesDir, path) }
            PORTABLE_FILES.forEach { path -> append(File(staging, "$PORTABLE_FILES_PREFIX/$path"), filesDir, path) }
            privateDir?.let { base ->
                PORTABLE_PRIVATE.forEach { path -> append(File(staging, "$PRIVATE_PREFIX/$path"), base, path) }
            }
            append(File(staging, HOME_PREFIX), filesDir, PENDING_HOME_DIR)
        }
        val previousPortable = stores.exportPortableSettings()
        val previousKeys = stores.exportSecrets()
        val installed = mutableListOf<Pair<File, Boolean>>()
        var updatingStores = false
        try {
            moves.forEach { (source, destination) ->
                val wasEmptyDirectory = destination.isDirectory
                if (wasEmptyDirectory) check(destination.delete()) { "Could not prepare empty restore directory" }
                installed += destination to wasEmptyDirectory
                destination.parentFile?.mkdirs()
                check(source.renameTo(destination)) { "Could not restore portable data" }
            }
            updatingStores = true
            stores.importPortableSettings(portable)
            stores.importSecrets(keys)
            stores.importPrefs(prefs)
            File(staging, RUN_HISTORY).takeIf(File::isFile)?.let(stores::restoreRunHistory)
        } catch (error: Exception) {
            if (updatingStores) {
                runCatching { stores.importPrefs(previousPrefs) }.exceptionOrNull()?.let(error::addSuppressed)
                runCatching { stores.importPortableSettings(previousPortable) }.exceptionOrNull()?.let(error::addSuppressed)
                runCatching { stores.importSecrets(previousKeys) }.exceptionOrNull()?.let(error::addSuppressed)
            }
            installed.asReversed().forEach { (target, wasEmptyDirectory) ->
                target.deleteRecursively()
                if (wasEmptyDirectory) target.mkdirs()
            }
            throw error
        }
        // Leave account files staged when the runtime isn't available yet.
        val homePending = pendingHome.isDirectory && !runCatching { applyPendingHome(filesDir) }.getOrDefault(false)
        return BackupSummary(projectIds.size, files, done, includesSecrets = true, homePending = homePending, fullSnapshot = true)
    }

    private fun walk(
        root: File,
        prefix: String,
        items: MutableList<Item>,
        directories: MutableList<String>,
        checkCancelled: () -> Unit,
        includeDirectory: (File) -> Boolean,
    ) {
        root.walkTopDown()
            .onEnter { dir -> !Files.isSymbolicLink(dir.toPath()) && dir.name != ".signing" && (dir == root || includeDirectory(dir)) }
            .onFail { _, error -> throw error }
            .forEach { file ->
                checkCancelled()
                if (Files.isSymbolicLink(file.toPath())) return@forEach
                val relative = file.relativeTo(root).invariantSeparatorsPath
                val name = if (relative.isEmpty()) prefix else "$prefix/$relative"
                when {
                    file.isDirectory -> directories += name
                    file.isFile -> items += Item(name, file)
                }
            }
    }

    private fun projectCount(prefs: JSONObject): Int = projects(prefs).size

    private fun ZipOutputStream.putJson(name: String, value: JSONObject) {
        putNextEntry(ZipEntry(name))
        val bytes = value.toString().toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_JSON_BYTES) throw InvalidBackupException("Backup settings exceed importer capacity")
        write(bytes)
        closeEntry()
    }

    private fun ZipInputStream.readJson(): JSONObject {
        val bytes = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            bytes.write(buffer, 0, count)
            if (bytes.size() > MAX_JSON_BYTES) throw InvalidBackupException("Backup file is damaged")
        }
        return JSONObject(bytes.toString(Charsets.UTF_8.name()))
    }

    private fun copy(input: InputStream, output: OutputStream, checkCancelled: () -> Unit, onBytes: (Int) -> Unit) {
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
            onBytes(count)
            checkCancelled()
        }
    }

    companion object {
        private const val MANIFEST = "manifest.json"
        private const val PREFS = "prefs.json"
        private const val SECRETS = "secrets.json"
        private const val FINISH = "meta/finish.json"
        private const val FILES_PREFIX = "files"
        private const val HOME_PREFIX = "home"
        private const val PORTABLE_SETTINGS = "portable-settings.json"
        private const val RUN_HISTORY = "agent-history.ndjson"
        private const val PORTABLE_FILES_PREFIX = "portable"
        private const val PRIVATE_PREFIX = "private"
        private val PORTABLE_FILES = listOf("skills", "skill-status", "agent-runs", "agent-context",
            ".orqen/work", "task-checkpoints", "checkpoints", "browser-session.json")
        private val PORTABLE_PRIVATE = listOf("central-memory", "voice-calls")
        private const val STAGING_DIR = "restore-staging"
        private const val PENDING_HOME_DIR = "restore-pending/home"
        private const val RUNTIME_HOME = "runtime/ubuntu/root"
        private const val MAX_JSON_BYTES = 64L * 1024 * 1024
        private const val COPY_BUFFER_BYTES = 64 * 1024

        /** App-private folders holding the user's work. */
        val DATA_DIRS = listOf("workspaces", "chats", "terminal-history", "android-builds")

        /** Temporary agent/login sandboxes under workspaces/ that are recreated on demand. */
        private val SCRATCH_WORKSPACES = setOf("github-auth", "antigravity-auth", "antigravity-models")

        /** Linux logins and personal config under /root, restored onto a freshly installed runtime. */
        val HOME_ENTRIES = listOf(
            ".config/gh",
            ".gitconfig",
            ".git-credentials",
            ".ssh",
            ".claude",
            ".claude.json",
            ".gemini/antigravity-cli/antigravity-oauth-token",
            ".bashrc",
            ".profile",
            ".npmrc",
        )
        private val HOME_SKIPPED_DIRECTORIES = setOf("cache", "debug", "statsig", "shell-snapshots", "ide", "downloads")

        /**
         * Folders a build or package manager recreates. Ambiguous names only count when the
         * project file that produces them sits next to them, so a hand-written `build/` survives.
         */
        fun isRegenerable(dir: File): Boolean {
            val parent = dir.parentFile ?: return false
            fun besides(vararg names: String) = names.any { File(parent, it).exists() }
            return when (dir.name) {
                "node_modules", ".gradle", "__pycache__", ".next", ".nuxt", ".dart_tool", ".pytest_cache",
                ".mypy_cache", ".turbo", ".parcel-cache", ".cxx", ".kotlin", ".svelte-kit" -> true
                ".venv", "venv", "env" -> File(dir, "pyvenv.cfg").exists()
                "build" -> besides("build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts", "pubspec.yaml")
                "dist", ".cache" -> besides("package.json")
                "target" -> besides("Cargo.toml", "pom.xml")
                else -> false
            }
        }

        /**
         * Copies restored Linux login files into /root once the runtime exists.
         * Returns false while they are still waiting for runtime setup.
         */
        fun applyPendingHome(filesDir: File): Boolean {
            val pending = File(filesDir, PENDING_HOME_DIR)
            if (!pending.isDirectory) return true
            val home = File(filesDir, RUNTIME_HOME)
            if (!home.isDirectory) return false
            pending.walkTopDown().forEach { source ->
                val target = File(home, source.relativeTo(pending).path)
                if (source.isDirectory) {
                    target.mkdirs()
                    target.setOwnerOnly(directory = true)
                } else {
                    target.parentFile?.mkdirs()
                    source.copyTo(target, overwrite = true)
                    val executable = source.canExecute()
                    target.setOwnerOnly(directory = false)
                    if (executable) target.setExecutable(true, true)
                    target.setLastModified(source.lastModified())
                }
            }
            pending.parentFile?.deleteRecursively()
            return true
        }

        private fun File.setOwnerOnly(directory: Boolean) {
            setReadable(false, false)
            setReadable(true, true)
            setWritable(false, false)
            setWritable(true, true)
            setExecutable(false, false)
            if (directory) setExecutable(true, true)
        }
    }
}
