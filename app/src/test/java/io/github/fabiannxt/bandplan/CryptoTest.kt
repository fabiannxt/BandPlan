package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Crypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CryptoTest {
    @Test
    fun roundTrip() {
        val key = Crypto.newKey()
        val secret = Crypto.encrypt(key, "Hallo Band – äöü")
        assertNotEquals("Hallo Band – äöü", secret)
        assertEquals("Hallo Band – äöü", Crypto.decrypt(key, secret))
    }

    @Test
    fun wrongKey_givesNull() {
        val secret = Crypto.encrypt(Crypto.newKey(), "geheim")
        assertNull(Crypto.decrypt(Crypto.newKey(), secret))
    }

    @Test
    fun roomId_isStableHex() {
        val key = Crypto.newKey()
        assertEquals(Crypto.roomId(key), Crypto.roomId(key))
        assertTrue(Crypto.roomId(key).matches(Regex("[0-9a-f]{64}")))
        assertTrue(Crypto.isValidKey(key))
    }
}
