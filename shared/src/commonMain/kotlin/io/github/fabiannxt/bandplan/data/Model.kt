package io.github.fabiannxt.bandplan.data

import kotlinx.serialization.Serializable

/** Eigenes Profil. Liegt nur auf diesem Handy. */
@Serializable
data class Profile(
    val id: String,
    val name: String,
    /** Kleines Profilbild als Base64-JPEG. */
    val photo: String? = null,
    /** Öffentlicher Unterschrift-Schlüssel (für Rollen). */
    val pub: String = "",
    /** Geheimer Unterschrift-Schlüssel. Verlässt das Handy nie (außer in der eigenen Sicherung). */
    val priv: String = "",
    /** Windows-App: dieses Mitglied ist ein Computer nur für Demos (kein Kalender, keine Proben). */
    val demosOnly: Boolean = false,
)

/** Ein belegter Zeitraum (Millisekunden seit 1970). Ohne Grund, ohne Titel. */
@Serializable
data class Busy(val s: Long, val e: Long)

/** Das, was ein Mitglied mit der Band teilt. */
@Serializable
data class MemberState(
    val id: String,
    val name: String,
    val photo: String? = null,
    /** Zeitpunkt der Nachricht (zum Sortieren). */
    val updated: Long = 0,
    /** Wann dieses Mitglied zuletzt seinen Kalender geladen hat. 0 = noch nie. */
    val synced: Long = 0,
    val busy: List<Busy> = emptyList(),
    /** Öffentlicher Unterschrift-Schlüssel dieses Mitglieds. */
    val pub: String = "",
    /** Probenvorschläge, die dieses Mitglied gemacht hat. */
    val proposals: List<Proposal> = emptyList(),
    /** Antworten dieses Mitglieds auf Vorschläge: Vorschlags-ID → ja/nein. */
    val answers: Map<String, Boolean> = emptyMap(),
    /** Beiträge dieses Mitglieds zu den Setlists der Band. */
    val setlists: List<SetlistPart> = emptyList(),
    /** Beiträge dieses Mitglieds zu den Demos der Band. */
    val demos: List<DemoPart> = emptyList(),
    /** Songideen (Beiträge dieses Mitglieds), Aufbau wie Demos – siehe [Ideas] */
    val ideas: List<DemoPart> = emptyList(),
    /** Musik-Schnittmengen (Beiträge dieses Mitglieds) */
    val blends: List<BlendPart> = emptyList(),
    /** „Das bin auch ich“: Mitglieds-ID des anderen Kontos derselben Person (gilt nur gegenseitig) */
    val linkedTo: String? = null,
    /**
     * Verknüpfte Playlists („Setlist-ID|Dienst“ → Playlist-ID), nur gesendet, wenn ein Konto
     * verknüpft ist – damit das andere Gerät derselben Person dieselbe Playlist nutzt statt einer zweiten.
     */
    val playlists: Map<String, String> = emptyMap(),
    /** Markierungen „Proberaum reserviert“: Termin-Schlüssel → Markierung. */
    val rooms: Map<String, RoomMark> = emptyMap(),
    /**
     * Computer (Windows-App) nur für Demos: zählt nicht bei Proben (muss nicht zustimmen)
     * und nicht im Bandkalender.
     */
    val demosOnly: Boolean = false,
    /** Partner in einem Paar: benutzt dieses Gerät mit, steht nur hier und nie auf dem Server ([Pairs]). */
    val local: Boolean = false,
)

/** Ein Probenvorschlag. Gilt als Probe, sobald alle [invitees] zugestimmt haben. */
@Serializable
data class Proposal(
    val id: String,
    val title: String,
    val place: String = "",
    val s: Long,
    val e: Long,
    val created: Long = 0,
    /** Mitglieds-IDs, die zustimmen müssen (inkl. Vorschlagender). */
    val invitees: List<String> = emptyList(),
    /** Fassung: steigt, wenn sich die Zeit ändert → alle müssen neu zustimmen. */
    val rev: Int = 0,
    /** Freiwillige Notiz, z. B. Setlist oder „bitte Kabel mitbringen“. */
    val notes: String = "",
    /** Wiederholung (null = einmalig). */
    val repeat: Repeat? = null,
    /** Änderungen einzelner Termine einer Serie oder ab einem Termin. */
    val edits: List<OccurrenceEdit> = emptyList(),
) {
    /** Schlüssel für Antworten: gilt nur für diese Fassung. */
    val answerKey get() = "$id#$rev"
}

/** Wiederholung alle [weeks] Wochen, optional bis [until] (einschließlich). */
@Serializable
data class Repeat(val weeks: Int = 1, val until: Long? = null)

/**
 * Änderung für die Termine Nr. [from] bis [to] einer Serie (to = null: bis zum Ende).
 * Nur gesetzte Felder ändern etwas; [shift] = Beginn relativ zum ursprünglichen Termin.
 */
@Serializable
data class OccurrenceEdit(
    val from: Int,
    val to: Int? = null,
    val shift: Long? = null,
    val duration: Long? = null,
    val title: String? = null,
    val place: String? = null,
    val notes: String? = null,
    val cancelled: Boolean? = null,
)

/** Ein einzelner Termin (bei Serien: einer von vielen). */
data class Occurrence(
    val index: Int,
    val s: Long,
    val e: Long,
    val title: String,
    val place: String,
    val notes: String,
)

/** Zugang zu Spotify oder Tidal (nur auf diesem Handy, wird nie geteilt). */
@Serializable
data class MusicToken(
    val access: String,
    val refresh: String,
    val expiresAt: Long,
    /** Erteilte Erlaubnisse, durch Leerzeichen getrennt ("" = unbekannt, ältere Anmeldung) */
    val scope: String = "",
)

/** Begonnene Anmeldung: wird beim Rücksprung aus dem Browser abgeschlossen. */
@Serializable
data class PendingAuth(
    val service: String,
    val verifier: String,
    val state: String,
    /** Nach der Anmeldung diese Liste verknüpfen („bandId/listId“), optional. */
    val thenLink: String? = null,
)

/** Ein von BandPlan in den eigenen Kalender geschriebener Termin. */
@Serializable
data class WrittenEvent(val eventId: Long, val sig: String, val e: Long)

/** Eigener Termin mit Titel. Bleibt nur auf diesem Handy. */
@Serializable
data class OwnEvent(
    val s: Long,
    val e: Long,
    val title: String,
    val allDay: Boolean,
    val busy: Boolean,
    val eventId: Long = 0,
    /** Von mir als „zählt nicht als belegt“ markiert */
    val ignored: Boolean = false,
) {
    /** Kennung dieses einen Termins (bei Serien: dieses Vorkommens) */
    val key: String get() = "$eventId@$s"
}

/** Ernennung zum Co-Gründer: [key] wurde von [by] ernannt, mit Unterschrift [sig]. */
@Serializable
data class Grant(val key: String, val by: String, val sig: String)

/** Gemeinsame Band-Einstellungen. Gültig nur mit Unterschrift von Gründer oder Co-Gründer. */
@Serializable
data class BandInfo(
    /** Versionsnummer: nur neuere Stände werden übernommen. */
    val v: Long = 0,
    val name: String,
    val photo: String? = null,
    val grants: List<Grant> = emptyList(),
    /** Öffentliche Schlüssel entfernter Mitglieder. */
    val removed: List<String> = emptyList(),
    /** Namen entfernter Mitglieder (Mitglieds-ID → Name), damit „von …“ bei ihren Beiträgen bleibt. */
    val formerNames: Map<String, String> = emptyMap(),
    /** Band aufgelöst (nur der Gründer darf das). */
    val deleted: Boolean = false,
    /** Von Gründer/Co-Gründer gelöschte Proben (Vorschlags-IDs). */
    val cancelled: List<String> = emptyList(),
    /** Zeitfenster des Bandkalenders pro Tag (volle Stunden). */
    val dayStart: Int = 8,
    val dayEnd: Int = 24,
    /** Link zum Buchungsplan des Proberaums (z. B. SuperSaaS). Leer = keiner. */
    val roomUrl: String = "",
    /** Passive Mitglieder (Mitglieds-IDs): machen alles mit, stimmen aber nicht ab (seit 21.12.2026). */
    val passive: List<String> = emptyList(),
)

/** [BandInfo] als Text, unterschrieben von [by]. So liegt es (verschlüsselt) auf dem Server. */
@Serializable
data class SignedInfo(val info: String, val by: String, val sig: String)

@Serializable
data class Band(
    /** Raum-Kennung auf dem Server (Hash des Schlüssels). */
    val id: String,
    /** Name aus der Einladung (Ersatz, solange [info] fehlt). */
    val name: String,
    /** Geheimer Band-Schlüssel (Base64). Nur Mitglieder kennen ihn. */
    val key: String,
    /** Öffentlicher Schlüssel des Gründers. Leer bei alten Test-Bands. */
    val founderKey: String = "",
    /** Zuletzt gültige gemeinsame Einstellungen. */
    val info: BandInfo? = null,
    /** Die anderen Mitglieder (ohne mich). */
    val members: Map<String, MemberState> = emptyMap(),
    /** Meine belegten Zeiten, wie ich sie mit dieser Band geteilt habe. */
    val myBusy: List<Busy> = emptyList(),
    /** Wann ich meinen Kalender zuletzt mit dieser Band geteilt habe. 0 = noch nie. */
    val mySynced: Long = 0,
    /** Meine Probenvorschläge. */
    val myProposals: List<Proposal> = emptyList(),
    /** Meine Antworten auf Vorschläge. */
    val myAnswers: Map<String, Boolean> = emptyMap(),
    /** Meine Beiträge zu den Setlists (werden geteilt). */
    val mySetlists: List<SetlistPart> = emptyList(),
    /** Meine Beiträge zu Musik-Schnittmengen */
    val myBlends: List<BlendPart> = emptyList(),
    /** Mein anderes Konto in dieser Band (verknüpft, wenn es mich auch angibt) */
    val myLinkedTo: String? = null,
    /** Meine Beiträge zu den Demos (werden geteilt). */
    val myDemos: List<DemoPart> = emptyList(),
    /** Meine Beiträge zu den Songideen (werden geteilt), siehe [Ideas]. */
    val myIdeas: List<DemoPart> = emptyList(),
    /** Meine Markierungen „Proberaum reserviert“ (werden geteilt). */
    val myRooms: Map<String, RoomMark> = emptyMap(),
    /** Nur für mich: Verknüpfung von Listen mit meinen Spotify-/Tidal-Playlists. */
    val myLinks: Map<String, PlaylistLink> = emptyMap(),
    /** Nur für mich: Listen, bei denen ich die Frage „übernehmen?“ schon beantwortet habe. */
    val linkAsked: Set<String> = emptySet(),
    /** Nur für mich: Farbe der Proben dieser Band im eigenen Kalender (wird nie geteilt). */
    val myColorKey: String? = null,
    val myColor: Int? = null,
    /** Eigene Datenbank dieser Band (seit 0.18.0). null = BandPlan-Datenbank. */
    val server: DbServer? = null,
    /** Ein Paar statt einer Band: nur Playlists und Schnittmenge, zwei Personen an einem Gerät ([Pairs]). */
    val pair: Boolean = false,
    /** Paare: Verknüpfungen („Liste|Konto“), die gelöst wurden und nicht von selbst neu entstehen sollen. */
    val linkOff: Set<String> = emptySet(),
) {
    val dayStart get() = info?.dayStart ?: 8
    val dayEnd get() = info?.dayEnd ?: 24
    val roomUrl get() = info?.roomUrl.orEmpty()
    val title get() = info?.name ?: name
    val photo get() = info?.photo
    val admins get() = Roles.admins(id, founderKey, info?.grants ?: emptyList())
    fun roleOf(pub: String) = Roles.role(pub, founderKey, admins)
    /** Mitglieder mit Kalender und Proben (ohne Computer, die nur für Demos da sind). */
    val calendarMembers get() = members.values.filter { !it.demosOnly }
}

@Serializable
data class AppData(
    val version: Int = 1,
    val profile: Profile? = null,
    val bands: List<Band> = emptyList(),
    /** Ausgewählte Kalender. null = alle sichtbaren. */
    val calendars: Set<Long>? = null,
    /** Termine mit Status „frei“ nicht als belegt zählen. */
    val respectFree: Boolean = false,
    /** Nur Test-App: automatischen Abgleich mit Spotify/Tidal ausschalten (schont das Kontingent). */
    val musicAutoSyncOff: Boolean = false,
    /** Eigene Termine, die nicht als belegt zählen ([OwnEvent.key]). Nur auf diesem Handy. */
    val ignoredEvents: Set<String> = emptySet(),
    /** Gewählte Griff-Variante je Akkord (Griffbilder). Nur auf diesem Handy. */
    val chordVariants: Map<String, Int> = emptyMap(),
    /** Dateien, die noch vom Server gelöscht werden müssen: „Raum/Datei-ID“ → Fehlversuche */
    val pendingFileRemovals: Map<String, Int> = emptyMap(),
    /** Raum → eigene Datenbank; bleibt nach dem Verlassen, damit das Aufräumen dort ankommt. */
    val roomServers: Map<String, DbServer> = emptyMap(),
    /** Wann ich einen Song zuletzt geöffnet habe (für „NEU“). Nur auf diesem Handy. */
    val seenDemos: Map<String, Long> = emptyMap(),
    /** Ab wann „NEU“ zählt, für Songs, die ich noch nie geöffnet habe (beim ersten Start gesetzt). */
    val newSince: Long = 0,
    /** Songs abspielen in "spotify"/"tidal" ohne Nachfrage; "" = fragen. Nur auf diesem Handy. */
    val playService: String = "",
    /** Transponierung je Demo (Halbtöne, nur Anzeige auf diesem Handy) */
    val transpose: Map<String, Int> = emptyMap(),
    /** Akkord-Ansicht: Wiederholungen ausschreiben statt „×n“ */
    val expandRepeats: Boolean = false,
    /** Tabs: zuletzt gewähltes Instrument ("rhythm", "lead", "bass") */
    val tabInstrument: String = "rhythm",
    /** Die Band, die gerade angezeigt wird. null = die erste. */
    val currentBand: String? = null,
    /** Meine Termine mit Titel (wird nie geteilt). */
    val ownEvents: List<OwnEvent> = emptyList(),
    /** Wann ich zuletzt meinen Kalender geladen habe. 0 = noch nie. */
    val ownSynced: Long = 0,
    /** Einmalige Meldung, z. B. „Band wurde aufgelöst“. */
    val notice: String? = null,
    /** Verbundene Konten ("spotify"/"tidal", Partner in Paaren siehe [Pairs]) mit Zugangsdaten. Nur auf diesem Handy. */
    val music: Map<String, MusicToken> = emptyMap(),
    /** Dienste, deren Anmeldung abgelaufen ist („bitte neu verbinden“). Nur auf diesem Handy. */
    val musicExpired: Set<String> = emptySet(),
    /** Laufende Anmeldung bei einem Musikdienst (Browser ist offen). */
    val pendingAuth: PendingAuth? = null,
    /** Zuletzt benutzte Ansicht des gemeinsamen Kalenders: "DAY", "WEEK" oder "MONTH". */
    val calendarView: String = "WEEK",
    /** Hell/Dunkel: "system", "light" oder "dark". */
    val theme: String = "system",
    /** Signalfarbe (siehe ui/Design.kt). */
    val teSignal: String = "orange",
    /** Aussehen: "te" (Standard) oder "classic" – Funktionen gleich (wieder wählbar seit 18.12.2026) */
    val design: String = "te",
    /** Farben für frei/belegt im Bandkalender (siehe ui/Common.kt). */
    val teSlotColors: String = "te",
    /** Gemerkte Auf-/Zu-Zustände (z. B. Spuren zugeklappt). Nur auf diesem Handy. */
    val folds: Map<String, Boolean> = emptyMap(),
    /** Feste Proben in den eigenen Kalender schreiben? null = noch nicht gefragt. */
    val writeCalendar: Boolean? = null,
    /** Kalender, in den geschrieben wird. */
    val writeCalendarId: Long? = null,
    /** Von BandPlan geschriebene Termine: "bandId/vorschlagsId" → Termin. */
    val written: Map<String, WrittenEvent> = emptyMap(),
    /** Benachrichtigungen (nur auf diesem Handy). */
    val notify: NotifySettings = NotifySettings(),
    /** Schon einmal gefragt, ob Benachrichtigungen an sollen? */
    val notifyAsked: Boolean = false,
    /** Schon bekannte Neuigkeiten je Band (Schlüssel, siehe Notifier) – nie zweimal melden. */
    val notifySeen: Map<String, Set<String>> = emptyMap(),
    /**
     * Neuigkeiten, die ich gesehen habe (Neuigkeiten-Seite geöffnet), je Band; "" = Musikdienste.
     * Fehlt eine Band, wurde sie noch nie geprüft (siehe [io.github.fabiannxt.bandplan.News]). Nur auf diesem Gerät.
     */
    val newsSeen: Map<String, Set<String>> = emptyMap(),
    /** Wann Neuigkeiten ohne eigenen Zeitpunkt hier zuerst auftauchten, je Band (Schlüssel → Zeit). */
    val newsAt: Map<String, Map<String, Long>> = emptyMap(),
    /** „Neu in BandPlan“: zuletzt gelesene App-Version (leer = noch nie) */
    val appNewsSeen: String = "",
    /** Als Kalenderdatei gespeicherte Proben: Vorschlags-ID → Stand beim Speichern ([IcsExport.signature]) */
    val icsExported: Map<String, String> = emptyMap(),
    /** Letzte erfolgreiche Suche nach einer neuen App-Version und was sie fand ([AppUpdate]) */
    val updateCheckedAt: Long = 0,
    val updateVersion: String = "",
    val updateUrl: String = "",
    /** „Zusammen aufnehmen“: zuletzt gewähltes Symbol und Name der eigenen Spur. Nur auf diesem Gerät. */
    val takeIcon: String = "",
    val takeLabel: String = "",
    /** Mischpult-Einstellungen je Song, Idee oder gemeinsamer Aufnahme ([Mixes]). Nur auf diesem Gerät. */
    val mixes: Map<String, SavedMix> = emptyMap(),
    /** Schnittmengen: wann meine gewählten Playlists zuletzt geprüft wurden (Schnittmengen-ID → Stand) */
    val blendChecks: Map<String, BlendCheck> = emptyMap(),
    /** Paare: Playlists im Hintergrund abgleichen, Abstand in Minuten (0 = aus). Nur Android. */
    val pairSync: Int = 30,
)

/** Letzte Prüfung meiner Playlists für eine Schnittmenge; [stamp] = ihre Versionskennungen, "" = unbekannt. */
@Serializable
data class BlendCheck(val at: Long = 0, val stamp: String = "")

/**
 * Benachrichtigungen (abgesprochen 17.12.2026). Standard: aus; einmal eingeschaltet melden
 * nur neue Songs und Erwähnungen, alles andere kann man dazuschalten.
 */
@Serializable
data class NotifySettings(
    val on: Boolean = false,
    val rehearsals: Boolean = false,
    val songs: Boolean = true,
    /** Songideen: neue Ideen und neue Spuren daran */
    val ideas: Boolean = true,
    val uploads: Boolean = false,
    val comments: Boolean = false,
    val notes: Boolean = false,
    val mentions: Boolean = true,
    val setlists: Boolean = false,
    val members: Boolean = false,
    /** Bands ohne Benachrichtigungen (Raum-Kennungen) */
    val mutedBands: Set<String> = emptySet(),
    /** Ruhezeiten: in dieser Zeit nichts melden, danach gesammelt */
    val quiet: Boolean = false,
    val quietFrom: Int = 22,
    val quietTo: Int = 8,
    /** Auf dem Sperrbildschirm nur „Neues in deiner Band“ zeigen */
    val hideContent: Boolean = false,
    /** Wie oft im Hintergrund nachgeschaut wird (Minuten, mindestens 15). Standard: 30. */
    val intervalMin: Int = 30,
)

/** Farbe für Termine im eigenen Kalender ([key] = Farb-Schlüssel des Kalenders, falls vorhanden). */
data class EventColor(val key: String?, val color: Int)

/** Ein Kalender auf dem Handy. */
data class CalendarInfo(
    val id: Long,
    val name: String,
    val account: String,
    val writable: Boolean = false,
    /** In der Kalender-App eingeblendet (ausgeblendete werden trotzdem angeboten). */
    val visible: Boolean = true,
)

/** Ergebnis des Abgleichs „Proben in meinem Kalender“. */
data class CalendarCheck(val added: Int, val removed: Int, val updated: Int)

/** So viele Tage im Voraus wird der eigene Kalender geteilt. */
const val SHARE_DAYS = 56
