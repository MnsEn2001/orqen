package com.orqen.harness.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Date
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val storeSecret = "PROJECT_APK_KEYSTORE_B64"
private const val passwordSecret = "PROJECT_APK_STORE_PASSWORD"
private const val aliasSecret = "PROJECT_APK_KEY_ALIAS"
private const val keyPasswordSecret = "PROJECT_APK_KEY_PASSWORD"
private const val packageVariable = "PROJECT_APK_PACKAGE"
private const val signerVariable = "PROJECT_APK_SIGNER_SHA256"
internal const val alias = "orqen-project"
private val requiredSigningSecrets = setOf(storeSecret, passwordSecret, aliasSecret)
internal val projectSigningSecretNames = requiredSigningSecrets + keyPasswordSecret
private val digestPattern = Regex("[a-fA-F0-9]{64}")

internal data class GitHubSigningState(val pkg: String?, val signer: String?, val secrets: Set<String>) {
    fun complete(expectedPackage: String): Boolean =
        pkg == expectedPackage && signer?.matches(digestPattern) == true && secrets.containsAll(requiredSigningSecrets)

    fun compatibleWithSaved(expectedPackage: String, saved: String): Boolean =
        (pkg == null || pkg == expectedPackage) &&
            (signer == null || signer.equals(saved, ignoreCase = true)) && keyPasswordSecret !in secrets

    val empty: Boolean get() = pkg == null && signer == null && secrets.isEmpty()
}

sealed interface SigningBootstrapResult {
    data object NotApplicable : SigningBootstrapResult
    data class Ready(val jobId: Long, val fingerprint: String) : SigningBootstrapResult
    data class Blocked(val message: String) : SigningBootstrapResult
}

fun interface ProjectSigningBootstrap {
    fun prepare(
        token: String, repository: ProjectRepository, plan: AndroidBuildPlan,
        run: GitHubWorkflowRun, renderedWorkflow: String,
    ): SigningBootstrapResult
}

internal fun failedSigningJob(jobs: List<GitHubWorkflowJob>): Long? {
    val compiler = jobs.singleOrNull { it.name == "Build APK" } ?: return null
    val signer = jobs.singleOrNull { it.name == "Sign APK with the original project key" } ?: return null
    if (jobs.size != 2 || compiler.conclusion != "success" || signer.conclusion != "failure" || signer.id <= 0) return null
    if (signer.steps.singleOrNull { it.name == AndroidWorkflowTemplate.VERIFY_SIGNING_STEP }?.conclusion != "failure" ||
        signer.steps.singleOrNull { it.name == "Upload APK artifact" }?.conclusion != "skipped") return null
    return signer.id
}

/**
 * Failed first-release builds may produce more than one short-lived signing input. None are
 * distributed APKs, but only ignore an old candidate after independent provenance and signing-job
 * checks. Incomplete lists, duplicates, unrelated artifacts and successful signing all fail closed.
 */
internal fun signingInputsOnly(
    response: JSONObject,
    current: GitHubWorkflowRun,
    historicalInputOnly: (Long, String) -> Boolean,
): Boolean {
    val artifacts = response.optJSONArray("artifacts") ?: return false
    val count = response.optInt("total_count", -1)
    // Bound the potentially expensive per-run proof reads; a truncated history is not proof.
    if (count !in 1..10 || count != artifacts.length()) return false
    val runs = linkedMapOf<Long, String>()
    for (index in 0 until count) {
        val artifact = artifacts.optJSONObject(index) ?: return false
        val source = artifact.optJSONObject("workflow_run") ?: return false
        val id = source.optLong("id")
        val sha = source.optString("head_sha")
        if (id <= 0 || artifact.optString("name") != "signing-input-$id" ||
            !CloudArtifactProof.exactCommit(sha, sha) || runs.put(id, sha) != null) return false
        if (id == current.id && (artifact.optBoolean("expired", true) ||
                !CloudArtifactProof.exactCommit(sha, current.headSha))) return false
    }
    return current.id in runs &&
        runs.all { (id, sha) -> id == current.id || historicalInputOnly(id, sha) }
}

// Preserve byte-for-byte content checks apart from Git's conventional line-ending conversion.
internal fun managedSigningWorkflowMatches(observed: String, expected: String): Boolean =
    observed.replace("\r\n", "\n") == expected.replace("\r\n", "\n")

/** Only operates on the exact, built-in signer; does not let a project script receive the key. */
class AndroidProjectSigningBootstrap(private val context: Context, private val api: GitHubRestApi) : ProjectSigningBootstrap {
    override fun prepare(
        token: String, repository: ProjectRepository, plan: AndroidBuildPlan,
        run: GitHubWorkflowRun, renderedWorkflow: String,
    ): SigningBootstrapResult {
        return synchronized(lock) {
            val pkg = plan.applicationId?.takeIf { it.matches(Regex("[A-Za-z][A-Za-z0-9_]*(?:[.][A-Za-z][A-Za-z0-9_]*)+")) }
                ?: return SigningBootstrapResult.NotApplicable
            try {
                val repo = api.repository(token, repository.fullName) ?: return SigningBootstrapResult.NotApplicable
                if (repo.id <= 0L || !repo.fullName.equals(repository.fullName, true) || !repo.canAdmin ||
                    repo.defaultBranch != repository.defaultBranch) return SigningBootstrapResult.NotApplicable
                val job = failedSigningJob(api.jobsForAttempt(token, repo.fullName, run.id, run.runAttempt))
                    ?: return SigningBootstrapResult.NotApplicable
                val state = api.readSigningState(token, repo.fullName)
                if (!managedSigningWorkflowMatches(
                        api.immutableWorkflow(token, repo.fullName, repository.workflowFile, run.headSha),
                        renderedWorkflow,
                    )) {
                    return SigningBootstrapResult.NotApplicable
                }
                val vault = SigningKeyVault(context, "${repo.id}:$pkg")
                val saved = vault.exists
                if (state.complete(pkg) && !saved) {
                    // This old attempt predated configuration. Use the existing pin; do not create
                    // local material or change secrets for an already-configured repository.
                    return SigningBootstrapResult.Ready(job, requireNotNull(state.signer))
                }
                if (!saved) {
                    val verifiedFirst = repository.firstReleaseRepositoryId == repo.id && repository.firstReleasePackage == pkg
                    if (!state.empty || !verifiedFirst ||
                        installedHere(pkg) || !api.onlyUnpublishedSigningInputs(
                            token, repo.fullName, repository.workflowFile, renderedWorkflow, run,
                        )) {
                        return SigningBootstrapResult.Blocked(
                            "First APK not confirmed. Keep the project's original signing key; no replacement was created.",
                        )
                    }
                }
                if (!saved && candidatePackage(token, repo.fullName, run) != pkg) {
                    return SigningBootstrapResult.Blocked("Could not verify the application ID of the first APK. No key was created.")
                }
                val githubKey = api.signingPublicKey(token, repo.fullName)
                require(githubKey.first.isNotBlank() && githubKey.second.size == 32)
                val material = vault.loadOrCreate()
                try {
                    var live = api.readSigningState(token, repo.fullName)
                    if (!live.compatibleWithSaved(pkg, material.fingerprint) ||
                        (live.signer == null && live.secrets.isNotEmpty())) {
                        return SigningBootstrapResult.Blocked("The repository signing key changed; it was not overwritten.")
                    }
                    if (live.pkg == null) api.createSigningVariable(token, repo.fullName, packageVariable, pkg)
                    if (live.signer == null) api.createSigningVariable(token, repo.fullName, signerVariable, material.fingerprint)
                    val values = listOf(passwordSecret to material.password,
                        aliasSecret to alias.encodeToByteArray(), storeSecret to Base64.getEncoder().encode(material.store))
                    try {
                        for ((name, value) in values) {
                            live = api.readSigningState(token, repo.fullName)
                            require(live.pkg == pkg && live.signer.equals(material.fingerprint, true) &&
                                live.compatibleWithSaved(pkg, material.fingerprint))
                            if (name !in live.secrets) api.putSigningSecret(token, repo.fullName, name, value, githubKey)
                        }
                    } finally {
                        values.forEach { it.second.fill(0) }
                    }
                    val confirmed = api.readSigningState(token, repo.fullName)
                    require(confirmed.complete(pkg) && confirmed.signer.equals(material.fingerprint, true))
                    SigningBootstrapResult.Ready(job, material.fingerprint)
                } finally {
                    material.password.fill(0)
                    material.store.fill(0)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                val github = error as? GitHubApiException
                SigningBootstrapResult.Blocked(
                    if (github?.forbidden == true || github?.unauthorized == true)
                        "GitHub did not allow this account to set Actions Secrets or Variables. No existing key was replaced."
                    else "Could not finish saving project signing settings. Any saved key will be reused when you retry.",
                )
            }
        }
    }

    fun importOriginalKey(
        token: String, repository: ProjectRepository, packageName: String, uri: android.net.Uri,
        selectedAlias: String, storePassword: CharArray, keyPassword: CharArray?, expectedFingerprint: String,
        stillBound: () -> Boolean = { true },
    ): SigningImportResult = synchronized(lock) {
        try {
            require(uri.scheme == "content" && packageName.matches(Regex("[A-Za-z][A-Za-z0-9_]*(?:[.][A-Za-z][A-Za-z0-9_]*)+")))
            val expected = expectedFingerprint.replace(":", "").filterNot(Char::isWhitespace).lowercase()
            require(expected.matches(digestPattern))
            val repo = api.repository(token, repository.fullName)
            require(repo != null && repo.id > 0L && repo.canAdmin &&
                repo.fullName.equals(repository.fullName, true) && repo.defaultBranch == repository.defaultBranch)
            val installedSigners = installedFingerprints(packageName)
            if (installedSigners != null && installedSigners != setOf(expected)) {
                return@synchronized SigningImportResult.Blocked("The fingerprint does not match the installed application on this device.")
            }
            val state = api.readSigningState(token, repo.fullName)
            if ((state.pkg != null && state.pkg != packageName) ||
                (state.signer != null && !state.signer.equals(expected, true)) || state.secrets.isNotEmpty()) {
                return@synchronized SigningImportResult.Blocked("Existing GitHub signing settings were not changed.")
            }
            val vault = SigningKeyVault(context, "${repo.id}:$packageName")
            if (vault.exists) return@synchronized SigningImportResult.Blocked("This project already has a saved signing key. It was not replaced.")
            val source = context.contentResolver.openInputStream(uri)?.use { it.readBytesBoundedForSigning() }
                ?: return@synchronized SigningImportResult.Blocked("Could not open the selected keystore.")
            try {
                val imported = normalizeImportedSigningKey(source, selectedAlias, storePassword, keyPassword, expected)
                try {
                    require(stillBound())
                    vault.saveNew(imported)
                    SigningImportResult.Saved(imported.fingerprint)
                } finally {
                    imported.password.fill(0)
                    imported.store.fill(0)
                }
            } finally { source.fill(0) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            SigningImportResult.Blocked("Could not verify the original key. Check the file format, alias, passwords, certificate SHA-256, and repository access.")
        } finally {
            storePassword.fill('\u0000')
            keyPassword?.fill('\u0000')
        }
    }

    @Suppress("DEPRECATION")
    private fun candidatePackage(token: String, repo: String, run: GitHubWorkflowRun): String? {
        val cap = 512L * 1024L * 1024L
        val artifact = api.artifacts(token, repo, run.id).singleOrNull {
            !it.expired && it.id > 0 && it.name == "signing-input-${run.id}" && it.sizeInBytes in 1..cap
        } ?: return null
        // Build the download URL from the verified repository and artifact ID.
        val zip = File.createTempFile("signing-input-", ".zip", context.cacheDir)
        val apk = File.createTempFile("signing-input-", ".apk", context.cacheDir)
        try {
            if (!api.downloadArtifactToFile(token,
                    "https://api.github.com/repos/$repo/actions/artifacts/${artifact.id}/zip", zip) ||
                zip.length() != artifact.sizeInBytes) return null
            java.util.zip.ZipFile(zip).use { archive ->
                if (archive.size() != 1) return null
                val entry = archive.getEntry("candidate.bin") ?: return null
                if (entry.isDirectory || entry.size !in 1..cap) return null
                archive.getInputStream(entry).use { input ->
                    apk.outputStream().use { output ->
                        val bytes = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val count = input.read(bytes)
                            if (count < 0) break
                            total += count
                            if (total > entry.size || total > cap) return null
                            output.write(bytes, 0, count)
                        }
                        if (total != entry.size) return null
                    }
                }
            }
            return context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)?.packageName
        } finally { zip.delete(); apk.delete() }
    }

    @Suppress("DEPRECATION")
    private fun installedFingerprints(pkg: String): Set<String>? = try {
        val info = context.packageManager.getPackageInfo(pkg, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
        info.signingInfo?.apkContentsSigners.orEmpty().map { sha256(it.toByteArray()) }.toSet()
    } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
        null
    }

    @Suppress("DEPRECATION")
    private fun installedHere(pkg: String): Boolean = try {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
        // Absence alone is never a first-release signal (package visibility can filter it).
        false
    }

    private companion object { val lock = Any() }
}

internal data class ProjectKey(val fingerprint: String, val password: ByteArray, val store: ByteArray)

sealed interface SigningImportResult {
    data class Saved(val fingerprint: String) : SigningImportResult
    data class Blocked(val message: String) : SigningImportResult
}

internal fun normalizeImportedSigningKey(
    source: ByteArray, selectedAlias: String, storePassword: CharArray, keyPassword: CharArray?, fingerprint: String,
): ProjectKey {
    require(source.size in 100..32_000 && selectedAlias.isNotBlank())
    val header = java.nio.ByteBuffer.wrap(source).int
    val input = when {
        header == 0xfeedfeed.toInt() -> KeyStore.getInstance("JKS")
        header == 1 || header == 2 -> KeyStore.getInstance(
            "BKS", org.bouncycastle.jce.provider.BouncyCastleProvider(),
        )
        source[0] == 0x30.toByte() -> KeyStore.getInstance("PKCS12")
        else -> error("Unsupported keystore format")
    }.apply { load(source.inputStream(), storePassword) }
    val privateKey = input.getKey(selectedAlias, keyPassword ?: storePassword) as? java.security.PrivateKey
        ?: error("Not a private-key entry")
    val chain = requireNotNull(input.getCertificateChain(selectedAlias))
    val certificate = chain.first() as java.security.cert.X509Certificate
    val actual = sha256(certificate.encoded)
    require(actual.equals(fingerprint, true))
    val sig = java.security.Signature.getInstance(when (privateKey.algorithm.uppercase()) {
        "RSA" -> "SHA256withRSA"
        "EC" -> "SHA256withECDSA"
        else -> error("Unsupported signing key type")
    })
    val random = SecureRandom()
    val challenge = ByteArray(32).also(random::nextBytes)
    sig.initSign(privateKey)
    sig.update(challenge)
    val proof = sig.sign()
    sig.initVerify(certificate.publicKey)
    sig.update(challenge)
    require(sig.verify(proof))
    val password = Base64.getUrlEncoder().withoutPadding().encode(ByteArray(24).also(random::nextBytes))
    val chars = password.decodeToString().toCharArray()
    try {
        val normalized = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry(alias, privateKey, chars, chain)
        }
        val bytes = ByteArrayOutputStream().apply { normalized.store(this, chars) }.toByteArray()
        require(bytes.size <= 30_000)
        return ProjectKey(actual, password, bytes)
    } catch (failure: Exception) {
        password.fill(0)
        throw failure
    } finally { chars.fill('\u0000') }
}

internal class SigningKeyVault(context: Context, private val scope: String) {
    private val random = SecureRandom()
    private val file = AtomicFile(File(File(context.noBackupFilesDir, "project-signing"), "${sha256(scope.encodeToByteArray())}.key"))
    val exists: Boolean get() = file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()

    fun loadOrCreate(): ProjectKey {
        return loadOrCreate(allowCreate = true)
    }

    fun loadExisting(): ProjectKey = loadOrCreate(allowCreate = false)

    private fun loadOrCreate(allowCreate: Boolean): ProjectKey {
        if (exists) {
            val bytes = file.readFully()
            require(bytes.size in 100..32_000)
            val decoded = Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.DECRYPT_MODE, androidKey(false), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
                updateAAD(scope.encodeToByteArray())
                doFinal(bytes, 12, bytes.size - 12)
            }
            try {
                require(decoded.size > 32)
                val password = decoded.copyOfRange(0, 32)
                val store = decoded.copyOfRange(32, decoded.size)
                val chars = password.decodeToString().toCharArray()
                try {
                    val ks = KeyStore.getInstance("PKCS12").apply { load(store.inputStream(), chars) }
                    require(ks.isKeyEntry(alias))
                    return ProjectKey(sha256(ks.getCertificate(alias).encoded), password, store)
                } finally { chars.fill('\u0000') }
            } finally { decoded.fill(0) }
        }
        check(allowCreate)
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(3072, random) }.generateKeyPair()
        val now = System.currentTimeMillis()
        val name = X500Name("CN=Orqen Project APK")
        val certificate = JcaX509CertificateConverter().getCertificate(
            JcaX509v3CertificateBuilder(name, BigInteger(120, random).setBit(119),
                Date(now - 86_400_000L), Date(now + 31L * 365 * 86_400_000), name, pair.public)
                .build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private)),
        )
        certificate.verify(pair.public)
        val password = Base64.getUrlEncoder().withoutPadding().encode(ByteArray(24).also(random::nextBytes))
        val chars = password.decodeToString().toCharArray()
        val store = try {
            val ks = KeyStore.getInstance("PKCS12").apply {
                load(null, null)
                setKeyEntry(alias, pair.private, chars, arrayOf(certificate))
            }
            ByteArrayOutputStream().apply { ks.store(this, chars) }.toByteArray()
        } finally { chars.fill('\u0000') }
        return ProjectKey(sha256(certificate.encoded), password, store).also(::saveNew)
    }

    fun saveNew(material: ProjectKey) {
        check(!exists)
        val payload = material.password + material.store
        try {
            val encoded = Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.ENCRYPT_MODE, androidKey(true))
                updateAAD(scope.encodeToByteArray())
                check(iv.size == 12)
                iv + doFinal(payload)
            }
            val output = file.startWrite()
            try {
                output.write(encoded)
                file.finishWrite(output)
            } catch (error: Exception) {
                file.failWrite(output)
                throw error
            }
        } finally { payload.fill(0) }
    }

    private fun androidKey(create: Boolean): SecretKey {
        val keyName = "orqen.project.apk.v1"
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(keyName, null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(keyName, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
}

internal fun java.io.InputStream.readBytesBoundedForSigning(): ByteArray {
    val buffer = ByteArray(32_001)
    try {
        var offset = 0
        while (offset < buffer.size) {
            val read = read(buffer, offset, buffer.size - offset)
            if (read <= 0) break
            offset += read
        }
        require(offset <= 32_000)
        return buffer.copyOf(offset)
    } finally { buffer.fill(0) }
}

internal fun sha256(value: ByteArray) = MessageDigest.getInstance("SHA-256").digest(value).joinToString("") { "%02x".format(it) }
