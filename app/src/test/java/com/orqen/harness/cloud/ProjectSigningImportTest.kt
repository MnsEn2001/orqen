package com.orqen.harness.cloud

import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Date
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectSigningImportTest {
    @Test fun retainsCertificateForSelectedPrivateKeyAndRejectsUnmatchedPins() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Name("CN=Disposable Orqen Test")
        val cert = JcaX509CertificateConverter().getCertificate(
            JcaX509v3CertificateBuilder(name, BigInteger.ONE, Date(1), Date(4_000_000_000_000L), name, pair.public)
                .build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private))
        )
        val fingerprint = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            .joinToString("") { "%02x".format(it) }
        for (format in listOf("JKS", "PKCS12", "BKS")) {
            val password = "disposable-only".toCharArray()
            val keyPassword = if (format == "JKS") "different-test-only".toCharArray() else password
            val keyStore = (if (format == "BKS") KeyStore.getInstance(
                format, org.bouncycastle.jce.provider.BouncyCastleProvider(),
            ) else KeyStore.getInstance(format)).apply {
                load(null, null)
                setKeyEntry("chosen", pair.private, keyPassword, arrayOf(cert))
            }
            val source = ByteArrayOutputStream().apply { keyStore.store(this, password) }.toByteArray()
            val normalized = normalizeImportedSigningKey(source, "chosen", password, keyPassword, fingerprint)
            if (format == "BKS") {
                val unsupportedVersion = source.clone().apply { this[3] = 3 }
                assertTrue(runCatching {
                    normalizeImportedSigningKey(unsupportedVersion, "chosen", password, keyPassword, fingerprint)
                }.isFailure)
            }
            assertEquals(fingerprint, normalized.fingerprint)
            val output = KeyStore.getInstance("PKCS12").apply {
                load(normalized.store.inputStream(), normalized.password.decodeToString().toCharArray())
            }
            assertEquals(cert, output.getCertificate("orqen-project"))
            assertTrue(runCatching {
                normalizeImportedSigningKey(source, "chosen", password, keyPassword, "0".repeat(64))
            }.isFailure)
            assertTrue(runCatching {
                normalizeImportedSigningKey(source, "missing", password, keyPassword, fingerprint)
            }.isFailure)
        }
    }
}
