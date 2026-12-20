package com.orqen.harness.cloud

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import kotlinx.coroutines.CancellationException
import java.io.File
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate

/** Offline signing never passes private material to Gradle, a provider, or Git. */
internal class LocalProjectApkSigning(private val context: Context) {
    private fun vault(projectId: String, pkg: String) = SigningKeyVault(context, "local-v1:$projectId:$pkg")

    private val pins = context.getSharedPreferences("local-project-signing-pins", Context.MODE_PRIVATE)
    fun pinnedPackage(projectId: String): String? = pins.getString(projectId, null)
    fun configured(projectId: String, pkg: String): Boolean =
        pinnedPackage(projectId) == pkg && vault(projectId, pkg).exists

    @Suppress("DEPRECATION")
    fun importOriginal(
        projectId: String, pkg: String, uri: Uri, selectedAlias: String,
        password: CharArray, keyPassword: CharArray?, fingerprint: String, stillBound: () -> Boolean,
    ): SigningImportResult = synchronized(lock) {
        try {
            val expected = fingerprint.replace(":", "").filterNot(Char::isWhitespace).lowercase()
            require(uri.scheme == "content" && expected.matches(Regex("[a-f0-9]{64}")))
            val installed = try {
                context.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners.orEmpty().map { sha256(it.toByteArray()) }.toSet()
            } catch (_: PackageManager.NameNotFoundException) { null }
            require(installed == null || installed == setOf(expected))
            val store = vault(projectId, pkg)
            val pinned = pinnedPackage(projectId)
            if (pinned != null && pinned != pkg) return@synchronized SigningImportResult.Blocked("A different local package is already pinned. It was not replaced.")
            val input = requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytesBoundedForSigning() }
            try {
                val key = normalizeImportedSigningKey(input, selectedAlias, password, keyPassword, expected)
                try {
                    require(stillBound())
                    if (store.exists) {
                        require(pinned == pkg)
                        val existing = store.loadExisting()
                        try {
                            if (!existing.fingerprint.equals(key.fingerprint, true)) {
                                return@synchronized SigningImportResult.Blocked("A different local key is already saved. It was not replaced.")
                            }
                            // A repeat import of the same key can now configure a linked repo.
                            return@synchronized SigningImportResult.Saved(existing.fingerprint)
                        } finally {
                            existing.password.fill(0)
                            existing.store.fill(0)
                        }
                    }
                    // Reserve the public package binding first. If interrupted, a missing key
                    // fails closed; never fall back to the debug certificate.
                    check(pins.edit().putString(projectId, pkg).commit())
                    try {
                        store.saveNew(key)
                    } catch (failure: Exception) {
                        if (!store.exists) pins.edit().remove(projectId).commit()
                        throw failure
                    }
                    SigningImportResult.Saved(key.fingerprint)
                } finally {
                    key.password.fill(0)
                    key.store.fill(0)
                }
            } finally { input.fill(0) }
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) {
            SigningImportResult.Blocked("Could not save the original signing key. Verify the installed fingerprint, alias and passwords.")
        } finally {
            password.fill('\u0000')
            keyPassword?.fill('\u0000')
        }
    }

    @Suppress("DEPRECATION")
    fun sign(projectId: String, pkg: String, workspace: File, apk: File): File = synchronized(lock) {
        val pinned = pinnedPackage(projectId) ?: return@synchronized apk
        check(pinned == pkg) { "The local APK does not match the imported key’s package." }
        val vault = vault(projectId, pinned)
        try {
            val root = workspace.canonicalFile.toPath()
            val input = apk.canonicalFile
            check(input.isFile && input.toPath().startsWith(root))
            check(context.packageManager.getPackageArchiveInfo(input.path, 0)?.packageName == pkg)
            val material = vault.loadExisting()
            val password = material.password.decodeToString().toCharArray()
            try {
                val key = KeyStore.getInstance("PKCS12").apply { load(material.store.inputStream(), password) }
                val chain = key.getCertificateChain(alias).map { it as X509Certificate }
                val signer = ApkSigner.SignerConfig.Builder(alias, key.getKey(alias, password) as PrivateKey, chain).build()
                val output = File.createTempFile(".orqen-signed-", ".apk", input.parentFile)
                try {
                    ApkSigner.Builder(listOf(signer)).setInputApk(input).setOutputApk(output).build().sign()
                    val verified = ApkVerifier.Builder(output).build().verify()
                    check(verified.isVerified && verified.signerCertificates.map { sha256(it.encoded) } == listOf(material.fingerprint))
                    check(context.packageManager.getPackageArchiveInfo(output.path, 0)?.packageName == pkg)
                    check(output.renameTo(input))
                } finally { output.delete() }
            } finally {
                material.password.fill(0)
                material.store.fill(0)
                password.fill('\u0000')
            }
            input
        } catch (_: Exception) {
            error("Local APK was not published: could not verify the original signing key and package.")
        }
    }

    private companion object { val lock = Any() }
}
