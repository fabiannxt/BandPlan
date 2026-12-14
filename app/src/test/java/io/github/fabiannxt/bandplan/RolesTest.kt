package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.BandInfo
import io.github.fabiannxt.bandplan.data.Grant
import io.github.fabiannxt.bandplan.data.Role
import io.github.fabiannxt.bandplan.data.Roles
import io.github.fabiannxt.bandplan.data.Sign
import io.github.fabiannxt.bandplan.data.SignedInfo
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Alle Schlüssel werden für den Test künstlich erzeugt. */
class RolesTest {
    private val band = "a".repeat(64)
    private val founder = Sign.newKeyPair()
    private val co = Sign.newKeyPair()
    private val member = Sign.newKeyPair()
    private val json = Json

    private fun grant(by: Pair<String, String>, key: String) =
        Grant(key, by.second, Sign.sign(by.first, Roles.grantText(band, key)))

    private fun signed(by: Pair<String, String>, info: BandInfo): SignedInfo {
        val text = json.encodeToString(BandInfo.serializer(), info)
        return SignedInfo(text, by.second, Sign.sign(by.first, Roles.infoText(band, text)))
    }

    private fun accept(s: SignedInfo, current: BandInfo? = null) =
        Roles.accept(band, founder.second, current, s) { json.decodeFromString(BandInfo.serializer(), it) }

    @Test
    fun signAndVerify() {
        val sig = Sign.sign(member.first, "hallo")
        assertTrue(Sign.verify(member.second, "hallo", sig))
        assertFalse(Sign.verify(member.second, "hallo!", sig))
        assertFalse(Sign.verify(co.second, "hallo", sig))
    }

    @Test
    fun grantChainFromFounder() {
        val third = Sign.newKeyPair()
        val grants = listOf(grant(co, third.second), grant(founder, co.second))
        val admins = Roles.admins(band, founder.second, grants)
        assertEquals(setOf(founder.second, co.second, third.second), admins)
        assertEquals(Role.FOUNDER, Roles.role(founder.second, founder.second, admins))
        assertEquals(Role.CO_FOUNDER, Roles.role(third.second, founder.second, admins))
        assertEquals(Role.MEMBER, Roles.role(member.second, founder.second, admins))
    }

    @Test
    fun memberCannotAppointThemselves() {
        val admins = Roles.admins(band, founder.second, listOf(grant(member, member.second)))
        assertEquals(setOf(founder.second), admins)
    }

    @Test
    fun infoAcceptedOnlyFromAdmins() {
        val info = BandInfo(v = 2, name = "Testband", grants = listOf(grant(founder, co.second)))
        assertNotNull(accept(signed(founder, info)))
        assertNotNull(accept(signed(co, info)))
        assertNull(accept(signed(member, info)))
        // Ältere oder gleiche Version wird ignoriert
        assertNull(accept(signed(founder, info), current = info))
    }

    @Test
    fun onlyFounderMayDelete() {
        val info = BandInfo(v = 3, name = "Testband", grants = listOf(grant(founder, co.second)), deleted = true)
        assertNull(accept(signed(co, info)))
        assertNotNull(accept(signed(founder, info)))
    }

    @Test
    fun rebuildKeepsValidAndResignsBroken() {
        val third = Sign.newKeyPair()
        val old = listOf(grant(founder, co.second), grant(co, third.second))
        // Co-Gründer wird entfernt → Ernennung von „third“ muss neu unterschrieben werden
        val rebuilt = Roles.rebuildGrants(band, founder.second, old, setOf(third.second), founder.second, founder.first)
        assertEquals(setOf(founder.second, third.second), Roles.admins(band, founder.second, rebuilt))
    }
}
