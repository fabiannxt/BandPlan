package io.github.fabiannxt.bandplan.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayTest {
    private var clock = 0L
    private val relay = Relay(maxAgeMs = 1_000, now = { clock })
    private val room = "a".repeat(64)

    @Test
    fun keepsLatestStatePerMember() {
        relay.put(room, "m1", "alt")
        relay.put(room, "m1", "neu")
        relay.put(room, "m2", "x")
        assertEquals(mapOf("m1" to "neu", "m2" to "x"), relay.states(room))
    }

    @Test
    fun forgetsOldStates() {
        relay.put(room, "m1", "x")
        clock = 2_000
        assertTrue(relay.states(room).isEmpty())
    }

    @Test
    fun rejectsTooLargeData() {
        assertFalse(relay.put(room, "m1", "x".repeat(Relay.MAX_DATA + 1)))
    }
}
