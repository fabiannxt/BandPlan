package io.github.fabiannxt.bandplan.data

import kotlinx.serialization.Serializable

/** Eigenes Profil. Liegt nur auf diesem Handy. */
@Serializable
data class Profile(
    val id: String,
    val name: String,
    /** Kleines Profilbild als Base64-JPEG. */
    val photo: String? = null,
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
)

/** Eigener Termin mit Titel. Bleibt nur auf diesem Handy. */
@Serializable
data class OwnEvent(
    val s: Long,
    val e: Long,
    val title: String,
    val allDay: Boolean,
    val busy: Boolean,
)

@Serializable
data class Band(
    /** Raum-Kennung auf dem Server (Hash des Schlüssels). */
    val id: String,
    val name: String,
    /** Geheimer Band-Schlüssel (Base64). Nur Mitglieder kennen ihn. */
    val key: String,
    /** Die anderen Mitglieder (ohne mich). */
    val members: Map<String, MemberState> = emptyMap(),
    /** Meine belegten Zeiten, wie ich sie mit dieser Band geteilt habe. */
    val myBusy: List<Busy> = emptyList(),
    /** Wann ich meinen Kalender zuletzt mit dieser Band geteilt habe. 0 = noch nie. */
    val mySynced: Long = 0,
)

@Serializable
data class AppData(
    val version: Int = 1,
    val profile: Profile? = null,
    val bands: List<Band> = emptyList(),
    /** Ausgewählte Kalender. null = alle sichtbaren. */
    val calendars: Set<Long>? = null,
    /** Die Band, die gerade angezeigt wird. null = die erste. */
    val currentBand: String? = null,
    /** Meine Termine mit Titel (wird nie geteilt). */
    val ownEvents: List<OwnEvent> = emptyList(),
    /** Wann ich zuletzt meinen Kalender geladen habe. 0 = noch nie. */
    val ownSynced: Long = 0,
)
