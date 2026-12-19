package com.orqen.harness.runtime

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.RandomAccessFile
import java.io.IOException
import java.net.URL
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.FileVisitResult
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Uses the installed ARM64 Linux runtime to prepare a game; the Android Godot
 * debug library renders the resulting pack. No repository or CI is involved. */
internal object LocalGodotRunner {
    const val VERSION = "4.7.2"
    private const val ZIP = "Godot_v4.7.2-stable_linux.arm64.zip"
    private const val HASH = "5dd0d86405cf7e8adf79fb6377b38ba682a2846cb378ffe5364f38c01ad29b9d"
    private const val EDITOR = "/opt/orqen-godot/godot"
    private val lock = Mutex()
    private const val LOG_LIMIT = 4_000_000L
    private val skipDirs = setOf(".git", ".godot", ".orqen", ".github", ".ai", "node_modules", "android", "export", "build")
    private val skipExtensions = setOf("apk", "aab", "jks", "keystore", "p12", "pfx", "pem", "key", "pck", "gdextension", "so", "dll", "dylib", "aar")
    private val errorPattern = Regex("(?im)^\\s*(SCRIPT ERROR:|ERROR:)|Parse Error")
    private fun editor(context: Context) = File(RuntimeInstaller(context).installedRuntime().rootfs, EDITOR.removePrefix("/"))
    private fun editorInstalled(context: Context): Boolean =
        runCatching { Files.isRegularFile(editor(context).toPath(), NOFOLLOW_LINKS) && editor(context).canExecute() }.getOrDefault(false)

    internal fun hasFontSupport(rootfs: File): Boolean =
        // Ubuntu ARM64 package paths. The editor alone is not an installation.
        File(rootfs, "usr/lib/aarch64-linux-gnu/libfontconfig.so.1").isFile &&
            File(rootfs, "etc/fonts/fonts.conf").isFile &&
            File(rootfs, "usr/share/fonts/truetype/dejavu/DejaVuSans.ttf").isFile

    fun installed(context: Context): Boolean = editorInstalled(context) &&
        runCatching { hasFontSupport(RuntimeInstaller(context).installedRuntime().rootfs) }.getOrDefault(false)

    private const val FONT_SETUP = "Godot needs Linux font support (libfontconfig.so.1). Open the game icon and install or repair local Godot. Do not change the game for this runtime issue."
    private val missingFontLibrary = Regex("""(?im)libfontconfig\.so\.1[^\r\n]*(?:cannot open shared object file|not found|No such file)""")

    internal fun localFailure(root: Path, stage: String, log: String, engineStarted: Boolean): GodotVerificationResult {
        val dependency = missingFontLibrary.containsMatchIn(log)
        val locations = ManagedGodotVerification.diagnose(root, log)
        val reason = when {
            dependency -> FONT_SETUP
            locations.isNotEmpty() -> locations.joinToString("\n")
            "exceeded the log limit" in log -> "Godot stopped after exceeding the output limit."
            "Godot timed out" in log -> "Godot timed out. Check startup or import work before retrying."
            !engineStarted -> "Godot did not start in the local Linux runtime. Check the game panel and runtime setup."
            else -> "Godot reported an error without a project file and line. See the latest headless log in the game panel before editing."
        }
        return GodotVerificationResult("$stage: $reason",
            runtime = if (engineStarted && !dependency) GodotRuntimeEvidence.RUNTIME_TEST_FAILED else GodotRuntimeEvidence.RUNTIME_NOT_VERIFIED,
            waitFor = if (dependency || !engineStarted) GodotExternalDependency.LOCAL_ENGINE else null)
    }

    suspend fun install(context: Context, progress: (String) -> Unit) = withContext(Dispatchers.IO) {
        lock.withLock {
            val installer = RuntimeInstaller(context)
            check(installer.isInstalled()) { "Install the Orqen Linux runtime first." }
            if (!hasFontSupport(installer.installedRuntime().rootfs)) {
                progress("Installing Godot Linux font support…")
                installer.installGodotFontSupport { update ->
                    if (update.message.isNotBlank()) progress(update.message)
                }
                check(hasFontSupport(installer.installedRuntime().rootfs)) { FONT_SETUP }
            }
            if (editorInstalled(context)) return@withLock
            val target = editor(context)
            target.parentFile!!.mkdirs()
            val archive = File.createTempFile("godot-editor-", ".zip", context.cacheDir)
            val pending = File(target.parentFile, "godot.pending")
            try {
                progress("Downloading Godot $VERSION (77 MB)…")
                val connection = URL("https://github.com/godotengine/godot-builds/releases/download/$VERSION-stable/$ZIP").openConnection()
                connection.connectTimeout = 20_000
                connection.readTimeout = 30_000
                val digest = MessageDigest.getInstance("SHA-256")
                connection.getInputStream().use { input -> archive.outputStream().use { output ->
                    val buffer = ByteArray(128 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        check(total <= 100_000_000L) { "Unexpected Godot download size." }
                        digest.update(buffer, 0, n); output.write(buffer, 0, n)
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    }
                } }
                check(digest.digest().hex() == HASH) { "Godot download checksum mismatch." }
                progress("Installing verified Godot editor…")
                ZipFile(archive).use { zip ->
                    val entries = zip.entries().asSequence().filter { !it.isDirectory && it.name.substringAfterLast('/') == ZIP.removeSuffix(".zip") }.toList()
                    val entry = entries.single()
                    check(entry.size in 1..400_000_000L)
                    zip.getInputStream(entry).use { input -> pending.outputStream().use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var left = entry.size
                        while (left > 0) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                            check(read > 0) { "Incomplete Godot executable." }
                            output.write(buffer, 0, read)
                            left -= read
                        }
                        check(input.read() == -1) { "Invalid Godot executable size." }
                    } }
                }
                check(pending.setExecutable(true, false) && pending.renameTo(target)) { "Could not install Godot executable." }
            } finally { archive.delete(); pending.delete() }
        }
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    /** Only copy regular files, no links, credentials, old imports or export artifacts. */
    internal fun snapshot(root: File, destination: File? = null, checkpoint: () -> Unit = {}): String {
        require(Files.isDirectory(root.toPath(), NOFOLLOW_LINKS))
        require(destination == null || (!destination.canonicalFile.toPath().startsWith(root.canonicalFile.toPath()) && destination.list()?.isEmpty() == true))
        var entries = 0
        val md = MessageDigest.getInstance("SHA-256")
        var total = 0L
        var count = 0
        fun visit(dir: File, relative: String, depth: Int = 0) {
            check(depth <= 64) { "Local preview directory nesting limit exceeded." }
            for (file in requireNotNull(dir.listFiles()).sortedBy { it.name }) {
                checkpoint()
                check(++entries <= 50_000) { "Too many entries for local preview." }
                if (Files.isSymbolicLink(file.toPath()) || ProtectedProjectPath.isProtected(file.name)) continue
                val path = if (relative.isEmpty()) file.name else "$relative/${file.name}"
                if (file.isDirectory) {
                    if (file.name !in skipDirs) visit(file, path, depth + 1)
                } else if (file.isFile && file.name !in setOf("export_presets.cfg", "export_credentials.cfg") &&
                    !file.name.startsWith(".env") && file.extension.lowercase() !in skipExtensions) {
                    check(++count <= 25_000) { "Too many files for local preview." }
                    md.update(path.toByteArray()); md.update(0.toByte())
                    md.update(file.length().toString().toByteArray()); md.update(0.toByte())
                    val out = destination?.let { File(it, path).apply { parentFile!!.mkdirs() }.outputStream() }
                    try { Files.newInputStream(file.toPath(), NOFOLLOW_LINKS).use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            checkpoint()
                            val n = input.read(buffer); if (n < 0) break
                            total += n; check(total <= 1_500_000_000L) { "Local preview is limited to 1.5 GB of source assets." }
                            md.update(buffer, 0, n); out?.write(buffer, 0, n)
                        }
                    } } finally { out?.close() }
                }
            }
        }
        visit(root, "")
        return md.digest().hex()
    }

    private data class Check(val ok: Boolean, val log: String) {
        val engineStarted get() = log.lineSequence().any { it.startsWith("Godot Engine v") }
    }
    private suspend fun run(context: Context, workspace: File, args: List<String>, timeout: Long): Check {
        val installer = RuntimeInstaller(context)
        val runtime = installer.installedRuntime()
        val log = File.createTempFile("local-godot-", ".log", context.cacheDir)
        val home = stage(context)
        val environment = mapOf(
            "HOME" to "/tmp/orqen-godot-home",
            "XDG_CONFIG_HOME" to "/tmp/orqen-godot-home/config",
            "XDG_DATA_HOME" to "/tmp/orqen-godot-home/data",
            "XDG_CACHE_HOME" to "/tmp/orqen-godot-home/cache",
        )
        listOf("config", "data", "cache").forEach { File(home, it).mkdir() }
        val process = try {
            installer.process(runtime.proot, runtime.rootfs, workspace, environment, listOf(EDITOR) + args,
                outputFile = log, prepareAgentWorkspace = false, bindAgentBridge = false,
                extraBinds = listOf(home to "/tmp/orqen-godot-home"))
        } catch (error: Throwable) { log.delete(); deleteDisposableTree(home); throw error }
        try {
            process.outputStream.close()
            val exit = withTimeoutOrNull(timeout) {
                while (process.isAlive) {
                    if (log.length() > LOG_LIMIT) return@withTimeoutOrNull null
                    delay(150)
                }
                process.exitValue()
            }
            val output = log.inputStream().use { input ->
                val buffer = ByteArray(minOf(log.length(), LOG_LIMIT).toInt())
                var offset = 0
                while (offset < buffer.size) { val n = input.read(buffer, offset, buffer.size - offset); if (n < 0) break; offset += n }
                String(buffer, 0, offset, Charsets.UTF_8)
            }
            val versionOk = output.lineSequence().any { it.startsWith("Godot Engine v$VERSION.stable.") }
            val detail = when {
                log.length() > LOG_LIMIT -> "\nGodot exceeded the log limit."
                exit == null -> "\nGodot timed out."
                !versionOk && exit == 0 -> "\nGodot $VERSION version banner was not observed."
                else -> "\nExit code: $exit"
            }
            return Check(exit == 0 && versionOk && log.length() <= LOG_LIMIT && !errorPattern.containsMatchIn(output), output + detail)
        } finally { if (process.isAlive) process.destroyForcibly(); log.delete(); deleteDisposableTree(home) }
    }

    internal fun readPreviewLog(log: File): String? {
        if (!Files.isRegularFile(log.toPath(), NOFOLLOW_LINKS)) return null
        return RandomAccessFile(log, "r").use { input ->
            val size = input.length()
            input.seek((size - 100_000).coerceAtLeast(0))
            val buffer = ByteArray(minOf(size, 100_000).toInt())
            var length = 0
            while (length < buffer.size) {
                val read = input.read(buffer, length, buffer.size - length)
                if (read < 0) break
                length += read
            }
            redactPersistedText(String(buffer, 0, length, Charsets.UTF_8).takeLast(6000), 6000)
        }
    }

    internal fun deleteDisposableTree(root: File) {
        // Project scripts can create links in the disposable tree. Never traverse them.
        runCatching {
            Files.walkFileTree(root.toPath(), object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    Files.deleteIfExists(file)
                    return FileVisitResult.CONTINUE
                }
                override fun postVisitDirectory(dir: Path, error: IOException?): FileVisitResult {
                    if (error == null) Files.deleteIfExists(dir)
                    return FileVisitResult.CONTINUE
                }
            })
        }
    }

    private fun stage(context: Context) = Files.createTempDirectory(context.cacheDir.toPath(), "godot-stage-").toFile()
    private fun available(context: Context) = RuntimeInstaller(context).isInstalled() && installed(context)

    suspend fun verify(
        context: Context, root: File, onFailedLog: (String) -> Unit = {},
    ): GodotVerificationResult = withContext(Dispatchers.IO) {
        lock.withLock {
            val layout = ManagedGodotVerification.inspect(root.toPath())
            if (!layout.structureValid) return@withLock layout
            if (!available(context)) return@withLock layout.copy(waitFor = GodotExternalDependency.LOCAL_ENGINE,
                detail = layout.detail + "\n" + if (editorInstalled(context)) FONT_SETUP else
                    "Headless not verified. Open the game icon and install the local Godot engine first.")
            val dir = stage(context)
            try {
                val job = currentCoroutineContext()
                val hash = snapshot(root, dir, job::ensureActive)
                val imported = run(context, dir, listOf("--headless", "--editor", "--import", "--path", "/workspace"), 180_000)
                val smoke = if (imported.ok) run(context, dir, listOf("--headless", "--path", "/workspace", "--fixed-fps", "60", "--quit-after", "120"), 45_000) else imported
                if (!smoke.ok) {
                    onFailedLog(redactPersistedText(smoke.log.take(3800) + "\n…\n" + smoke.log.takeLast(2100), 6000))
                    val failure = localFailure(root.toPath(), if (imported.ok) "Godot main scene" else "Godot asset import", smoke.log, smoke.engineStarted)
                    return@withLock failure.copy(detail = layout.detail + "\n" + failure.detail, structureValid = true)
                }
                if (snapshot(root, checkpoint = job::ensureActive) != hash) return@withLock layout.copy(detail = layout.detail + "\nWorkspace changed during verification. Run again.")
                layout.copy(runtime = GodotRuntimeEvidence.RUNTIME_TEST_PASSED, localEvidence = "local:$hash",
                    detail = layout.detail + "\nGodot $VERSION local headless import and 120-frame main-scene smoke test passed. Gameplay and Android rendering are not yet verified.")
            } catch (stop: CancellationException) { throw stop }
            catch (_: Exception) { layout.copy(waitFor = GodotExternalDependency.LOCAL_ENGINE,
                detail = layout.detail + "\nLocal Godot could not start. Open the game panel to inspect the setup.") }
            finally { deleteDisposableTree(dir) }
        }
    }

    /** Export only a PCK from a disposable copy. Do not edit user export settings. */
    suspend fun prepare(
        context: Context, root: File, progress: (String) -> Unit, visualProjectKey: String? = null,
    ): File = withContext(Dispatchers.IO) {
        lock.withLock {
            check(available(context)) { "Install the local Godot engine first." }
            check(ManagedGodotVerification.inspect(root.toPath()).structureValid) { "Invalid Godot project or missing main scene." }
            val outputRoot = File(context.filesDir, "godot-previews").apply { mkdirs() }
            // Keep two closed play packs and two closed visual results. Never sweep active packs.
            outputRoot.listFiles()?.filter { dir ->
                Files.isDirectory(dir.toPath(), NOFOLLOW_LINKS) && dir.name.startsWith("preview-") &&
                    Files.isRegularFile(File(dir, "closed").toPath(), NOFOLLOW_LINKS)
            }?.groupBy { File(it, GodotVisualProbe.LAUNCH_MARKER).isFile }?.values?.forEach { group ->
                group.sortedByDescending { File(it, "closed").lastModified() }.drop(2).forEach { deleteDisposableTree(it) }
            }
            check((outputRoot.list()?.size ?: 0) < 12) { "Too many preview files. Remove old preview data before creating another pack." }
            val output = Files.createTempDirectory(outputRoot.toPath(), "preview-").toFile()
            val dir = try { stage(context) } catch (error: Exception) { deleteDisposableTree(output); throw error }
            try {
                progress("Copying game sources…")
                val job = currentCoroutineContext()
                val hash = snapshot(root, dir, job::ensureActive)
                if (visualProjectKey != null) GodotVisualProbe.addToStagedProject(context, dir, output, visualProjectKey)
                File(dir, "export_presets.cfg").writeText("""
                    [preset.0]
                    name="Orqen Local Preview"
                    platform="Android"
                    runnable=true
                    export_filter="all_resources"
                    include_filter="*.json,*.csv,*.txt,*.xml,*.cfg,*.ini,*.yaml,*.yml,*.bin,*.dat"
                    exclude_filter="*.jks,*.keystore,*.pem,*.key,.env,.env.*"
                    export_path=""
                    encrypt_pck=false
                    encrypt_directory=false

                    [preset.0.options]
                    architectures/arm64-v8a=true
                    architectures/armeabi-v7a=false
                    architectures/x86=false
                    architectures/x86_64=false
                    gradle_build/use_gradle_build=false
                """.trimIndent())
                progress("Importing Godot resources…")
                val imported = run(context, dir, listOf("--headless", "--editor", "--import", "--path", "/workspace"), 240_000)
                check(imported.ok) { redactSecrets(imported.log.takeLast(6000)) }
                progress("Creating local game pack…")
                val packed = run(context, dir, listOf("--headless", "--path", "/workspace", "--export-pack", "Orqen Local Preview", "/workspace/.godot/orqen-preview.pck"), 180_000)
                val pack = File(dir, ".godot/orqen-preview.pck")
                check(packed.ok && pack.isFile && pack.length() > 32 && pack.inputStream().use { it.read() == 71 && it.read() == 68 && it.read() == 80 && it.read() == 67 }) { redactSecrets(packed.log.takeLast(6000)) }
                check(snapshot(root, checkpoint = job::ensureActive) == hash) { "Game changed during preparation. Run again." }
                val target = File(output, "game.pck")
                pack.copyTo(target)
                target
            } catch (error: Throwable) { deleteDisposableTree(output); throw error }
            finally { deleteDisposableTree(dir) }
        }
    }
}
