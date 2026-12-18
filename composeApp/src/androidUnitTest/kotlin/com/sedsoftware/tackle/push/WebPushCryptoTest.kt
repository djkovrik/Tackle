package com.sedsoftware.tackle.push

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class WebPushCryptoTest {
    // Public examples only. https://www.rfc-editor.org/rfc/rfc8291#section-5
    internal val standardKeys = WebPushKeys(
        p256dh = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4",
        auth = "BTBZMqHH6r4Tts7J_aSIgg",
        privateKey = "q1dXpw3UpT5VOmu_cf_v6ih07Aems3njxI-JWgLcM94",
    )
    internal val standard = mapOf(
        "kind" to "webpush",
        "encoding" to "aes128gcm",
        "ciphertext" to "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27ml" +
            "mlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPT" +
            "pK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN",
    )

    // https://datatracker.ietf.org/doc/html/draft-ietf-webpush-encryption-04#section-5
    internal val legacyKeys = WebPushKeys(
        p256dh = "BCEkBjzL8Z3C-oi2Q7oE5t2Np-p7osjGLg93qUP0wvqRT21EEWyf0cQDQcakQMqz4hQKYOQ3il2nNZct4HgAUQU",
        auth = "R29vIGdvbyBnJyBqb29iIQ",
        privateKey = "9FWl15_QUQAWDaD3k3l50ZBZQJ4au27F1V4F0uLSD_M",
    )
    internal val legacy = mapOf(
        "kind" to "webpush",
        "encoding" to "aesgcm",
        "encryption" to "salt=\"lngarbyKfMoi9Z75xYXmkg\"",
        "crypto_key" to "dh=\"BNoRDbb84JGm8g5Z5CFxurSqsXWJ11ItfXEWYVLE85Y7CYkDjXsIEc4aqxYaQ1G8BqkXCJ6DPpDrWtdWj_mugHU\"",
        "ciphertext" to "6nqAQUME8hNqw5J3kl8cpVVJylXKYqZOeseZG8UueKpA",
    )

    @Test
    fun generatesFreshUnpaddedKeys() {
        val first = WebPushCrypto.generate()
        val second = WebPushCrypto.generate()
        assertEquals(87, first.p256dh.length)
        assertEquals(43, first.privateKey.length)
        assertEquals(22, first.auth.length)
        assertNotEquals(first.p256dh, second.p256dh)
        assertNotEquals(first.auth, second.auth)
        assertNotEquals(first.privateKey, second.privateKey)
    }

    @Test
    fun authenticatesPublishedSingleRecordVectors() {
        assertTrue(WebPushCrypto.verify(standardKeys, standard))
        assertTrue(WebPushCrypto.verify(legacyKeys, legacy))
        val unquoted = legacy.mapValues { it.value.replace("\"", "") }
        assertTrue(WebPushCrypto.verify(legacyKeys, unquoted + ("encryption" to "rs=4096; salt=lngarbyKfMoi9Z75xYXmkg")))
    }

    @Test
    fun rejectsWrongKeysAndTamperedTags() {
        assertFalse(WebPushCrypto.verify(legacyKeys, standard))
        assertFalse(WebPushCrypto.verify(standardKeys, legacy))
        for ((keys, vector) in listOf(standardKeys to standard, legacyKeys to legacy)) {
            val damaged = vector.getValue("ciphertext").dropLast(2) + "AA"
            assertFalse(WebPushCrypto.verify(keys, vector + ("ciphertext" to damaged)))
        }
    }

    @Test
    fun rejectsIncompleteAmbiguousOrUnknownEnvelopes() {
        assertFalse(WebPushCrypto.verify(legacyKeys, legacy - "crypto_key"))
        assertFalse(WebPushCrypto.verify(legacyKeys, legacy + ("encryption" to "salt=x;salt=y")))
        assertFalse(WebPushCrypto.verify(legacyKeys, legacy + ("crypto_key" to "dh=B" + "A".repeat(86))))
        assertFalse(WebPushCrypto.verify(standardKeys, standard + ("ciphertext" to "AA")))
        assertFalse(WebPushCrypto.verify(standardKeys, standard + ("kind" to "refresh")))
        assertFalse(WebPushCrypto.verify(standardKeys, standard + ("encoding" to "unknown")))
    }
}
