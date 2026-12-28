package io.github.fabiannxt.bandplan

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.BlendPart
import io.github.fabiannxt.bandplan.data.Blends
import io.github.fabiannxt.bandplan.data.CoreConfig
import io.github.fabiannxt.bandplan.data.CommentReply
import io.github.fabiannxt.bandplan.data.DemoFile
import io.github.fabiannxt.bandplan.data.DemoNote
import io.github.fabiannxt.bandplan.data.Demos
import io.github.fabiannxt.bandplan.data.Ideas
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Setlists
import io.github.fabiannxt.bandplan.data.SongInfo
import io.github.fabiannxt.bandplan.data.TrackComment
import io.github.fabiannxt.bandplan.data.TrackDef
import io.github.fabiannxt.bandplan.data.TrackUpload
import io.github.fabiannxt.bandplan.desktop.DesktopPlatform
import io.github.fabiannxt.bandplan.ui.BandPlanTheme
import io.github.fabiannxt.bandplan.ui.BlendStats
import io.github.fabiannxt.bandplan.ui.CreateBandScreen
import io.github.fabiannxt.bandplan.ui.DemoScreen
import io.github.fabiannxt.bandplan.ui.Page
import io.github.fabiannxt.bandplan.ui.BandSettingsScreen
import io.github.fabiannxt.bandplan.ui.DemosScreen
import io.github.fabiannxt.bandplan.ui.IdeaScreen
import io.github.fabiannxt.bandplan.ui.IdeasScreen
import io.github.fabiannxt.bandplan.ui.NotesPanel
import io.github.fabiannxt.bandplan.ui.SetlistScreen
import io.github.fabiannxt.bandplan.ui.SetlistsScreen
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Zeichnet wichtige Bildschirme ohne Fenster, in beiden Designs: Sie dürfen nicht abstürzen.
 * Alle Daten sind künstlich. Die Bilder liegen danach in `shared/build/bilder`.
 */
class ScreensTest {
    private val me = Profile("a", "Anna")
    private val now = 1_790_000_000_000

    private fun up(id: String, track: String, by: String) = TrackUpload(id, track, DemoFile("f$id", 900_000, "m4a", 21_000), now, by)

    private val band: Band = run {
        var ideas = Ideas.create(
            emptyList(), "idea-1", "Riff in E", "t1", up("u1", "t1", "a"), now,
            listOf(DemoNote("n1", "Langsam gedacht, vielleicht als Strophe", by = "a", created = now, at = now)),
        )
        ideas = Demos.setOffset(ideas, "idea-1", "u2", -120, now)
        ideas = Demos.saveComment(ideas, "idea-1", TrackComment("c1", "u1", 4_000, "Hier noch mal wiederholen, wie bei 0:12", "b", now, now))
        ideas = Demos.saveReply(ideas, "idea-1", CommentReply("r1", "c1", "Gern, ab 0:08?", "a", now + 1, now + 1))
        ideas = Demos.saveReply(ideas, "idea-1", CommentReply("r2", "n1", "Oder als Bridge", "a", now + 2, now + 2))
        val theirs = Demos.addUpload(Demos.setTrack(emptyList(), "idea-1", TrackDef("t2", "Basslinie", "bass", now / 1000.0 + 1, now)), "idea-1", up("u2", "t2", "b"))
        var demos = Demos.create(emptyList(), "d1", "Fertiger Song", now)
        demos = Demos.addUpload(Demos.setFinished(demos, "d1", true, now), "d1", up("u3", Demos.MIX, "a"))
        demos = Demos.create(Demos.create(demos, "d2", "Noch in Arbeit", now - 2_000), "d3", "Auch noch nicht fertig", now - 4_000)
        demos = Demos.setFinished(Demos.create(demos, "d4", "Zweiter fertiger Song", now - 6_000), "d4", true, now)
        val songs = listOf(
            SongInfo("spotify:1", "Ein ziemlich langer Songtitel, der früher abgeschnitten war", "Die Beispielband & Gäste", 201_000, spotifyId = "1"),
            SongInfo("spotify:2", "Kurz", "Solo", 180_000, spotifyId = "2"),
            SongInfo("demo:d1", "Fertiger Song", "Eigener Song"),
        )
        var lists = Setlists.create(emptyList(), "l1", "Sommerfest", now)
        songs.forEachIndexed { i, s -> lists = Setlists.addSong(lists, "l1", s, i + 1.0, now) }
        val lines = Blends.packAll(songs.take(2))
        Band(
            id = "x", name = "Testband", key = "", myDemos = demos, myIdeas = ideas, mySetlists = lists,
            myBlends = Blends.start(emptyList(), "b1", "Coversongs", 2, now).map { it.copy(joined = true, songs = lines) },
            members = mapOf(
                "b" to MemberState("b", "Ben", ideas = theirs, blends = listOf(BlendPart("b1", joined = true, songs = lines))),
                "c" to MemberState("c", "Clara"),
            ),
        )
    }

    private val pair: Band = run {
        val lines = Blends.packAll(listOf(SongInfo("spotify:1", "Gemeinsames Lied", "Beispielband", 180_000, spotifyId = "1")))
        val p = io.github.fabiannxt.bandplan.data.Pairs.create("p", "Anna & Ben", "", "test", null, "Ben")
        io.github.fabiannxt.bandplan.data.Pairs.change(p) { it.copy(blends = listOf(BlendPart("b2", joined = true, songs = lines))) }.copy(
            mySetlists = Setlists.create(emptyList(), "l2", "Autofahrt", now),
            myBlends = Blends.start(emptyList(), "b2", "Wir beide", 2, now).map { it.copy(joined = true, songs = lines) },
        )
    }

    private fun draw(name: String, dark: Boolean, design: String, height: Int, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(400, height, Density(1f)) {
            BandPlanTheme(mode = if (dark) "dark" else "light", design = design) { content() }
        }
        try {
            // Mehrmals, bis Schriften geladen und Effekte gelaufen sind
            var image = scene.render(0)
            for (i in 1..5) {
                Thread.sleep(60)
                image = scene.render(i * 100_000_000L)
            }
            val bytes = image.encodeToData(EncodedImageFormat.JPEG, 60)!!.bytes
            assertTrue(bytes.size > 2_000, "$name ist leer")
            File("build/bilder").apply { mkdirs() }.resolve("$name.jpg").writeBytes(bytes)
        } finally {
            scene.close()
        }
    }

    @Test
    fun bildschirmeZeichnen() {
        System.setProperty("java.awt.headless", "true")
        if (System.getProperty("bandplan.data") == null) {
            System.setProperty("bandplan.data", Files.createTempDirectory("bandplan-bilder").toString())
        }
        val app = AppCore(
            DesktopPlatform,
            CoreConfig("https://offline.invalid", "", "", "", "bandplan", "0.0.0", isTestApp = false, isComputer = true),
        )
        app.store.update { it.copy(profile = me, bands = listOf(band)) }
        val demos = Demos.merge(band, me)
        val ideas = Ideas.merge(band, me)
        // Eine fertige gemeinsame Aufnahme (ohne Tondateien, nur zum Zeichnen)
        val store = io.github.fabiannxt.bandplan.together.TakeStore("${DesktopPlatform.dataDir}/zusammen")
        fun part(id: String, name: String, icon: String, label: String, trust: io.github.fabiannxt.bandplan.together.Trust) =
            io.github.fabiannxt.bandplan.together.TakePart(id, name, icon, label, ready = "spur-$id.m4a", trust = trust)
        store.save(
            io.github.fabiannxt.bandplan.together.Take(
                "t1", "x", "Testsong – Take 1", now, "Anna", bpm = 92.5, stopNs = 1, lengthSec = 200.0, lead = 20.0, done = true, star = true,
                parts = listOf(
                    part("a", "Anna", "drums", "Schlagzeug", io.github.fabiannxt.bandplan.together.Trust.SOUND),
                    part("b", "Ben", "bass", "Bass", io.github.fabiannxt.bandplan.together.Trust.UNSURE),
                ),
                marks = listOf(io.github.fabiannxt.bandplan.together.TakeMark(61.0, "b", "Ben")),
            ),
        )
        store.save(
            io.github.fabiannxt.bandplan.together.Take(
                "t2", "x", "Probe", now - 1, "Anna", stopNs = 1, lengthSec = 1200.0, done = true, rehearsal = true,
                parts = listOf(part("a", "Anna", "drums", "Schlagzeug", io.github.fabiannxt.bandplan.together.Trust.SOUND)),
                cuts = listOf(io.github.fabiannxt.bandplan.together.Cut(10.0, 200.0, "Song 1"), io.github.fabiannxt.bandplan.together.Cut(260.0, 500.0, "Song 2")),
            ),
        )
        app.together
        Thread.sleep(500)
        for (design in listOf("te", "classic")) {
            val dark = design == "classic"
            draw("demos-$design", dark, design, 900) {
                DemosScreen(app, band, demos, { true }, {}, badge = { if (it.id == "d2") "● 3 NEU" else null }, ideas = ideas, ideasBadge = "● 2 NEU", onIdeas = {}, onTogether = {}) {}
            }
            draw("ideen-$design", dark, design, 420) { IdeasScreen(app, band, me, ideas, { true }, {}, badge = { "● 1 NEU" }) {} }
            draw("idee-$design", dark, design, 1000) { IdeaScreen(app, band, me, ideas.single(), true, {}) }
            draw("wellenform-$design", dark, design, 500) {
                Page("Wellenform", {}) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        io.github.fabiannxt.bandplan.ui.LocalFolds provides io.github.fabiannxt.bandplan.ui.Folds({ true }, { _, _ -> }),
                    ) {
                        val idea = ideas.single().copy(bpm = 92.5)
                        io.github.fabiannxt.bandplan.ui.WavePanel(app, band, idea, idea.tracks.filter { idea.current[it.id] != null }) {}
                    }
                }
            }
            draw("zusammen-$design", dark, design, 1100) { io.github.fabiannxt.bandplan.ui.TogetherScreen(app, band, me, {}) {} }
            draw("aufnahme-$design", dark, design, 900) { io.github.fabiannxt.bandplan.ui.TakeScreen(app, band, me, "t1", {}) }
            draw("probe-$design", dark, design, 900) { io.github.fabiannxt.bandplan.ui.TakeScreen(app, band, me, "t2", {}) }
            draw("klang-$design", dark, design, 800) {
                Page("Klang", {}, scroll = false) {
                    val ch = androidx.compose.runtime.remember {
                        io.github.fabiannxt.bandplan.ui.MixPlayer.Channel("a", "Gesang (Ben)").apply {
                            fx = io.github.fabiannxt.bandplan.together.FxAdvice.forTrack(name, FloatArray(300) { if (it % 30 < 20) 0.7f else 0.08f })
                        }
                    }
                    io.github.fabiannxt.bandplan.ui.SoundPanel(io.github.fabiannxt.bandplan.ui.AudioHub.mixer, ch, startOpen = 1)
                }
            }
            draw("papierkorb-$design", dark, design, 400) {
                Page("Papierkorb", {}, scroll = false) { io.github.fabiannxt.bandplan.ui.TrashList(store.load(), {}, {}) }
            }
            draw("notizen-$design", dark, design, 900) { NotesPanel(app, band, me, ideas.single(), open = true) {} }
            draw("song-$design", dark, design, 700) { DemoScreen(app, band, me, demos.first { it.id == "d1" }, {}) {} }
            draw("setlist-$design", dark, design, 700) {
                SetlistScreen(app, band, Setlists.merge(band, me).single(), emptyMap(), {}, {}, demos) {}
            }
            draw("setlists-$design", dark, design, 700) {
                SetlistsScreen(app, band, Setlists.merge(band, me), { true }, {}, me) {}
            }
            draw("gruenden-$design", dark, design, 700) { CreateBandScreen(app, {}) { _, _, _ -> } }
            // Paar: Startseite, Playlists, Playlist und Einstellungen
            app.store.update { it.copy(bands = listOf(band, pair)) }
            draw("paar-start-$design", dark, design, 1000) { Page("Paar", {}) { io.github.fabiannxt.bandplan.ui.PairContent(app, pair, me) {} } }
            draw("paar-playlists-$design", dark, design, 900) {
                SetlistsScreen(app, pair, Setlists.merge(pair, me), { true }, {}, me) {}
            }
            draw("paar-playlist-$design", dark, design, 700) {
                SetlistScreen(app, pair, Setlists.merge(pair, me).first(), emptyMap(), {}, {}) {}
            }
            draw("paar-einstellungen-$design", dark, design, 900) {
                BandSettingsScreen(app, pair, "test", false, {}, { _, _, _, _, _ -> }, {})
            }
            draw("statistik-$design", dark, design, 600) {
                Page("Statistik", {}) { BlendStats(Blends.merge(band, me).single(), startOpen = true) { it } }
            }
            draw("bandeinstellungen-$design", dark, design, 1400) {
                BandSettingsScreen(app, band.copy(founderKey = "test"), "test", false, {}, { _, _, _, _, _ -> }, {})
            }
        }
        app.together.host("x", "drums", "Schlagzeug")
        Thread.sleep(800)
        for (design in listOf("te", "classic")) {
            draw("sitzung-$design", design == "classic", design, 1300) { io.github.fabiannxt.bandplan.ui.TogetherScreen(app, band, me, {}) {} }
        }
        app.together.leave()
    }
}
