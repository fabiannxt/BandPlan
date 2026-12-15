package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.Sign
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Feste Prüfwerte, erzeugt mit genau der Java-Krypto, die Android benutzt (künstliche Testdaten).
 * Läuft auf Android UND auf dem iPhone-Simulator: beide müssen sie gleich verstehen.
 */
class CrossPlatformTest {
    private val key = "AwoRGB8mLTQ7QklQV15lbHN6gYiPlp2kq7K5wMfO1dw"
    private val data = "yMO-ubSvqqWgm5aR_XOn3sVlKr9FZp4vkvVcOE7yw9nQ2phvJ28RJtgH100mDipP5lF2uodk0_ItBAFHhl0EmTH3OhmWVJZntXB9cfh1aWl5MQ"
    private val plain = "BandPlan Testtext äöü ♪ – künstliche Testdaten"
    private val priv = "MEECAQAwEwYHKoZIzj0CAQYIKoZIzj0DAQcEJzAlAgEBBCBae58DXX9mNz-ggH6lHyzGiOQ9Abx50IHRxoZOELSBsw"
    private val pub = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEhWF3NTTZLHOtlz861wTM_r_90ZcjHChKSyFt-XxCeGjKwteNm-G8tPSHYV2_V014HtaLqhGvFPegKVXaT9pYzA"
    private val sig = "MEYCIQC61qc5sCOfB06aA4Eq7Lk7We6ilCXk7QEZiEt7VDTtAgIhAOJR0OMiwDCJVqxW4xg2aUVz0In6FdXYPE4kbmzAoUrx"
    private val signed = "bandplan-ernennung:testband:testschluessel"

    @Test
    fun readsAndroidEncryption() = assertEquals(plain, Crypto.decrypt(key, data))

    @Test
    fun sameRoomId() = assertEquals("e72d8dda0c24e9cc53db7d76976a0de6b14cc9b3c6ade5c3edb62919236790ce", Crypto.roomId(key))

    @Test
    fun ownEncryptionRoundTrip() {
        val enc = Crypto.encrypt(key, plain)
        assertEquals(plain, Crypto.decrypt(key, enc))
        assertEquals(null, Crypto.decrypt(Crypto.newKey(), enc))
        val bytes = ByteArray(100_000) { (it % 251).toByte() }
        assertTrue(bytes.contentEquals(Crypto.decryptBytes(key, Crypto.encryptBytes(key, bytes))))
    }

    @Test
    fun verifiesAndroidSignature() {
        assertTrue(Sign.isValidPublicKey(pub))
        assertTrue(Sign.verify(pub, signed, sig))
        assertFalse(Sign.verify(pub, signed + "x", sig))
    }

    @Test
    fun signsWithAndroidKey() = assertTrue(Sign.verify(pub, "neu", Sign.sign(priv, "neu")))

    @Test
    fun newKeysWork() {
        val (p, q) = Sign.newKeyPair()
        assertTrue(Sign.isValidPublicKey(q))
        assertTrue(Sign.verify(q, "probe", Sign.sign(p, "probe")))
    }
}
