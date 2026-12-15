package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.InviteLink
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/**
 * Der gemeinsame Teil muss genau die Formate der bisherigen Android-App sprechen
 * (sonst könnten bestehende Bands ihre Daten nicht mehr lesen). Testdaten künstlich.
 */
class CompatTest {
    private fun oldB64(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    private fun oldUnb64(s: String) = Base64.getUrlDecoder().decode(s)

    /** So hat die bisherige App verschlüsselt. */
    private fun oldEncrypt(key: String, plain: String): String {
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(oldUnb64(key), "AES"), GCMParameterSpec(128, iv))
        return oldB64(iv + c.doFinal(plain.toByteArray()))
    }

    private fun oldDecrypt(key: String, data: String): String {
        val b = oldUnb64(data)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(oldUnb64(key), "AES"), GCMParameterSpec(128, b, 0, 12))
        return String(c.doFinal(b, 12, b.size - 12))
    }

    @Test
    fun readsAndWritesOldFormat() {
        val key = Crypto.newKey()
        val text = "Testprobe äöü ♪ " + "x".repeat(500)
        assertEquals(text, Crypto.decrypt(key, oldEncrypt(key, text)))
        assertEquals(text, oldDecrypt(key, Crypto.encrypt(key, text)))
    }

    @Test
    fun sameRoomId() {
        val key = Crypto.newKey()
        val old = MessageDigest.getInstance("SHA-256").digest("bandplan-raum:$key".toByteArray())
            .joinToString("") { "%02x".format(it) }
        assertEquals(old, Crypto.roomId(key))
    }

    @Test
    fun sameBase64() {
        repeat(50) { n ->
            val b = ByteArray(n).also(SecureRandom()::nextBytes)
            assertEquals(oldB64(b), Crypto.b64(b))
            assertContentEquals(b, Crypto.unb64(oldB64(b)))
        }
    }

    @Test
    fun sameUrlEncoding() {
        listOf("Die Testband & Co. äöü", "a+b=c?d/e", "Ümlaut ß 🎸", "*.-_~!'()").forEach {
            assertEquals(URLEncoder.encode(it, "UTF-8"), InviteLink.enc(it))
            assertEquals(it, InviteLink.dec(URLEncoder.encode(it, "UTF-8")))
        }
    }
}
