@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package com.sedsoftware.tackle.push

import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECFieldFp
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.io.encoding.Base64

// Avoid a generated toString with key material.
@kotlinx.serialization.Serializable
internal class WebPushKeys(val p256dh: String, val auth: String, val privateKey: String)

internal object WebPushCrypto {
    // AlgorithmParameters("EC") requires API 26. Get the provider's named curve from a public key on 24+.
    private val parameters by lazy { (keyPair().public as ECPublicKey).params }

    fun generate(): WebPushKeys {
        val pair = keyPair()
        val point = (pair.public as ECPublicKey).w
        val publicKey = byteArrayOf(4) + point.affineX.fixedWidth() + point.affineY.fixedWidth()
        return WebPushKeys(
            p256dh = publicKey.encoded(),
            auth = ByteArray(16).also(SecureRandom()::nextBytes).encoded(),
            privateKey = (pair.private as ECPrivateKey).s.fixedWidth().encoded(),
        )
    }

    // Gate on the active installation before calling. Never return unfiltered text, URLs or access tokens.
    fun verify(keys: WebPushKeys, data: Map<String, String>): Boolean = try {
        require(data["kind"] == "webpush")
        val body = data.getValue("ciphertext")
        require(body.length in 1..4096 && '=' !in body)
        val bytes = body.decoded()
        when (data["encoding"]) {
            "aes128gcm" -> verifyStandard(keys, bytes)
            "aesgcm" -> verifyLegacy(keys, bytes, data)
            else -> false
        }
    } catch (_: Exception) {
        // Reject malformed envelopes, provider failures and authentication errors without logging input.
        false
    }

    // RFC 8291 §§3–4. One RFC 8188 record with the sender key in the body.
    private fun verifyStandard(keys: WebPushKeys, body: ByteArray): Boolean {
        val buffer = ByteBuffer.wrap(body)
        val salt = ByteArray(16).also { buffer.get(it) }
        val recordSize = buffer.int.toLong() and 0xffffffffL
        require(buffer.get().toInt() == 65)
        val sender = ByteArray(65).also { buffer.get(it) }
        require(buffer.remaining() in 17..recordSize)
        val record = ByteArray(buffer.remaining()).also { buffer.get(it) }
        val info = "WebPush: info\u0000".encodeToByteArray() + keys.p256dh.decoded() + sender
        val secret = derive(keys, sender, salt, info)
        val plaintext = decrypt(secret, "aes128gcm", byteArrayOf(), record)
        return try {
            plaintext.lastOrNull { it.toInt() != 0 }?.toInt() == 2
        } finally {
            plaintext.fill(0)
        }
    }

    // draft-ietf-webpush-encryption-04 §3. Header parameters may be quoted.
    private fun verifyLegacy(keys: WebPushKeys, body: ByteArray, data: Map<String, String>): Boolean {
        val salt = data.getValue("encryption").parameter("salt")
        val sender = data.getValue("crypto_key").parameter("dh")
        val secret = derive(keys, sender, salt, "Content-Encoding: auth\u0000".encodeToByteArray())
        val length = byteArrayOf(0, 65)
        val context = "P-256\u0000".encodeToByteArray() + length + keys.p256dh.decoded() + length + sender
        val plaintext = decrypt(secret, "aesgcm", context, body)
        return try {
            val padding = ByteBuffer.wrap(plaintext).short.toInt() and 0xffff
            padding <= plaintext.size - 2 && (2 until 2 + padding).all { plaintext[it].toInt() == 0 }
        } finally {
            plaintext.fill(0)
        }
    }

    private fun derive(keys: WebPushKeys, sender: ByteArray, salt: ByteArray, info: ByteArray): ByteArray {
        val auth = keys.auth.decoded()
        require(auth.size == 16 && salt.size == 16)
        val factory = KeyFactory.getInstance("EC")
        val remote = factory.generatePublic(ECPublicKeySpec(validatedPoint(sender), parameters))
        val local = factory.generatePrivate(ECPrivateKeySpec(BigInteger(1, keys.privateKey.decoded()), parameters))
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(local)
        agreement.doPhase(remote, true)
        // HKDF-SHA256. All expansions here fit in the first block (counter 1).
        val combined = hmac(auth, agreement.generateSecret())
        return hmac(salt, hmac(combined, info + 1.toByte()))
    }

    private fun decrypt(secret: ByteArray, encoding: String, context: ByteArray, record: ByteArray): ByteArray {
        fun expand(label: String, size: Int): ByteArray {
            val info = "Content-Encoding: $label\u0000".encodeToByteArray() + context
            return hmac(secret, info + 1.toByte()).copyOf(size)
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val key = SecretKeySpec(expand(encoding, 16), "AES")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, expand("nonce", 12)))
        return cipher.doFinal(record)
    }

    private fun hmac(key: ByteArray, input: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, algorithm))
            doFinal(input)
        }

    // RFC 8291 §7. Validate the untrusted uncompressed P-256 point before ECDH on every provider.
    private fun validatedPoint(bytes: ByteArray): ECPoint {
        require(bytes.size == 65 && bytes.first().toInt() == 4)
        val x = BigInteger(1, bytes.copyOfRange(1, 33))
        val y = BigInteger(1, bytes.copyOfRange(33, 65))
        val curve = parameters.curve
        val prime = (curve.field as ECFieldFp).p
        require(x < prime && y < prime)
        require(y.pow(2).mod(prime) == (x.pow(3) + curve.a * x + curve.b).mod(prime))
        return ECPoint(x, y)
    }

    private fun keyPair() = KeyPairGenerator.getInstance("EC").run {
        initialize(ECGenParameterSpec("secp256r1"))
        generateKeyPair()
    }

    private fun BigInteger.fixedWidth(): ByteArray {
        val bytes = toByteArray()
        val count = minOf(bytes.size, 32)
        return bytes.copyInto(ByteArray(32), 32 - count, bytes.size - count)
    }

    private fun String.parameter(name: String): ByteArray = split(';', ',')
        .single { it.substringBefore('=').trim().equals(name, ignoreCase = true) }
        .substringAfter('=').trim().removeSurrounding("\"").decoded()

    private fun ByteArray.encoded(): String = Base64.UrlSafe.encode(this).trimEnd('=')

    private fun String.decoded(): ByteArray = Base64.UrlSafe.decode(padEnd((length + 3) / 4 * 4, '='))
}
