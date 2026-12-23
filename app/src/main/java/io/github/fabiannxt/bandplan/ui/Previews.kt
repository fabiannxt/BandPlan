package io.github.fabiannxt.bandplan.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.fabiannxt.bandplan.data.AppData
import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.BandInfo
import io.github.fabiannxt.bandplan.data.Busy
import io.github.fabiannxt.bandplan.data.Grant
import io.github.fabiannxt.bandplan.data.Roles
import io.github.fabiannxt.bandplan.data.Sign
import io.github.fabiannxt.bandplan.data.CalendarInfo
import io.github.fabiannxt.bandplan.data.MemberState
import io.github.fabiannxt.bandplan.data.OwnEvent
import io.github.fabiannxt.bandplan.data.Profile
import io.github.fabiannxt.bandplan.data.Proposal

/*
 * Vorschauen für Android Studio: Datei öffnen, oben rechts auf „Split“
 * oder „Design“ klicken. Alle Daten hier sind erfunden.
 */

private object FakeActions : UiActions {
    override val store = io.github.fabiannxt.bandplan.data.Store("vorschau-gibt-es-nicht.json")
    override val sync = io.github.fabiannxt.bandplan.data.Sync(store, "", "")
    override fun joined(band: Band) = Unit
    override fun openRoom(roomId: String, code: String?, done: (io.github.fabiannxt.bandplan.data.OpenResult) -> Unit) = Unit
    override fun checkServer(server: io.github.fabiannxt.bandplan.data.DbServer, done: (String?) -> Unit) = Unit
    override fun foundingCode(band: Band, done: (String?) -> Unit) = Unit
    override fun leave(band: Band) = Unit
    override fun publish() = Unit
    override val configured = true
    override fun hasCalendarPermission() = true
    override fun calendars() = listOf(
        CalendarInfo(1, "Privat", "beispiel@example.org", writable = true),
        CalendarInfo(2, "Arbeit", "beispiel@example.org"),
        CalendarInfo(3, "Geburtstage", "beispiel@example.org"),
    )
    override fun setCalendars(ids: Set<Long>) = Unit
    override fun refresh(band: Band) = Unit
    override fun loadCalendar(done: (String?) -> Unit) = done(null)
    override fun shareCalendar(band: Band, done: (String?) -> Unit) = done(null)
    override fun calendarDiagnosis() = "Diagnose: Lesen ja · Schreiben ja · Kalender 3"
    override fun serverProblem(): String? = null
    override fun checkRehearsalCalendar(done: (io.github.fabiannxt.bandplan.data.CalendarCheck?) -> Unit) = done(null)
    override fun exportBackup() = ""
    override fun importBackup(text: String) = false
    override fun setRespectFree(on: Boolean) = Unit
    override fun updateBand(band: Band, name: String, photo: String?, dayStart: Int, dayEnd: Int, roomUrl: String) = Unit
    override fun setRoomBooked(band: Band, key: String, booked: Boolean) = Unit
    override fun setTheme(mode: String) = Unit
    override fun setSignal(id: String) = Unit
    override fun setSlotColors(id: String) = Unit
    override fun propose(band: Band, draft: io.github.fabiannxt.bandplan.data.Draft) = Unit
    override fun answer(band: Band, proposal: Proposal, yes: Boolean) = Unit
    override fun editProposal(
        band: Band, proposalId: String, index: Int,
        draft: io.github.fabiannxt.bandplan.data.Draft, scope: io.github.fabiannxt.bandplan.data.Scope,
    ) = Unit
    override fun deleteProposal(band: Band, proposalId: String, index: Int, scope: io.github.fabiannxt.bandplan.data.Scope) = Unit
    override fun cancelProposal(band: Band, proposalId: String) = Unit
    override fun canWriteCalendar() = true
    override fun setWriteCalendar(on: Boolean, calendarId: Long?) = Unit
    override fun eventColors() = FallbackColors
    override fun createSetlist(band: Band, title: String) = "x"
    override fun renameSetlist(band: Band, listId: String, title: String) = Unit
    override fun deleteSetlist(band: Band, listId: String) = Unit
    override fun addSong(band: Band, listId: String, song: io.github.fabiannxt.bandplan.data.SongInfo) = Unit
    override fun removeSong(band: Band, listId: String, song: io.github.fabiannxt.bandplan.data.SongInfo) = Unit
    override fun moveSong(band: Band, listId: String, song: io.github.fabiannxt.bandplan.data.SongInfo, order: Double) = Unit
    override fun createDemo(band: Band, title: String) = ""
    override fun renameDemo(band: Band, demoId: String, title: String) = Unit
    override fun deleteDemo(band: Band, demoId: String) = Unit
    override fun saveTrack(band: Band, demoId: String, track: io.github.fabiannxt.bandplan.data.TrackDef) = Unit
    override fun deleteTrack(band: Band, demoId: String, track: io.github.fabiannxt.bandplan.data.TrackDef) = Unit
    override fun uploadTrack(band: Band, demoId: String, trackId: String, file: PickedFile, note: String, done: (String?) -> Unit) = Unit
    override fun restoreUpload(band: Band, demoId: String, upload: io.github.fabiannxt.bandplan.data.TrackUpload) = Unit
    override fun saveSnapshot(band: Band, demoId: String, name: String) = Unit
    override fun saveSheet(
        band: Band, demoId: String,
        before: List<io.github.fabiannxt.bandplan.data.SheetSection>,
        after: List<io.github.fabiannxt.bandplan.data.SheetSection>,
    ) = Unit
    override fun deleteSnapshot(band: Band, demoId: String, snapshotId: String) = Unit
    override fun restoreSnapshot(band: Band, demoId: String, snapshotId: String) = Unit
    override fun demoAudio(band: Band, file: io.github.fabiannxt.bandplan.data.DemoFile, done: (String?) -> Unit) = done(null)
    override fun demoAudioLocal(file: io.github.fabiannxt.bandplan.data.DemoFile) = false
    override fun demoProblem(): String? = null
    override fun exportAudio(band: Band, file: io.github.fabiannxt.bandplan.data.DemoFile, folder: PickedFile, name: String, done: (Boolean) -> Unit) = done(false)
    override fun shareText(text: String, title: String) = Unit
    override fun readTextFile(file: PickedFile): String? = null
    override fun writeTextFile(file: PickedFile, text: String) = false
    override fun musicConfigured(service: String) = true
    override fun musicConnected(service: String) = service == "spotify"
    override fun musicPlaylists(service: String, done: (List<Pair<String, String>>?, String?) -> Unit) = done(emptyList(), null)
    override fun importPlaylist(band: Band, service: String, playlistId: String, name: String, done: (String?) -> Unit) = done(null)
    override fun checkPlaylists(band: Band, listId: String, done: (String) -> Unit) = done("")
    override fun setOpenList(listId: String?) = Unit
    override fun transpose(demoId: String) = 0
    override fun setTranspose(demoId: String, steps: Int) = Unit
    override fun setNotify(settings: io.github.fabiannxt.bandplan.data.NotifySettings) = Unit
    override fun testNotify() = Unit
    override fun fold(key: String): Boolean? = null
    override fun setFold(key: String, value: Boolean) = Unit
    override fun uploads() = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    override fun tabInstrument() = "rhythm"
    override fun setTabInstrument(instrument: String) = Unit
    override fun expandRepeats() = false
    override fun setExpandRepeats(on: Boolean) = Unit
    override fun musicAutoSync() = true
    override fun playService() = ""
    override fun chordVariant(chord: String) = 0
    override fun setChordVariant(chord: String, index: Int) = Unit
    override fun setEventIgnored(key: String, ignored: Boolean) = Unit
    override fun markDemoSeen(demoId: String) = 0L
    override fun reorderDemos(band: Band, ids: List<String>) = Unit
    override fun reorderTracks(band: Band, demoId: String, tracks: List<io.github.fabiannxt.bandplan.data.TrackDef>) = Unit
    override fun removeUpload(band: Band, demoId: String, upload: io.github.fabiannxt.bandplan.data.TrackUpload) = Unit
    override fun saveComment(band: Band, demoId: String, comment: io.github.fabiannxt.bandplan.data.TrackComment) = Unit
    override fun setDemoKey(band: Band, demoId: String, key: String) = Unit
    override fun saveNote(band: Band, demoId: String, note: io.github.fabiannxt.bandplan.data.DemoNote) = Unit
    override fun setPlayService(service: String) = Unit
    override fun setMusicAutoSync(on: Boolean) = Unit
    override fun playSong(band: Band, listId: String, song: io.github.fabiannxt.bandplan.data.SongInfo, service: String) = Unit
    override fun musicLoginUrl(service: String, thenLink: String?): String? = null
    override fun disconnectMusic(service: String) = Unit
    override fun searchSongs(service: String, query: String, done: (List<io.github.fabiannxt.bandplan.data.SongInfo>?, Int, String?) -> Unit) = done(emptyList(), 0, null)
    override fun linkSetlist(band: Band, listId: String, service: String) = Unit
    override fun unlinkSetlist(band: Band, listId: String, service: String) = Unit
    override fun dismissSetlistQuestion(band: Band, listId: String) = Unit
    override fun setBandColor(band: Band, color: io.github.fabiannxt.bandplan.data.EventColor?) = Unit

    override fun setCoFounder(band: Band, memberPub: String, on: Boolean) = true
    override fun removeMember(band: Band, memberPub: String) = Unit
    override fun deleteBand(band: Band) = Unit
}

private object Sample {
    private val monday = mondayOf(0)
    private fun at(day: Long, hour: Int) = monday.plusDays(day).atMs(hour)
    private fun busy(day: Long, from: Int, to: Int) = Busy(at(day, from), at(day, to))

    private val myKeys = Sign.newKeyPair()
    private val coKeys = Sign.newKeyPair()
    val me = Profile("me", "Testperson A", pub = myKeys.second, priv = myKeys.first)
    private val now = System.currentTimeMillis()

    val band = Band(
        id = "a".repeat(64),
        name = "Die Probeband",
        key = "",
        founderKey = myKeys.second,
        info = BandInfo(
            name = "Die Probeband",
            grants = listOf(
                Grant(coKeys.second, myKeys.second, Sign.sign(myKeys.first, Roles.grantText("a".repeat(64), coKeys.second))),
            ),
        ),
        myBusy = listOf(busy(1, 10, 14), busy(3, 18, 21)),
        myProposals = listOf(
            Proposal(
                "p1", "Bandprobe", "Proberaum", at(2, 19), at(2, 22), invitees = listOf("me", "b", "c"),
                notes = "Neue Songs: Intro üben", repeat = io.github.fabiannxt.bandplan.data.Repeat(weeks = 1),
            ),
        ),
        mySynced = now - 3_600_000,
        members = mapOf(
            "b" to MemberState(
                id = "b", name = "Testperson B", synced = now - 86_400_000,
                busy = listOf(busy(0, 8, 17), busy(2, 18, 20)),
                answers = mapOf("p1#0" to true),
                proposals = listOf(
                    Proposal("p2", "Bandprobe", "Proberaum", at(4, 18), at(4, 21), invitees = listOf("b", "me", "c", "d")),
                ),
            ),
            "c" to MemberState(
                id = "c", name = "Testperson C", synced = now - 7_200_000, pub = coKeys.second,
                busy = listOf(busy(0, 19, 22), busy(3, 8, 24), busy(5, 12, 18)),
            ),
            "d" to MemberState(id = "d", name = "Testperson D"),
        ),
    )
    private fun idea(id: String, title: String, note: String, tracks: List<String>) = io.github.fabiannxt.bandplan.data.DemoPart(
        id = "idea-$id", created = now - 7_200_000, title = title, titleAt = now,
        tracks = tracks.mapIndexed { i, t -> "$id$i" to io.github.fabiannxt.bandplan.data.TrackDef("$id$i", t, "guitar", i.toDouble(), now) }.toMap(),
        uploads = tracks.indices.map {
            io.github.fabiannxt.bandplan.data.TrackUpload(
                "u$id$it", "$id$it", io.github.fabiannxt.bandplan.data.DemoFile("f$id$it", 400_000, "m4a", 21_000), now - 3_600_000, "me",
            )
        },
        notes = listOf(io.github.fabiannxt.bandplan.data.DemoNote("n$id", note, by = "me", created = now, at = now)),
    )
    val ideas = band.copy(
        myIdeas = listOf(
            idea("a", "Riff in E", "Langsam gedacht, vielleicht Strophe", listOf("Riff", "Basslinie")),
            idea("b", "Refrain-Melodie", "Gesummt", listOf("Melodie")),
        ),
        myDemos = io.github.fabiannxt.bandplan.data.Demos.setFinished(
            io.github.fabiannxt.bandplan.data.Demos.create(
                io.github.fabiannxt.bandplan.data.Demos.create(emptyList(), "d1", "Fertiger Song", now), "d2", "Song in Arbeit", now - 1,
            ),
            "d1", true, now,
        ),
    )
    private val band2 = Band(id = "b".repeat(64), name = "Jazz-Projekt", key = "")

    val data = AppData(
        profile = me,
        bands = listOf(band, band2),
        ownSynced = now - 3_600_000,
        ownEvents = listOf(
            OwnEvent(at(1, 10), at(1, 14), "Zahnarzt", allDay = false, busy = true),
            OwnEvent(at(3, 18), at(3, 21), "Kino", allDay = false, busy = true),
            OwnEvent(at(4, 0), at(5, 0), "Urlaub", allDay = true, busy = true),
            OwnEvent(at(4, 9), at(4, 10), "Erinnerung", allDay = false, busy = false),
        ),
    )
}

@Composable
private fun Frame(content: @Composable () -> Unit) = BandPlanTheme(content = content)

@Preview(name = "1 Startseite (Band)", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun HomePreview() = Frame {
    HomeScreen(FakeActions, Sample.data, Sample.band, true, {}, {}, {})
}

@Preview(
    name = "1b Startseite dunkel", showBackground = true, widthDp = 360, heightDp = 800,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun HomeDarkPreview() = Frame {
    HomeScreen(FakeActions, Sample.data, Sample.band, true, {}, {}, {})
}

@Preview(name = "2 Seitenmenü", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun DrawerPreview() = Frame {
    HomeScreen(FakeActions, Sample.data, Sample.band, true, {}, {}, {}, drawerOpen = true)
}

@Preview(name = "3 Startseite ohne Band", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun NoBandPreview() = Frame {
    HomeScreen(FakeActions, Sample.data.copy(bands = emptyList()), null, true, {}, {}, {})
}

@Preview(name = "4 Gemeinsamer Kalender", showBackground = true, widthDp = 360, heightDp = 1600)
@Composable
private fun SharedPreview() = Frame { SharedCalendarScreen(Sample.band, Sample.me, CalendarUiState("WEEK"), {}, {}, { _, _ -> }) { _, _ -> } }

@Preview(name = "4b Neuigkeiten", showBackground = true, widthDp = 360, heightDp = 900)
@Composable
private fun NewsPreview() = Frame { NewsScreen(FakeActions, Sample.data, {}, {}) { _, _, _ -> } }

@Preview(name = "4c Probe vorschlagen", showBackground = true, widthDp = 360, heightDp = 700)
@Composable
private fun ProposePreview() = Frame {
    ProposeScreen(
        Sample.band, mondayOf(1).hourMs(18), mondayOf(1).hourMs(20),
        listOf("Bandprobe", "Generalprobe"), listOf("Proberaum", "Jugendhaus"), {},
    ) { _, _ -> }
}

@Preview(name = "5 Bands verwalten", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun BandsPreview() = Frame { BandsScreen(Sample.data.bands, Sample.me.pub, {}, {}, {}) }

@Preview(name = "5b Band bearbeiten", showBackground = true, widthDp = 360, heightDp = 700)
@Composable
private fun BandSettingsPreview() = Frame {
    BandSettingsScreen(FakeActions, Sample.band, Sample.me.pub, true, {}, { _, _, _, _, _ -> }, {})
}

@Preview(name = "6 Mein Kalender", showBackground = true, widthDp = 360, heightDp = 1200)
@Composable
private fun MyCalendarPreview() = Frame { MyCalendarScreen(FakeActions, Sample.data) {} }

@Preview(name = "7 Profil", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun ProfilePreview() = Frame { ProfileScreen(Sample.me, {}) {} }

@Preview(name = "8 Erster Start", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun FirstStartPreview() = Frame { ProfileScreen(null, null) {} }

@Preview(name = "9 Band gründen", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun CreatePreview() = Frame { CreateBandScreen(FakeActions, {}) { _, _, _ -> } }

@Preview(name = "10 Band beitreten", showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun JoinPreview() = Frame { JoinScreen("", Sample.data.bands, {}) {} }

@Preview(name = "11 Einstellungen", showBackground = true, widthDp = 360, heightDp = 1000)
@Composable
private fun SettingsPreview() = Frame { SettingsScreen(FakeActions, Sample.data, {}) }

@Preview(name = "12 Demos (Fertig / In Arbeit)", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun DemosPreview() = Frame {
    DemosScreen(
        FakeActions, Sample.ideas, io.github.fabiannxt.bandplan.data.Demos.merge(Sample.ideas, Sample.me), { true }, {},
        ideas = io.github.fabiannxt.bandplan.data.Ideas.merge(Sample.ideas, Sample.me), ideasBadge = "● 2 NEU", onIdeas = {},
    ) {}
}

@Preview(name = "13 Songideen", showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun IdeasPreview() = Frame {
    IdeasScreen(
        FakeActions, Sample.ideas, Sample.me, io.github.fabiannxt.bandplan.data.Ideas.merge(Sample.ideas, Sample.me), { true }, {},
    ) {}
}

@Preview(name = "14 Eine Songidee", showBackground = true, widthDp = 360, heightDp = 1000)
@Composable
private fun IdeaPreview() = Frame {
    IdeaScreen(
        FakeActions, Sample.ideas, Sample.me, io.github.fabiannxt.bandplan.data.Ideas.merge(Sample.ideas, Sample.me).first(), true, {},
    )
}
