package com.orqen.harness.cloud

import org.bouncycastle.crypto.digests.Blake2bDigest
import org.bouncycastle.crypto.engines.Salsa20Engine
import org.bouncycastle.crypto.engines.XSalsa20Engine
import org.bouncycastle.crypto.macs.Poly1305
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.ParametersWithIV
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.bouncycastle.util.Pack
import java.security.SecureRandom

/** GitHub Actions secrets use libsodium crypto_box_seal, not a generic X25519 envelope. */
internal object GitHubSealedBox {
    fun seal(publicKey: ByteArray, message: ByteArray, random: SecureRandom = SecureRandom()): ByteArray {
        require(publicKey.size == 32)
        val ephemeral = X25519PrivateKeyParameters(random)
        val epk = ephemeral.generatePublicKey().encoded
        val nonce = ByteArray(24)
        Blake2bDigest(192).apply {
            update(epk, 0, epk.size)
            update(publicKey, 0, publicKey.size)
            doFinal(nonce, 0)
        }
        val shared = ByteArray(32)
        val subkey = ByteArray(32)
        val macKey = ByteArray(32)
        val input = IntArray(16)
        val output = IntArray(16)
        try {
            ephemeral.generateSecret(X25519PublicKeyParameters(publicKey, 0), shared, 0)
            // crypto_box_beforenm: HSalsa20(shared secret, all-zero 16-byte input).
            val sigma = "expand 32-byte k".encodeToByteArray()
            intArrayOf(0, 5, 10, 15).forEachIndexed { i, p -> input[p] = Pack.littleEndianToInt(sigma, i * 4) }
            for (i in 0..3) {
                input[1 + i] = Pack.littleEndianToInt(shared, i * 4)
                input[11 + i] = Pack.littleEndianToInt(shared, 16 + i * 4)
            }
            Salsa20Engine.salsaCore(20, input, output)
            intArrayOf(0, 5, 10, 15, 6, 7, 8, 9).forEachIndexed { i, p ->
                Pack.intToLittleEndian(output[p] - input[p], subkey, i * 4)
            }
            val cipher = XSalsa20Engine().apply { init(true, ParametersWithIV(KeyParameter(subkey), nonce)) }
            cipher.processBytes(macKey, 0, macKey.size, macKey, 0)
            val box = ByteArray(32 + 16 + message.size)
            epk.copyInto(box)
            cipher.processBytes(message, 0, message.size, box, 48)
            Poly1305().apply {
                init(KeyParameter(macKey))
                update(box, 48, message.size)
                doFinal(box, 32)
            }
            return box
        } finally {
            shared.fill(0)
            subkey.fill(0)
            macKey.fill(0)
            input.fill(0)
            output.fill(0)
        }
    }
}
