package io.github.fabiannxt.bandplan.ui

import io.github.fabiannxt.bandplan.data.Band
import io.github.fabiannxt.bandplan.data.CalendarInfo
import io.github.fabiannxt.bandplan.data.Draft
import io.github.fabiannxt.bandplan.data.EventColor
import io.github.fabiannxt.bandplan.data.Proposal
import io.github.fabiannxt.bandplan.data.Scope
import io.github.fabiannxt.bandplan.data.SongInfo

/**
 * Alles, was die Bildschirme von der App brauchen.
 * Als Schnittstelle, damit die Vorschauen in Android Studio
 * mit erfundenen Daten funktionieren (siehe Previews.kt).
 */
interface UiActions {
    /** Läuft in der Windows-App (kein Geräte-Kalender, keine Benachrichtigungen). */
    val isComputer: Boolean get() = false

    /** „Nach Updates suchen“ (Einstellungen → Über BandPlan) */
    fun checkUpdate() {}
    /** Alle Daten der App. */
    val store: io.github.fabiannxt.bandplan.data.Store
    /** Abgleich mit dem Server. */
    val sync: io.github.fabiannxt.bandplan.data.Sync
    /** Neue Band: Daten holen und eigenen Stand hochladen. */
    fun joined(band: Band)
    /** Neue Band auf der BandPlan-Datenbank freischalten; ohne [code] holt ihn die App möglichst selbst. */
    fun openRoom(roomId: String, code: String?, done: (io.github.fabiannxt.bandplan.data.OpenResult) -> Unit)
    /** Eigene Datenbank prüfen: null = in Ordnung, sonst was zu tun ist. */
    fun checkServer(server: io.github.fabiannxt.bandplan.data.DbServer, done: (String?) -> Unit)
    /** Gründungscode für jemand anderen erstellen (null = geht mit dieser Band nicht). */
    fun foundingCode(band: Band, done: (String?) -> Unit)
    /** Paar: Name des Partners ändern */
    fun renamePartner(band: Band, name: String) {}
    /** Paare: Abstand für den Abgleich im Hintergrund (Minuten, 0 = aus) */
    fun setPairSync(minutes: Int) {}
    /** Band verlassen (eigenen Stand vom Server löschen). */
    fun leave(band: Band)
    /** Eigenen Stand an alle Bands schicken. */
    fun publish()

    val configured: Boolean
    fun hasCalendarPermission(): Boolean
    fun calendars(): List<CalendarInfo>
    fun setCalendars(ids: Set<Long>)
    fun refresh(band: Band)
    fun loadCalendar(done: (String?) -> Unit)
    /** Zeiten hochladen; [done] bekommt eine Meldung, was passiert ist (oder warum nicht). */
    fun shareCalendar(band: Band, done: (String?) -> Unit)
    /** Kurze Diagnose (Berechtigungen, Anzahl Kalender), ohne persönliche Daten. */
    fun calendarDiagnosis(): String
    /** Eigenen Termin [key] nicht (mehr) als belegt zählen; teilt danach neu. */
    fun setEventIgnored(key: String, ignored: Boolean)
    /** Grund, warum der Server zuletzt nicht erreichbar war (null = alles gut). */
    fun serverProblem(): String?
    /** Eigenen Kalender mit den Proben abgleichen; null = Eintragen ist ausgeschaltet. */
    fun checkRehearsalCalendar(done: (io.github.fabiannxt.bandplan.data.CalendarCheck?) -> Unit)
    fun exportBackup(): String
    fun importBackup(text: String): Boolean
    fun setRespectFree(on: Boolean)
    fun setTheme(mode: String)
    /** Aussehen: "te" oder "classic" */
    fun setDesign(design: String) = store.update { it.copy(design = design) }
    fun setSlotColors(id: String)
    fun setSignal(id: String)

    // Probenvorschläge (alle Mitglieder):
    fun propose(band: Band, draft: Draft)
    fun answer(band: Band, proposal: Proposal, yes: Boolean)
    /** Eigenen Vorschlag/Termin Nr. [index] ändern. */
    fun editProposal(band: Band, proposalId: String, index: Int, draft: Draft, scope: Scope)
    /** Eigenen Vorschlag/Termin Nr. [index] löschen. */
    fun deleteProposal(band: Band, proposalId: String, index: Int, scope: Scope)
    /** Probe eines anderen löschen (nur Gründer/Co-Gründer). */
    fun cancelProposal(band: Band, proposalId: String)

    // Feste Proben in den eigenen Kalender schreiben:
    fun canWriteCalendar(): Boolean
    fun setWriteCalendar(on: Boolean, calendarId: Long?)
    // Setlists (alle Mitglieder; löschen nur Ersteller/Gründer/Co-Gründer – prüft die Oberfläche):
    fun createSetlist(band: Band, title: String): String
    fun renameSetlist(band: Band, listId: String, title: String)
    fun deleteSetlist(band: Band, listId: String)
    fun addSong(band: Band, listId: String, song: SongInfo)
    fun removeSong(band: Band, listId: String, song: SongInfo)
    fun moveSong(band: Band, listId: String, song: SongInfo, order: Double)

    // Demos (alle Mitglieder; Demo löschen nur Ersteller/Gründer/Co-Gründer – prüft die Oberfläche):
    fun createDemo(band: Band, title: String): String
    fun renameDemo(band: Band, demoId: String, title: String)
    fun deleteDemo(band: Band, demoId: String)
    /** Spur anlegen oder ändern. */
    fun saveTrack(band: Band, demoId: String, track: io.github.fabiannxt.bandplan.data.TrackDef)
    fun deleteTrack(band: Band, demoId: String, track: io.github.fabiannxt.bandplan.data.TrackDef)
    /** Datei hochladen; [done] bekommt null bei Erfolg, sonst eine Fehlermeldung. */
    /** Text teilen (z. B. Einladung) über das Teilen-Menü des Handys. */
    fun shareText(text: String, title: String)
    /** Gewählte Datei als Text lesen (null = ging nicht). */
    fun readTextFile(file: PickedFile): String?
    /** Text in gewählte Datei schreiben. */
    fun writeTextFile(file: PickedFile, text: String): Boolean
    /** Laufende Uploads als „Song-ID/Spur-ID“. */
    fun uploads(): kotlinx.coroutines.flow.StateFlow<Set<String>>
    fun uploadTrack(band: Band, demoId: String, trackId: String, file: PickedFile, note: String, done: (String?) -> Unit)
    /** Audio-Notiz: Aufnahme verschlüsselt hochladen und als Notiz mit [text] anlegen. */
    fun addAudioNote(band: Band, demoId: String, file: PickedFile, text: String, done: (String?) -> Unit) = done(null)
    fun restoreUpload(band: Band, demoId: String, upload: io.github.fabiannxt.bandplan.data.TrackUpload)
    fun saveSnapshot(band: Band, demoId: String, name: String)
    /** Notenblatt (Songtext/Akkorde/Tabs) speichern: [before] = Stand beim Öffnen, [after] = Entwurf. */
    fun saveSheet(
        band: Band, demoId: String,
        before: List<io.github.fabiannxt.bandplan.data.SheetSection>,
        after: List<io.github.fabiannxt.bandplan.data.SheetSection>,
    )
    fun deleteSnapshot(band: Band, demoId: String, snapshotId: String)
    /** Tonart des Songs ("G", "Em" …; "" = keine) */
    fun setDemoKey(band: Band, demoId: String, key: String)
    /** Tempo eines Songs oder einer Songidee (0 = keins) */
    fun setDemoBpm(band: Band, demoId: String, bpm: Double) {}
    /** Notiz zum Song anlegen, ändern, abhaken oder löschen (deleted = true) */
    fun saveNote(band: Band, demoId: String, note: io.github.fabiannxt.bandplan.data.DemoNote)
    /** Song geöffnet: ab jetzt ist nichts mehr „NEU“ (gibt den vorigen Zeitpunkt zurück) */
    fun markDemoSeen(demoId: String): Long
    /** Neue Reihenfolge der Demo-Liste */
    fun reorderDemos(band: Band, ids: List<String>)
    /** Neue Reihenfolge der Spuren (ohne Gesamt) */
    fun reorderTracks(band: Band, demoId: String, tracks: List<io.github.fabiannxt.bandplan.data.TrackDef>)
    /** Aufnahme (eine Version einer Spur) löschen – verschwindet aus dem Verlauf */
    fun removeUpload(band: Band, demoId: String, upload: io.github.fabiannxt.bandplan.data.TrackUpload)
    /** Kommentar an einer Stelle einer Aufnahme anlegen, ändern oder löschen */
    fun saveComment(band: Band, demoId: String, comment: io.github.fabiannxt.bandplan.data.TrackComment)
    /** Antwort auf einen Kommentar oder eine Notiz anlegen, ändern oder löschen */
    fun saveReply(band: Band, demoId: String, reply: io.github.fabiannxt.bandplan.data.CommentReply) {}
    /** Erste „Eins“ fürs Loop-Raster setzen (Upload-ID → ms), für die ganze Band */
    fun setDownbeats(band: Band, demoId: String, marks: Map<String, Long>) {}
    fun restoreSnapshot(band: Band, demoId: String, snapshotId: String)
    /** Datei zum Abspielen holen (lädt sie beim ersten Mal herunter). null = Fehler. */
    fun demoAudio(band: Band, file: io.github.fabiannxt.bandplan.data.DemoFile, done: (path: String?) -> Unit)
    // Songideen: Kennungen beginnen mit „idea-“; damit wirken auch die Demo-Funktionen oben auf Ideen
    // (Umbenennen, Löschen, Spuren, Kommentare, Notizen).
    /** Neue Idee aus einer Aufnahme oder Datei; [done] bekommt null bei Erfolg, sonst eine Meldung. */
    fun addIdea(
        band: Band, title: String, file: PickedFile, note: String, key: String, bpm: Double, done: (String?) -> Unit,
    ) = done(null)
    /** Weitere Spur zu einer Idee (jedes Mitglied darf). */
    fun addIdeaTrack(
        band: Band, ideaId: String, name: String, icon: String, file: PickedFile, note: String,
        offsetMs: Long = 0, done: (String?) -> Unit,
    ) = done(null)
    /** Ideen [sourceIds] mit [targetId] zusammenlegen. */
    fun mergeIdeas(band: Band, targetId: String, sourceIds: List<String>) {}
    /** Idee in eine Demo umwandeln; sie verschwindet aus der Sammlung. */
    fun ideaToDemo(band: Band, ideaId: String) {}
    /** Versatz einer Aufnahme in ms (Songideen und Demos). */
    fun setTrackOffset(band: Band, demoId: String, uploadId: String, ms: Long) {}
    /** Songs als „Fertig“ markieren oder zurück auf „In Arbeit“. */
    fun setDemoFinished(band: Band, demoIds: Collection<String>, on: Boolean) {}

    fun demoAudioLocal(file: io.github.fabiannxt.bandplan.data.DemoFile): Boolean
    /** Grund des letzten Fehlers beim Laden einer Aufnahme. */
    fun demoProblem(): String?
    /** Aufnahme in einen gewählten Ordner speichern; [done] mit true bei Erfolg. */
    fun exportAudio(band: Band, file: io.github.fabiannxt.bandplan.data.DemoFile, folder: PickedFile, name: String, done: (Boolean) -> Unit)

    // Zusammen aufnehmen (28.12.2026):
    /** Steuerung der gemeinsamen Aufnahme; null = gibt es hier nicht (Vorschau) */
    val together: io.github.fabiannxt.bandplan.together.Together? get() = null
    /** Vorhandene Spuren am Klang ausrichten; [done] mit Versatz in ms je Spur-ID (nur erkannte), null = Fehler. */
    fun alignTracks(
        band: Band, demo: io.github.fabiannxt.bandplan.data.DemoView, tracks: List<io.github.fabiannxt.bandplan.data.TrackDef>,
        done: (Map<String, Long>?) -> Unit,
    ) = done(null)
    /** Gemerkte Mischpult-Einstellungen anderer Aufnahmen dieser Band (Kennung, Einstellungen), neueste zuerst */
    fun savedMixes(band: Band, except: String): List<Pair<String, io.github.fabiannxt.bandplan.data.SavedMix>> = emptyList()
    /** Mix als eine Datei: in [folder] speichern oder (null) über das Handy teilen. */
    fun saveMix(
        voices: List<io.github.fabiannxt.bandplan.together.Render.Voice>, name: String, folder: PickedFile?, done: (Boolean) -> Unit,
    ) = done(false)

    // Spotify/Tidal:
    fun musicConfigured(service: String): Boolean
    fun musicConnected(service: String): Boolean
    /** Fehlt der Anmeldung sicher die Erlaubnis für Lieblingssongs (neu verbinden nötig)? */
    fun musicLikesMissing(service: String): Boolean = false
    /** Song in Spotify/Tidal abspielen (Tipp aufs Cover). */
    fun playSong(band: Band, listId: String, song: SongInfo, service: String)
    /** Adresse für die Anmeldung im Browser; [thenLink] = danach „bandId/listId“ verknüpfen. */
    fun musicLoginUrl(service: String, thenLink: String?): String?
    fun disconnectMusic(service: String)
    /** [done]: Treffer oder null bei Fehler, dazu der Fehlercode (0 = kein Netz/nicht verbunden). */
    fun searchSongs(service: String, query: String, done: (List<SongInfo>?, Int, String?) -> Unit)
    /** Liste mit neuer Playlist im eigenen Konto verknüpfen (nur wenn verbunden). */
    fun linkSetlist(band: Band, listId: String, service: String)
    /** Eigene Playlists bei Spotify/Tidal (ID, Name); null = Fehler. */
    fun musicPlaylists(service: String, done: (List<Pair<String, String>>?, error: String?) -> Unit)
    /** Bestehende Playlist als neue Band-Liste übernehmen und verbinden; liefert die Listen-ID oder null. */
    fun importPlaylist(band: Band, service: String, playlistId: String, name: String, done: (String?) -> Unit)

    // ───────── Personen ─────────
    /** Mitglied passiv machen (nur Gründer/Co-Gründer): macht alles mit, stimmt aber nicht ab. */
    fun setPassive(band: Band, memberId: String, on: Boolean) {}
    /** „Das bin auch ich“: mein Konto mit [memberId] verknüpfen (null = lösen). Gilt, wenn beide es tun. */
    fun linkAccount(band: Band, memberId: String?) {}

    // ───────── Musik-Schnittmenge ─────────
    /** Neue Schnittmenge starten (Titel, Genauigkeit k); gibt die ID zurück. */
    fun startBlend(band: Band, title: String, k: Int): String = ""
    /** Meine Playlists (Dienst → Playlist-ID, Name) einlesen und beitragen. Fehlertext oder null. */
    fun contributeBlend(band: Band, blendId: String, picks: List<Triple<String, String, String>>, done: (String?) -> Unit) = done(null)
    fun deleteBlend(band: Band, blendId: String) {}
    /** Name und Genauigkeit ändern (nur wer gestartet hat); Setlists passen sich an. */
    fun editBlend(band: Band, blendId: String, title: String, k: Int) {}
    /** Neuigkeiten-Seite offen: alles, was dort steht, gilt ab jetzt als gesehen. */
    fun markNewsSeen() = store.update { io.github.fabiannxt.bandplan.News.markSeen(it) }
    /** Kalenderdatei einer Probe gespeichert: Stand merken (für den Hinweis „nicht mehr aktuell“). */
    fun markIcsExported(proposalId: String, signature: String) =
        store.update { it.copy(icsExported = it.icsExported + (proposalId to signature)) }
    /** Meine gewählten Playlists sofort neu einlesen; liefert eine Meldung. */
    fun updateMyBlend(band: Band, blendId: String, done: (String) -> Unit) = done("")
    /** Songlisten der Schnittmengen laden und Ergebnis-Setlists pflegen. */
    fun refreshBlends() {}
    /** Ergebnisliste als Setlist übernehmen (dann wie jede Setlist zu Spotify/TIDAL). */
    fun blendToSetlist(band: Band, title: String, songs: List<io.github.fabiannxt.bandplan.data.BlendSong>): String = ""
    /** Verbundene Playlists einer Liste sofort gründlich abgleichen; liefert eine Meldung. */
    fun checkPlaylists(band: Band, listId: String, done: (String) -> Unit)
    /** Welche Liste gerade offen ist (wird häufiger abgeglichen); null = keine. */
    fun setOpenList(listId: String?)
    /** Transponierung eines Demos (Halbtöne) – nur Anzeige auf diesem Handy. */
    fun transpose(demoId: String): Int
    fun setTranspose(demoId: String, steps: Int)
    /** Gemerkter Auf-/Zu-Zustand (null = noch nie geändert). */
    /** Benachrichtigungen einstellen (schaltet die Abfrage im Hintergrund ein/aus). */
    fun setNotify(settings: io.github.fabiannxt.bandplan.data.NotifySettings)
    /** Test-Benachrichtigung schicken (kommt nach 5 Sekunden). */
    fun testNotify()

    fun fold(key: String): Boolean?
    fun setFold(key: String, value: Boolean)
    fun tabInstrument(): String
    fun setTabInstrument(instrument: String)
    fun expandRepeats(): Boolean
    fun setExpandRepeats(on: Boolean)
    /** Nur Test-App: automatischer Abgleich mit Spotify/Tidal an/aus. */
    /** Gemerkter Dienst zum Abspielen ("spotify"/"tidal"), "" = jedes Mal fragen. */
    /** Gewählte Griff-Variante für [chord] (0 = einfachste) */
    fun chordVariant(chord: String): Int
    fun setChordVariant(chord: String, index: Int)
    fun playService(): String
    fun setPlayService(service: String)
    fun musicAutoSync(): Boolean
    fun setMusicAutoSync(on: Boolean)
    fun unlinkSetlist(band: Band, listId: String, service: String)
    /** Frage „übernehmen?“ mit „Nein danke“ beantworten. */
    fun dismissSetlistQuestion(band: Band, listId: String)

    /** Farben, die im gewählten eigenen Kalender möglich sind. */
    fun eventColors(): List<EventColor>
    /** Eigene Farbe für die Proben dieser Band (null = Standardfarbe des Kalenders). */
    fun setBandColor(band: Band, color: EventColor?)

    // Nur für Gründer und Co-Gründer (die Server-Daten prüfen die Unterschrift):
    fun updateBand(band: Band, name: String, photo: String?, dayStart: Int, dayEnd: Int, roomUrl: String)
    /** Termin als „Proberaum reserviert“ markieren oder die Markierung entfernen. */
    fun setRoomBooked(band: Band, key: String, booked: Boolean)
    fun setCoFounder(band: Band, memberPub: String, on: Boolean): Boolean
    fun removeMember(band: Band, memberPub: String)
    // Nur für den Gründer:
    fun deleteBand(band: Band)

    companion object {
        /** Kennungen in [uploads], solange eine neue Idee bzw. eine neue Spur einer Idee hochlädt */
        const val NEW_IDEA = "idea-neu"
        const val NEW_TRACK = "neu"
    }
}
