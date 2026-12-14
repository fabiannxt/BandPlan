package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.Invite
import io.github.fabiannxt.bandplan.data.InviteLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteTest {
    private val invite = Invite("Die Testband & Co. äöü", Crypto.newKey())

    @Test
    fun roundTrip() {
        assertEquals(invite, InviteLink.parse(InviteLink.create(invite)))
    }

    @Test
    fun findsLinkInsideMessage() {
        val message = "Komm in meine Band!\n\nFüg das ein:\n${InviteLink.create(invite)}\nBis bald"
        assertEquals(invite, InviteLink.parse(message))
    }

    @Test
    fun rejectsGarbage() {
        assertNull(InviteLink.parse("Hallo"))
        assertNull(InviteLink.parse("bandplan://beitreten?n=X&k=kaputt"))
        assertNull(InviteLink.parse("bandplan://beitreten?n=&k=${Crypto.newKey()}"))
    }
}
