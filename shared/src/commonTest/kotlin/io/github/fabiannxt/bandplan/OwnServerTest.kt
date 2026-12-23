package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.Crypto
import io.github.fabiannxt.bandplan.data.Invite
import io.github.fabiannxt.bandplan.data.InviteLink
import io.github.fabiannxt.bandplan.data.OwnServer
import io.github.fabiannxt.bandplan.data.Sign
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Eigene Datenbank je Band, mit künstlichen Adressen und Schlüsseln. */
class OwnServerTest {
    private val ref = "abcdefghij0123456789"
    private val key = "sb_publishable_kuenstlich_1234567890"

    @OptIn(ExperimentalEncodingApi::class)
    private fun jwt(role: String, ref: String): String {
        fun p(s: String) = Base64.UrlSafe.encode(s.encodeToByteArray()).trimEnd('=')
        return "${p("""{"alg":"HS256"}""")}.${p("""{"ref":"$ref","role":"$role"}""")}.abc"
    }

    @Test
    fun nurSupabaseAdressen() {
        val ok = "https://$ref.supabase.co"
        listOf(ref, ok, "$ok/", " $ok/rest/v1/ ", "https://supabase.com/dashboard/project/$ref/sql/new").forEach {
            assertEquals(ok, OwnServer.url(it), it)
        }
        listOf(
            "", "http://$ref.supabase.co", "https://example.com", "https://$ref.supabase.co.example.com",
            "https://example.com/$ref.supabase.co", "https://x@$ref.supabase.co", "https://$ref.supabase.co@example.com",
        ).forEach { assertNull(OwnServer.url(it), it) }
    }

    @Test
    fun keineGeheimenSchluessel() {
        assertNotNull(OwnServer.of(ref, key))
        assertNotNull(OwnServer.of(ref, jwt("anon", ref)))
        assertNull(OwnServer.of(ref, jwt("anon", "anderesprojekt012345")))
        listOf("sb_secret_kuenstlich_1234567890", jwt("service_role", ref)).forEach {
            assertTrue(OwnServer.isSecretKey(it))
            assertNull(OwnServer.of(ref, it))
        }
        assertFalse(OwnServer.isSecretKey(key))
    }

    @Test
    fun einladungMitEigenerDatenbank() {
        val invite = Invite("Testband", Crypto.newKey(), Sign.newKeyPair().second, OwnServer.of(ref, key))
        val link = InviteLink.create(invite)
        assertEquals(invite, InviteLink.parse("Komm dazu!\n$link\nBis bald"))
        // Alte Versionen suchen nach „://beitreten?“ und dürfen diesen Link nicht annehmen
        assertFalse("://beitreten?" in link)
        assertNull(InviteLink.parse(link.replace(key, "sb_secret_kuenstlich_1234567890")))
        assertNull(InviteLink.parse(link.substringBefore("&s=")))
        // Ohne eigene Datenbank bleibt der Link wie bisher
        assertTrue("://beitreten?" in InviteLink.create(invite.copy(server = null)))
    }

    @Test
    fun alteDatenBleibenAufDerBandPlanDatenbank() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val old = """{"bands":[{"id":"r","name":"Testband","key":"k","mySynced":5}]}"""
        val data = json.decodeFromString(AppData.serializer(), old)
        assertNull(data.bands.single().server)
        assertEquals(Band(id = "r", name = "Testband", key = "k", mySynced = 5), data.bands.single())
        val own = data.copy(bands = data.bands.map { it.copy(server = OwnServer.of(ref, key)) })
        assertEquals(own, json.decodeFromString(AppData.serializer(), json.encodeToString(AppData.serializer(), own)))
    }
}
