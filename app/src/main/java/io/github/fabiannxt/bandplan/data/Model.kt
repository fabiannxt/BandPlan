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
    /** Markierungen „Proberaum reserviert“: Termin-Schlüssel → Markierung. */
    val rooms: Map<String, RoomMark> = emptyMap(),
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
data class MusicToken(val access: String, val refresh: String, val expiresAt: Long)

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
)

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
    /** Band aufgelöst (nur der Gründer darf das). */
    val deleted: Boolean = false,
    /** Von Gründer/Co-Gründer gelöschte Proben (Vorschlags-IDs). */
    val cancelled: List<String> = emptyList(),
    /** Zeitfenster des Bandkalenders pro Tag (volle Stunden). */
    val dayStart: Int = 8,
    val dayEnd: Int = 24,
    /** Link zum Buchungsplan des Proberaums (z. B. SuperSaaS). Leer = keiner. */
    val roomUrl: String = "",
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
    /** Meine Beiträge zu den Demos (werden geteilt). */
    val myDemos: List<DemoPart> = emptyList(),
    /** Meine Markierungen „Proberaum reserviert“ (werden geteilt). */
    val myRooms: Map<String, RoomMark> = emptyMap(),
    /** Nur für mich: Verknüpfung von Listen mit meinen Spotify-/Tidal-Playlists. */
    val myLinks: Map<String, PlaylistLink> = emptyMap(),
    /** Nur für mich: Listen, bei denen ich die Frage „übernehmen?“ schon beantwortet habe. */
    val linkAsked: Set<String> = emptySet(),
    /** Nur für mich: Farbe der Proben dieser Band im eigenen Kalender (wird nie geteilt). */
    val myColorKey: String? = null,
    val myColor: Int? = null,
) {
    val dayStart get() = info?.dayStart ?: 8
    val dayEnd get() = info?.dayEnd ?: 24
    val roomUrl get() = info?.roomUrl.orEmpty()
    val title get() = info?.name ?: name
    val photo get() = info?.photo
    val admins get() = Roles.admins(id, founderKey, info?.grants ?: emptyList())
    fun roleOf(pub: String) = Roles.role(pub, founderKey, admins)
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
    /** Verbundene Musikdienste ("spotify"/"tidal") mit Zugangsdaten. Nur auf diesem Handy. */
    val music: Map<String, MusicToken> = emptyMap(),
    /** Laufende Anmeldung bei einem Musikdienst (Browser ist offen). */
    val pendingAuth: PendingAuth? = null,
    /** Zuletzt benutzte Ansicht des gemeinsamen Kalenders: "DAY", "WEEK" oder "MONTH". */
    val calendarView: String = "WEEK",
    /** Hell/Dunkel: "system", "light" oder "dark". */
    val theme: String = "system",
    /** Akzentfarbe (siehe ui/Common.kt). */
    val accent: String = "lila",
    /** Aussehen der App: "te" (Teenage-Engineering-Stil), "neu" (Nothing-Stil) oder "klassisch". */
    val design: String = "te",
    /** Signalfarbe im Nothing-Design (siehe ui/Design.kt). */
    val signal: String = "rot",
    /** Signalfarbe im TE-Design. */
    val teSignal: String = "orange",
    /** Farben für frei/belegt im TE-Design. */
    val teSlotColors: String = "te",
    /** Farben für frei/belegt: "gruenrot" oder "blauorange". */
    val slotColors: String = "gruenrot",
    /** Feste Proben in den eigenen Kalender schreiben? null = noch nicht gefragt. */
    val writeCalendar: Boolean? = null,
    /** Kalender, in den geschrieben wird. */
    val writeCalendarId: Long? = null,
    /** Von BandPlan geschriebene Termine: "bandId/vorschlagsId" → Termin. */
    val written: Map<String, WrittenEvent> = emptyMap(),
)
