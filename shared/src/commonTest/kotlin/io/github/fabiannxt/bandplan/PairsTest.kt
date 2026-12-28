package io.github.fabiannxt.bandplan

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.BlendPart
import io.github.fabiannxt.bandplan.data.Blends
import io.github.fabiannxt.bandplan.data.MusicAuth
import io.github.fabiannxt.bandplan.data.Pairs
import io.github.fabiannxt.bandplan.data.PlaylistLink
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Setlists
import io.github.fabiannxt.bandplan.data.SongInfo
import io.github.fabiannxt.bandplan.data.linkKey
import io.github.fabiannxt.bandplan.data.linksFor
import io.github.fabiannxt.bandplan.data.withoutLink
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Paare: Konten je Person, Schnittmenge, gemeinsame Playlists. Alle Daten sind künstlich. */
class PairsTest {
    private val me = Profile("a", "Anna", pub = "pub-a")
    private val pair = Pairs.create("raum1", "Anna & Ben", "k", "pub-a", null, "Ben")
    private val theirs = Pairs.partnerAccount(MusicAuth.SPOTIFY, "raum1")
    private fun song(id: String) = SongInfo("spotify:$id", "Lied $id", "Band", spotifyId = id)

    @Test
    fun kontoSchluessel() {
        assertEquals(MusicAuth.SPOTIFY, Pairs.service(theirs))
        assertEquals(MusicAuth.SPOTIFY, Pairs.service(MusicAuth.SPOTIFY))
        assertEquals("raum1", Pairs.bandId(theirs))
        assertNull(Pairs.bandId(MusicAuth.TIDAL))
        assertFalse(Pairs.isPartner(MusicAuth.TIDAL))
        // Vier Konten im Paar, zwei in einer normalen Band
        assertEquals(4, Pairs.accounts(pair, me).map { it.key }.distinct().size)
        assertEquals(listOf("spotify", "tidal"), Pairs.accounts(Band("x", "Band", "k"), me).map { it.key })
        // Suchen: je Dienst ein Konto, meins zuerst
        val some = Pairs.accounts(pair, me).filter { it.key != MusicAuth.TIDAL }
        assertEquals(listOf("spotify", "tidal~raum1"), Pairs.onePerService(some).map { it.key })
    }

    @Test
    fun schnittmengeZaehltZweiPersonen() {
        val mine = Blends.start(emptyList(), "b", "Wir", 2, 1).map { it.copy(joined = true, songs = Blends.packAll(listOf(song("1"), song("2")))) }
        val band = Pairs.change(pair.copy(myBlends = mine)) {
            it.copy(blends = listOf(BlendPart("b", joined = true, songs = Blends.packAll(listOf(song("2"), song("3"))))))
        }
        val view = Blends.merge(band, me).single()
        assertEquals(setOf("a", Pairs.PARTNER_ID), view.joined.toSet())
        assertEquals(listOf("Lied 2"), view.levels.single { it.first == 2 }.second.map { it.title })
    }

    @Test
    fun jedesVerbundeneKontoBekommtJedePlaylist() {
        val on = setOf(MusicAuth.SPOTIFY, theirs)
        var band = pair.copy(mySetlists = Setlists.create(emptyList(), "l1", "Autofahrt", 1))
        assertEquals(on.map { "l1" to it }.toSet(), Pairs.missingLinks(band, me) { it in on }.toSet())
        band = band.copy(myLinks = mapOf(linkKey("l1", MusicAuth.SPOTIFY) to PlaylistLink(MusicAuth.SPOTIFY, "p1"), linkKey("l1", theirs) to PlaylistLink(theirs, "p2")))
        assertEquals(2, band.linksFor("l1").size)
        assertTrue(Pairs.missingLinks(band, me) { it in on }.isEmpty())
        // Gelöst bleibt gelöst
        band = band.withoutLink(linkKey("l1", theirs))
        assertEquals(setOf(MusicAuth.SPOTIFY), band.linksFor("l1").keys)
        assertTrue(Pairs.missingLinks(band, me) { it in on }.isEmpty())
        // Ergebnisse der Schnittmenge nur auf Wunsch
        val auto = pair.copy(
            mySetlists = Setlists.create(emptyList(), "l2", "Wir", 1),
            myBlends = Blends.start(emptyList(), "b", "Wir", 2, 1).map { it.copy(lists = mapOf(2 to "l2")) },
        )
        assertTrue(Pairs.missingLinks(auto, me) { it in on }.isEmpty())
    }

    @Test
    fun normaleBandBleibtWieSieIst() {
        val band = Band("x", "Band", "k", mySetlists = Setlists.create(emptyList(), "l1", "Liste", 1), myLinks = mapOf(linkKey("l1", "spotify") to PlaylistLink("spotify", "p")))
        assertTrue(Pairs.missingLinks(band, me) { true }.isEmpty())
        assertNull(Pairs.partner(band))
        val off = band.withoutLink(linkKey("l1", "spotify"))
        assertTrue(off.myLinks.isEmpty() && off.linkOff.isEmpty())
        // Stand einer älteren Version (ohne die neuen Felder) bleibt lesbar
        val old = Json { ignoreUnknownKeys = true }.decodeFromString(Band.serializer(), """{"id":"x","name":"Band","key":"k"}""")
        assertFalse(old.pair)
    }

    @Test
    fun aenderungDesPartnersStehtUnterSeinemNamen() {
        var band = pair.copy(mySetlists = Setlists.addSong(Setlists.create(emptyList(), "l1", "Autofahrt", 1), "l1", song("1"), 1.0, 1))
        val before = Setlists.merge(band, me).single()
        band = Pairs.change(band) {
            it.copy(setlists = Setlists.fromRemote(it.setlists, before, listOf(song("1"), song("2")), setOf("spotify:1"), listOf("spotify:1"), 5))
        }
        assertEquals(listOf("spotify:1", "spotify:2"), Setlists.merge(band, me).single().songs.map { it.key })
        val items = Notifier.items(band, me)
        assertEquals(listOf("Ben ändert die Playlist „Autofahrt“"), items.map { it.text })
        // Der Partner löscht einen Song von mir
        val now = Setlists.merge(band, me).single()
        band = Pairs.change(band) {
            it.copy(setlists = Setlists.fromRemote(it.setlists, now, listOf(song("2")), setOf("spotify:1", "spotify:2"), listOf("spotify:1", "spotify:2"), 9))
        }
        assertEquals(listOf("spotify:2"), Setlists.merge(band, me).single().songs.map { it.key })
    }

    @Test
    fun hintergrundLaedtNurBeiAenderungen() {
        val band = pair.copy(mySetlists = Setlists.create(emptyList(), "l1", "Autofahrt", 1))
        val list = Setlists.merge(band, me).single()
        val link = PlaylistLink(theirs, "p", bandHash = Pairs.listHash(list), stamp = "s1")
        assertTrue(Pairs.unchanged(link, list, "s1"))
        assertFalse(Pairs.unchanged(link, list, "s2"))
        assertFalse(Pairs.unchanged(link, list, null))
        assertFalse(Pairs.unchanged(link, list.copy(songs = listOf(song("1"))), "s1"))
    }

    @Test
    fun zweitesKontoFragtNachDemKonto() {
        // Ohne Netz und Gerät prüfbar: Nur beim zweiten Konto zeigt Spotify die Auswahl
        fun url(ask: Boolean) = MusicAuth.authorizeUrl(MusicAuth.SPOTIFY, "id", "v", "s", askAccount = ask)
        assertTrue("show_dialog=true" in url(true))
        assertFalse("show_dialog" in url(false))
    }
}
