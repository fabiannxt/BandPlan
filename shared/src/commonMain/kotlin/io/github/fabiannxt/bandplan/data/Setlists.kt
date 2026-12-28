package io.github.fabiannxt.bandplan.data

import kotlinx.serialization.Serializable

/** Ein Song. [key] verbindet denselben Song über Spotify/Tidal hinweg (meist „isrc:…“). */
@Serializable
data class SongInfo(
    val key: String,
    val title: String,
    val artist: String = "",
    val durationMs: Long = 0,
    val isrc: String? = null,
    val spotifyId: String? = null,
    val tidalId: String? = null,
    /** Adresse des Album-Covers (Spotify/Tidal), falls bekannt. */
    val coverUrl: String? = null,
) {
    /** Eigener Song aus den Demos (Schlüssel „demo:<id>“) – wird nicht mit Spotify/Tidal abgeglichen. */
    val demoId: String? get() = key.removePrefix("demo:").takeIf { key.startsWith("demo:") }
}

/** Mein Beitrag zu einem Song einer Liste: wann hinzugefügt/entfernt, Position. */
@Serializable
data class SongMark(
    val song: SongInfo,
    val added: Long = 0,
    val removed: Long = 0,
    val order: Double = 0.0,
    val orderAt: Long = 0,
)

/**
 * Mein Beitrag zu einer gemeinsamen Liste. Jedes Mitglied speichert nur seine eigenen
 * Änderungen mit Zeitstempel; alle Handys führen sie gleich zusammen (siehe [Setlists.merge]).
 * So kann jeder gleichzeitig ändern, ohne andere zu überschreiben.
 */
@Serializable
data class SetlistPart(
    val id: String,
    /** > 0: Ich habe die Liste angelegt (Zeitpunkt). */
    val created: Long = 0,
    val title: String? = null,
    val titleAt: Long = 0,
    val deletedAt: Long = 0,
    val songs: Map<String, SongMark> = emptyMap(),
)

/** Verknüpfung einer Liste mit meiner Playlist bei Spotify oder Tidal. */
@Serializable
data class PlaylistLink(
    /** "spotify" oder "tidal"; beim Partner in einem Paar dessen Konto-Schlüssel ([Pairs]) */
    val service: String,
    val playlistId: String,
    /** Song-Schlüssel, die beim letzten Abgleich in beiden waren. */
    val known: Set<String> = emptySet(),
    /** Titel der Playlist beim letzten Abgleich. */
    val title: String = "",
    /** Spotify: Versionskennung der Playlist beim letzten Abgleich (spart Abfragen). */
    val snapshot: String? = null,
    /** Stand der Band-Liste beim letzten Abgleich. */
    val bandHash: Int = 0,
    /** Reihenfolge der Song-Schlüssel beim letzten Abgleich (erkennt Umsortieren dort). */
    val order: List<String> = emptyList(),
    /** Song-ID beim Dienst → Song-Schlüssel in BandPlan (sicheres Wiedererkennen). */
    val ids: Map<String, String> = emptyMap(),
    /** Paare: Änderungsstand beim letzten Abgleich im Hintergrund ([MusicService.stamp]) */
    val stamp: String? = null,
)

/** Schlüssel in [Band.myLinks]: eine Liste kann mit Spotify UND Tidal verknüpft sein. */
fun linkKey(listId: String, service: String) = "$listId|$service"

/** Alle Verknüpfungen einer Liste (Dienst → Verknüpfung). */
fun Band.linksFor(listId: String): Map<String, PlaylistLink> =
    myLinks.filterKeys { it.startsWith("$listId|") }.values.associateBy { it.service }

/** Zusammengeführte Liste, wie sie alle sehen. */
data class SetlistView(
    val id: String,
    val title: String,
    val creatorId: String?,
    val creatorName: String,
    val created: Long,
    val songs: List<SongInfo>,
    /** Position je Song (gleiche Reihenfolge wie [songs]), zum Verschieben. */
    val orders: List<Double> = emptyList(),
)

object Setlists {
    /** Alle Beiträge zu Listen (Mitglieds-ID, öffentlicher Schlüssel, Beitrag). */
    private fun parts(band: Band, me: Profile): List<Triple<String, String, SetlistPart>> =
        band.mySetlists.map { Triple(me.id, me.pub, it) } +
            band.members.values.flatMap { m -> m.setlists.map { Triple(m.id, m.pub, it) } }

    /** Alle (nicht gelöschten) Listen der Band, neueste zuerst. */
    fun merge(band: Band, me: Profile): List<SetlistView> {
        val names = mapOf(me.id to me.name) + band.members.mapValues { it.value.name }
        return parts(band, me).groupBy { it.third.id }.mapNotNull { (id, all) ->
            val creatorEntry = all.filter { it.third.created > 0 }.minByOrNull { it.third.created }
            val creatorId = creatorEntry?.first
            // Löschen zählt nur von Ersteller, Gründer oder Co-Gründer
            val deleted = all.any { (who, pub, part) ->
                part.deletedAt > 0 && (who == creatorId || band.roleOf(pub) != Role.MEMBER)
            }
            if (deleted) return@mapNotNull null
            val title = all.filter { it.third.title != null }.maxByOrNull { it.third.titleAt }?.third?.title ?: "Liste"
            val marks = all.flatMap { it.third.songs.values }
            val songs = marks.groupBy { it.song.key }.mapNotNull { (_, ms) ->
                val added = ms.maxOf { it.added }
                val removed = ms.maxOf { it.removed }
                if (added <= removed) return@mapNotNull null
                val info = ms.filter { it.added > 0 }.maxBy { it.added }.song
                val order = ms.maxBy { it.orderAt }.order
                Triple(info, order, added)
            }.sortedWith(compareBy({ it.second }, { it.third }))
            SetlistView(
                id = id,
                title = title,
                creatorId = creatorId,
                creatorName = creatorId?.let { names[it] } ?: "?",
                created = creatorEntry?.third?.created ?: 0,
                songs = songs.map { it.first },
                orders = songs.map { it.second },
            )
        }.sortedByDescending { it.created }
    }

    /** IDs gelöschter Listen (für das Aufräumen verknüpfter Playlists). */
    fun deletedIds(band: Band, me: Profile): Set<String> {
        val alive = merge(band, me).map { it.id }.toSet()
        return parts(band, me).map { it.third.id }.toSet() - alive
    }

    // ── Eigene Änderungen (immer mit Zeitstempel) ──

    private fun upsert(mine: List<SetlistPart>, id: String, change: (SetlistPart) -> SetlistPart): List<SetlistPart> =
        if (mine.any { it.id == id }) mine.map { if (it.id == id) change(it) else it }
        else mine + change(SetlistPart(id))

    fun create(mine: List<SetlistPart>, id: String, title: String, now: Long) =
        upsert(mine, id) { it.copy(created = now, title = title, titleAt = now) }

    fun rename(mine: List<SetlistPart>, id: String, title: String, now: Long) =
        upsert(mine, id) { it.copy(title = title, titleAt = now) }

    fun delete(mine: List<SetlistPart>, id: String, now: Long) =
        upsert(mine, id) { it.copy(deletedAt = now) }

    /** Song ans Ende setzen ([order] = größte bisherige Position + 1). */
    fun addSong(mine: List<SetlistPart>, id: String, song: SongInfo, order: Double, now: Long) =
        upsert(mine, id) { p ->
            val old = p.songs[song.key]
            p.copy(songs = p.songs + (song.key to SongMark(song, added = now, removed = old?.removed ?: 0, order = order, orderAt = now)))
        }

    /** Cover und fehlende Angaben zu einem eigenen Eintrag ergänzen, der noch keins hat (sonst unverändert). */
    fun addCover(mine: List<SetlistPart>, id: String, info: SongInfo): List<SetlistPart> = mine.map { p ->
        val old = p.songs[info.key]
        if (p.id != id || old == null || old.song.coverUrl != null || info.coverUrl == null) p
        else p.copy(
            songs = p.songs + (
                info.key to old.copy(
                    song = old.song.copy(
                        coverUrl = info.coverUrl,
                        durationMs = if (old.song.durationMs > 0) old.song.durationMs else info.durationMs,
                        isrc = old.song.isrc ?: info.isrc,
                        spotifyId = old.song.spotifyId ?: info.spotifyId,
                        tidalId = old.song.tidalId ?: info.tidalId,
                    ),
                )
                ),
        )
    }

    fun removeSong(mine: List<SetlistPart>, id: String, song: SongInfo, now: Long) =
        upsert(mine, id) { p ->
            val old = p.songs[song.key] ?: SongMark(song)
            p.copy(songs = p.songs + (song.key to old.copy(removed = now)))
        }

    /** Entfernte Songs (eigene Einträge): nur Schlüssel und Titel behalten, spart Platz im Bandstand. */
    fun slimRemoved(mine: List<SetlistPart>, id: String, except: Set<String> = emptySet()): List<SetlistPart> = mine.map { p ->
        if (p.id != id) p else p.copy(
            songs = p.songs.mapValues { (_, m) ->
                if (m.added > m.removed || m.song.key in except) m else m.copy(song = SongInfo(m.song.key, m.song.title))
            },
        )
    }

    fun moveSong(mine: List<SetlistPart>, id: String, song: SongInfo, order: Double, now: Long) =
        upsert(mine, id) { p ->
            val old = p.songs[song.key] ?: SongMark(song)
            p.copy(songs = p.songs + (song.key to old.copy(order = order, orderAt = now)))
        }

    /**
     * Übernimmt Änderungen aus Spotify/Tidal in die eigenen Einträge:
     * neue Songs, entfernte Songs und eine neue Reihenfolge.
     * [remote] = Songs der Playlist in ihrer Reihenfolge (Schlüssel wie in BandPlan).
     * [known]/[lastOrder] = Stand beim letzten Abgleich.
     */
    fun fromRemote(
        mine: List<SetlistPart>, view: SetlistView, remote: List<SongInfo>,
        known: Set<String>, lastOrder: List<String>, now: Long,
    ): List<SetlistPart> {
        var out = mine
        val remoteKeys = remote.map { it.key }
        val remoteSet = remoteKeys.toSet()
        val band = view.songs.toMutableList()
        // Entfernt (war beim letzten Mal da, jetzt nicht mehr)
        band.filter { it.key in known && it.key !in remoteSet }.forEach { s ->
            out = removeSong(out, view.id, s, now)
            band.remove(s)
        }
        // Neu hinzugefügt (unbekannte Einträge ohne Titel nicht übernehmen)
        var next = (view.orders.maxOrNull() ?: 0.0) + 1
        val bandKeys = band.map { it.key }.toSet()
        remote.filter { it.key !in known && it.key !in bandKeys && it.title != "?" }.forEach { s ->
            out = addSong(out, view.id, s, next++, now)
            band += s
        }
        // Umsortiert? Nur Songs vergleichen, die in beiden und beim letzten Abgleich da waren
        val common = remoteKeys.filter { k -> k in lastOrder && band.any { it.key == k } }
        val before = lastOrder.filter { it in common.toSet() }
        if (common.size > 1 && common != before) {
            // Plätze der gemeinsamen Songs in remote-Reihenfolge neu belegen, der Rest bleibt
            val queue = ArrayDeque(common)
            val commonSet = common.toSet()
            val sorted = band.map { s ->
                if (s.key in commonSet) queue.removeFirst().let { k -> band.first { it.key == k } } else s
            }
            sorted.forEachIndexed { i, s -> out = moveSong(out, view.id, s, (i + 1).toDouble(), now) }
        }
        return out
    }

    /** Gesamtdauer einer Liste. */
    fun totalMs(list: SetlistView) = list.songs.sumOf { it.durationMs }
}

/** Schlüssel eines Songs: über ISRC (dienstübergreifend gleich), sonst Dienst + ID. */
fun songKey(isrc: String?, service: String, id: String) =
    isrc?.takeIf { it.isNotBlank() }?.let { "isrc:${it.uppercase()}" } ?: "$service:$id"
