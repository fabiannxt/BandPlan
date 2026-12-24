package io.github.fabiannxt.bandplan.data

import kotlinx.serialization.Serializable

/*
 * Demos mit Tonspuren und Versionsverlauf.
 *
 * Wie bei den Setlists schreibt jedes Mitglied nur seinen eigenen Beitrag ([DemoPart]);
 * die App setzt daraus den gemeinsamen Stand zusammen. Hochgeladene Versionen werden nie
 * überschrieben, nur ergänzt – so geht nichts verloren. „Wiederherstellen“ legt eine neue
 * Version an, die auf dieselbe Datei zeigt.
 *
 * Die Audiodateien selbst liegen verschlüsselt im Dateispeicher (siehe [FileStore]);
 * hier stehen nur ihre Kennungen.
 */

/** Eine verschlüsselt abgelegte Audiodatei. */
@Serializable
data class DemoFile(
    /** Zufällige Kennung (32 Hex-Zeichen), zugleich Dateiname im Speicher. */
    val id: String,
    /** Größe der verschlüsselten Datei in Bytes. */
    val size: Long,
    /** Dateiendung zum Abspielen, z. B. "m4a" oder "mp3". */
    val ext: String,
    val durationMs: Long = 0,
)

/** Eine Tonspur (z. B. Bass). Gleiche ID bei allen; neueste Änderung gewinnt. */
@Serializable
data class TrackDef(
    val id: String,
    val name: String,
    /** Symbol-Kennung, siehe ui/Instruments.kt */
    val icon: String,
    val order: Double,
    val at: Long,
    val deletedAt: Long = 0,
)

/** Eine hochgeladene Version einer Tonspur. */
@Serializable
data class TrackUpload(
    val id: String,
    val trackId: String,
    val file: DemoFile,
    val at: Long,
    /** Mitglieds-ID */
    val by: String,
    val note: String = "",
    /** Bei „Wiederherstellen“: die ursprüngliche Version. */
    val restoredFrom: String? = null,
)

/** Ein benannter Stand: welche Version jeder Spur damals aktuell war. */
@Serializable
data class DemoSnapshot(
    val id: String,
    val name: String,
    val at: Long,
    val by: String,
    /** Spur-ID → Upload-ID */
    val picks: Map<String, String>,
)

/**
 * Teil eines Abschnitts: bei Akkorden eine Progression (Takte + Wiederholungen),
 * bei Tabs eine Spur für ein Instrument ("lead", "rhythm", "bass").
 */
@Serializable
data class SheetPart(
    val id: String,
    val instrument: String = "",
    val text: String = "",
    val bars: List<List<String>> = emptyList(),
    val repeat: Int = 1,
    /** Anschlagmuster: D = ab ↓, U = auf ↑, - = Pause, x = gedämpft */
    val strum: String = "",
)

/**
 * Ein Abschnitt auf einem Notenblatt eines Demos: Songtext, Akkorde oder Tabs.
 * Jede Änderung ersetzt den Abschnitt (neuestes [at] gewinnt, auch über Mitglieder hinweg).
 */
@Serializable
data class SheetSection(
    val id: String,
    /** "lyrics", "chords" oder "tabs" */
    val sheet: String,
    /** "verse", "chorus", "bridge", "interlude", "intro", "outro" oder "custom" */
    val kind: String,
    /** Name bei „custom“ */
    val label: String = "",
    val order: Double,
    /** Songtext bzw. Tabs */
    val text: String = "",
    /** Akkorde: Takte, je Takt eine Liste von Akkorden */
    val bars: List<List<String>> = emptyList(),
    /** Akkorde: wie oft der Abschnitt gespielt wird */
    val repeat: Int = 1,
    val at: Long = 0,
    val deleted: Boolean = false,
    /** Akkord-Progressionen bzw. Tab-Spuren (neu; ältere Abschnitte nutzen bars/text) */
    val parts: List<SheetPart> = emptyList(),
) {
    /** Teile, auch für ältere Abschnitte ohne [parts] (aus bars/text übernommen). */
    val allParts: List<SheetPart>
        get() = when {
            parts.isNotEmpty() -> parts
            sheet == "chords" && bars.isNotEmpty() -> listOf(SheetPart("p0", bars = bars, repeat = repeat))
            sheet == "tabs" && text.isNotBlank() -> listOf(SheetPart("p0", instrument = "lead", text = text))
            else -> emptyList()
        }
}

/** Eintrag im Verlauf: ein Mitglied hat ein Notenblatt bearbeitet. */
@Serializable
data class SheetEdit(
    /** "lyrics", "chords" oder "tabs" */
    val sheet: String,
    val at: Long,
    /** true = Blatt war vorher leer */
    val added: Boolean = false,
    /** Tabs: betroffene Instrumente ("rhythm", "lead", "bass") */
    val instruments: List<String> = emptyList(),
)

/** Beitrag eines Mitglieds zu einem Demo. */
@Serializable
data class DemoPart(
    val id: String,
    val created: Long = 0,
    val title: String = "",
    val titleAt: Long = 0,
    val deletedAt: Long = 0,
    val tracks: Map<String, TrackDef> = emptyMap(),
    val uploads: List<TrackUpload> = emptyList(),
    val snapshots: List<DemoSnapshot> = emptyList(),
    /** Gelöschte Stände: ID → Zeitpunkt */
    val removedSnapshots: Map<String, Long> = emptyMap(),
    /** Songtext, Akkorde, Tabs (eigene zuletzt gespeicherte Abschnitte) */
    val sections: List<SheetSection> = emptyList(),
    /** Verlauf der eigenen Notenblatt-Änderungen (neueste zuletzt, begrenzt) */
    val sheetLog: List<SheetEdit> = emptyList(),
    /** Tonart wie ein Akkord: "G" = G-Dur, "Em" = e-Moll, "" = keine; neueste Angabe gewinnt */
    val songKey: String = "",
    val songKeyAt: Long = 0,
    /** Tempo in Schlägen pro Minute, 0 = nicht angegeben; neueste Angabe gewinnt */
    val bpm: Int = 0,
    /** Genaues Tempo in Hundertsteln (92,5 → 9250), 0 = nur [bpm]; ältere Versionen lesen nur ganze Zahlen */
    val bpmFine: Int = 0,
    val bpmAt: Long = 0,
    /** Notizen und Ideen zum Song (eigene Fassungen; neueste je ID gewinnt) */
    val notes: List<DemoNote> = emptyList(),
    /** Kommentare mit Zeitmarke an Aufnahmen (eigene Fassungen; neueste je ID gewinnt) */
    val comments: List<TrackComment> = emptyList(),
    /** Gelöschte Aufnahmen (Versionen): Upload-ID → Zeitpunkt */
    val removedUploads: Map<String, Long> = emptyMap(),
    /** Ältere Versionen wieder nach oben geschoben (Aufnahme-ID → Zeitpunkt), statt sie zu kopieren */
    val promoted: Map<String, Long> = emptyMap(),
    /** Platz in der Demo-Liste (per Ziehen geändert; neueste Angabe gewinnt) */
    val position: Double = 0.0,
    val positionAt: Long = 0,
    /** Song als „Fertig“ markiert (gewünscht 21.12.2026); sonst „In Arbeit“. Neueste Angabe gewinnt. */
    val finished: Boolean = false,
    val finishedAt: Long = 0,
    /** Versatz je Aufnahme (Upload-ID → ms), für Aufnahmen zu laufender Musik; neueste Angabe gewinnt */
    val offsets: Map<String, OffsetMark> = emptyMap(),
    /** Nur Songideen: zusammengelegt mit dieser Idee bzw. „demo:<id>“ = in Demo umgewandelt ([Ideas]) */
    val movedTo: String = "",
    val movedAt: Long = 0,
    /** Antworten auf Kommentare und Notizen (eigene Fassungen; neueste je ID gewinnt) */
    val replies: List<CommentReply> = emptyList(),
    /** Wo in einer Aufnahme die erste „Eins“ liegt (Upload-ID → ms), fürs Loop-Raster; neueste gewinnt */
    val downbeats: Map<String, OffsetMark> = emptyMap(),
)

/** Antwort auf einen Kommentar oder eine Notiz; zusammen ergeben sie eine Unterhaltung. */
@Serializable
data class CommentReply(
    val id: String,
    /** Kommentar oder Notiz, zu der die Antwort gehört */
    val parentId: String,
    val text: String,
    val by: String = "",
    val created: Long = 0,
    val at: Long = 0,
    val deleted: Boolean = false,
)

/** Versatz einer Aufnahme: positiv = später, negativ = früher. */
@Serializable
data class OffsetMark(val ms: Long, val at: Long)

/** Kommentar an einer Stelle einer Aufnahme, z. B. „1:23 – Bass hier zu laut“. */
@Serializable
data class TrackComment(
    val id: String,
    /** Aufnahme (Version), zu der der Kommentar gehört */
    val uploadId: String,
    /** Stelle in Millisekunden */
    val posMs: Long,
    val text: String,
    val by: String = "",
    val created: Long = 0,
    val at: Long = 0,
    val deleted: Boolean = false,
    /** Abgehakt (erscheint auch bei den Notizen) */
    val done: Boolean = false,
)

/** Eine Notiz/Idee zu einem Song, abhakbar. */
@Serializable
data class DemoNote(
    val id: String,
    val text: String,
    val done: Boolean = false,
    /** Wer die Notiz angelegt hat (Mitglieds-ID) */
    val by: String = "",
    val created: Long = 0,
    val at: Long = 0,
    val deleted: Boolean = false,
    /** Audio-Notiz (gewünscht 18.12.2026): verschlüsselte Aufnahme, Text = Beschreibung */
    val audio: DemoFile? = null,
)

/** Zusammengesetzte Ansicht eines Demos. */
data class DemoView(
    val id: String,
    val title: String,
    val creatorId: String?,
    val created: Long,
    /** Sichtbare Spuren, sortiert; „Gesamt“ zuerst. */
    val tracks: List<TrackDef>,
    /** Alle Versionen, neueste zuerst. */
    val uploads: List<TrackUpload>,
    /** Gespeicherte Stände, neueste zuerst. */
    val snapshots: List<DemoSnapshot>,
    /** Alle sichtbaren Notenblatt-Abschnitte (alle Blätter), sortiert. */
    val sections: List<SheetSection> = emptyList(),
    /** Notenblatt-Änderungen: Mitglieds-ID → Eintrag, neueste zuerst. */
    val sheetEdits: List<Pair<String, SheetEdit>> = emptyList(),
    /** Tonart ("G", "Em" …), "" = keine */
    val songKey: String = "",
    /** Tempo, 0 = keins (auch 92,5) */
    val bpm: Double = 0.0,
    /** Notizen, offene zuerst (älteste oben), dann erledigte */
    val notes: List<DemoNote> = emptyList(),
    /** Kommentare an Aufnahmen, nach Stelle sortiert */
    val comments: List<TrackComment> = emptyList(),
    /** Sortierschlüssel in der Liste (kleiner = weiter oben) */
    val sortKey: Double = 0.0,
    /** Wann eine Version zuletzt wieder nach oben geschoben wurde (Aufnahme-ID → Zeit) */
    val promoted: Map<String, Long> = emptyMap(),
    /** Als „Fertig“ markiert (sonst „In Arbeit“), seit wann und von wem (Mitglieds-ID) */
    val finished: Boolean = false,
    val finishedAt: Long = 0,
    val finishedBy: String? = null,
    /** Versatz je Aufnahme in ms (nur gesetzte) */
    val offsets: Map<String, Long> = emptyMap(),
    /** Antworten auf Kommentare und Notizen, älteste zuerst */
    val replies: List<CommentReply> = emptyList(),
    /** Erste „Eins“ je Aufnahme (nur gesetzte) */
    val downbeats: Map<String, OffsetMark> = emptyMap(),
) {
    /** Unterhaltung zu einem Kommentar oder einer Notiz */
    fun repliesTo(parentId: String) = replies.filter { it.parentId == parentId }

    /** Geht [r] an mich? Der Kommentar ist von mir oder ich habe vorher schon mitgeredet. */
    fun answersMe(r: CommentReply, mine: (String) -> Boolean): Boolean {
        val author = comments.firstOrNull { it.id == r.parentId }?.by ?: notes.firstOrNull { it.id == r.parentId }?.by
        return !mine(r.by) && (author != null && mine(author) ||
            replies.any { it.parentId == r.parentId && it.created < r.created && mine(it.by) })
    }

    /**
     * Welche Aufnahme eine Zeit in einer Notiz meint: Notizen gehören zum ganzen Song, also
     * „Gesamt“, sonst die erste Spur mit Aufnahme.
     */
    val songUpload: TrackUpload? get() = current[Demos.MIX] ?: tracks.firstNotNullOfOrNull { current[it.id] }

    /**
     * Die „Eins“ im Mischpult: Alle Spuren laufen gemeinsam, deshalb zählt die zuletzt gesetzte
     * Angabe einer der [trackIds], verschoben um den Versatz dieser Spur.
     */
    fun mixDownbeat(trackIds: List<String>): Long? = trackIds.mapNotNull { current[it] }
        .filter { it.id in downbeats }.maxByOrNull { downbeats.getValue(it.id).at }
        ?.let { downbeats.getValue(it.id).ms + (offsets[it.id] ?: 0) }

    /** Umgekehrt: Stelle [ms] im Mischpult als „Eins“ für jede der [trackIds] (Upload-ID → ms) */
    fun mixDownbeatMarks(trackIds: List<String>, ms: Long): Map<String, Long> =
        trackIds.mapNotNull { current[it] }.associate { it.id to ms - (offsets[it.id] ?: 0) }

    /** Versatz der aktuellen Aufnahme einer Spur in ms */
    fun offsetOf(trackId: String): Long = current[trackId]?.let { offsets[it.id] } ?: 0

    /** Platz in der Reihenfolge: hochgeladen oder zuletzt wieder nach oben geschoben */
    fun shownAt(u: TrackUpload) = maxOf(u.at, promoted[u.id] ?: 0)

    /** Wann zuletzt jemand anderes als [me] etwas geändert hat (Aufnahme, Kommentar, Notiz, Blatt). */
    fun lastActivityBy(others: (String) -> Boolean): Long = listOfNotNull(
        uploads.filter { others(it.by) }.maxOfOrNull { it.at },
        comments.filter { others(it.by) }.maxOfOrNull { it.created },
        notes.filter { others(it.by) }.maxOfOrNull { it.created },
        replies.filter { others(it.by) }.maxOfOrNull { it.created },
        sheetEdits.filter { others(it.first) }.maxOfOrNull { it.second.at },
    ).maxOrNull() ?: 0

    /** Wie viele neue Dinge von anderen seit [since] (Aufnahmen, Kommentare, Notizen, Text-Änderungen). */
    fun newCountBy(others: (String) -> Boolean, since: Long): Int =
        uploads.count { others(it.by) && it.at > since } +
            comments.count { others(it.by) && it.created > since } +
            notes.count { others(it.by) && it.created > since } +
            replies.count { others(it.by) && it.created > since } +
            sheetEdits.count { others(it.first) && it.second.at > since }

    fun commentsOf(uploadId: String) = comments.filter { it.uploadId == uploadId }

    fun sheet(name: String) = sections.filter { it.sheet == name }

    /** Aktuelle Version je Spur. */
    val current: Map<String, TrackUpload> =
        uploads.groupBy { it.trackId }.mapValues { (_, list) -> list.maxBy { shownAt(it) } }

    /** Versionen einer Spur, oben die aktuelle */
    fun historyOf(trackId: String) = uploads.filter { it.trackId == trackId }.sortedByDescending { shownAt(it) }

    fun upload(id: String) = uploads.firstOrNull { it.id == id }

    /** Speicherbedarf aller Dateien (jede Datei nur einmal gezählt). */
    val bytes: Long get() = uploads.map { it.file }.distinctBy { it.id }.sumOf { it.size }

    /** Speicher der Audio-Notizen dieses Songs */
    val noteBytes: Long get() = notes.mapNotNull { it.audio }.distinctBy { it.id }.sumOf { it.size }
}

object Demos {
    const val MIX = "mix"

    /** Spuren, die jedes neue Demo hat (feste IDs, damit alle Mitglieder dieselben meinen). */
    fun defaultTracks(now: Long) = listOf(
        TrackDef(MIX, "Gesamt", "mix", 0.0, now),
        TrackDef("bass", "Bass", "bass", 1.0, now),
        TrackDef("guitar", "Gitarre", "guitar", 2.0, now),
        TrackDef("drums", "Schlagzeug", "drums", 3.0, now),
        TrackDef("vocals", "Gesang", "vocals", 4.0, now),
    )

    private fun parts(band: Band, me: Profile): List<Triple<String, String, DemoPart>> =
        band.myDemos.map { Triple(me.id, me.pub, it) } +
            band.members.values.flatMap { m -> m.demos.map { Triple(m.id, m.pub, it) } }

    fun merge(band: Band, me: Profile): List<DemoView> =
        parts(band, me).groupBy { it.third.id }.mapNotNull { (id, all) ->
            val creator = all.filter { it.third.created > 0 }.minByOrNull { it.third.created }
            val creatorId = creator?.first
            // Löschen zählt nur von Ersteller, Gründer oder Co-Gründer
            if (all.any { (who, pub, p) -> p.deletedAt > 0 && (who == creatorId || band.roleOf(pub) != Role.MEMBER) }) {
                return@mapNotNull null
            }
            val ps = all.map { it.third }
            val title = ps.filter { it.titleAt > 0 }.maxByOrNull { it.titleAt }?.title ?: "?"
            val tracks = ps.flatMap { it.tracks.values }.groupBy { it.id }
                .map { (_, defs) -> defs.maxBy { it.at } }
                .filter { it.deletedAt == 0L }
                .sortedWith(compareBy({ it.order }, { it.name }))
            val removed = ps.flatMap { it.removedSnapshots.keys }.toSet()
            // Gelöschte Aufnahmen: zählt von dem, der sie hochgeladen hat, oder von Gründer/Co-Gründer
            val allUploads = ps.flatMap { it.uploads }.distinctBy { it.id }
            val goneUploads = all.flatMap { (who, pub, p) ->
                p.removedUploads.keys.filter { id ->
                    val u = allUploads.firstOrNull { it.id == id }
                    u != null && (u.by == who || band.roleOf(pub) != Role.MEMBER)
                }
            }.toSet()
            val promoted = ps.flatMap { it.promoted.entries }.groupBy { it.key }
                .mapValues { (_, l) -> l.maxOf { it.value } }
            val notes = ps.flatMap { it.notes }.groupBy { it.id }.map { (_, l) -> l.maxBy { it.at } }
                .filter { !it.deleted }
                .sortedWith(compareBy({ it.done }, { it.created }))
            val comments = ps.flatMap { it.comments }.groupBy { it.id }.map { (_, l) -> l.maxBy { it.at } }
                .filter { !it.deleted && it.uploadId !in goneUploads }
                .sortedWith(compareBy({ it.posMs }, { it.created }))
            // Antworten verschwinden mit ihrem Kommentar bzw. ihrer Notiz
            val parents = (notes.map { it.id } + comments.map { it.id }).toSet()
            val status = all.filter { it.third.finishedAt > 0 }.maxByOrNull { it.third.finishedAt }
            DemoView(
                id = id,
                title = title,
                creatorId = creatorId,
                created = creator?.third?.created ?: 0,
                tracks = tracks,
                promoted = promoted,
                finished = status?.third?.finished == true,
                finishedAt = status?.third?.finishedAt ?: 0,
                finishedBy = status?.first,
                offsets = ps.flatMap { it.offsets.entries }.groupBy { it.key }
                    .mapValues { (_, l) -> l.maxBy { it.value.at }.value.ms },
                uploads = allUploads.filter { it.id !in goneUploads }
                    .sortedByDescending { maxOf(it.at, promoted[it.id] ?: 0) },
                snapshots = ps.flatMap { it.snapshots }.distinctBy { it.id }
                    .filter { it.id !in removed }.sortedByDescending { it.at },
                sections = ps.flatMap { it.sections }.groupBy { it.id }
                    .map { (_, all) -> all.maxBy { it.at } }
                    .filter { !it.deleted }
                    .sortedBy { it.order },
                sheetEdits = all.flatMap { (who, _, p) ->
                    // Ältere Stände ohne Verlauf: letzte Änderung je Blatt aus den Abschnitten
                    val log = p.sheetLog.ifEmpty {
                        p.sections.filter { it.at > 0 }.groupBy { it.sheet }
                            .map { (sheet, list) -> SheetEdit(sheet, list.maxOf { it.at }) }
                    }
                    log.map { who to it }
                }.distinct().sortedByDescending { it.second.at },
                songKey = ps.filter { it.songKeyAt > 0 }.maxByOrNull { it.songKeyAt }?.songKey ?: "",
                bpm = ps.filter { it.bpmAt > 0 }.maxByOrNull { it.bpmAt }?.let { if (it.bpmFine > 0) it.bpmFine / 100.0 else it.bpm.toDouble() } ?: 0.0,
                notes = notes,
                comments = comments,
                replies = ps.flatMap { it.replies }.groupBy { it.id }.map { (_, l) -> l.maxBy { it.at } }
                    .filter { !it.deleted && it.parentId in parents }
                    .sortedBy { it.created },
                downbeats = ps.flatMap { it.downbeats.entries }.groupBy { it.key }
                    .mapValues { (_, l) -> l.maxBy { it.value.at }.value },
                // Selbst einsortiert: fester Platz; sonst neueste zuerst (vor allen einsortierten)
                sortKey = ps.filter { it.positionAt > 0 }.maxByOrNull { it.positionAt }?.position
                    ?: -((creator?.third?.created ?: 0) / 1000.0),
            )
        }.sortedBy { it.sortKey }

    // ── Eigene Änderungen ──

    private fun upsert(mine: List<DemoPart>, id: String, change: (DemoPart) -> DemoPart): List<DemoPart> =
        if (mine.any { it.id == id }) mine.map { if (it.id == id) change(it) else it }
        else mine + change(DemoPart(id))

    fun create(mine: List<DemoPart>, id: String, title: String, now: Long) = upsert(mine, id) {
        it.copy(created = now, title = title, titleAt = now, tracks = defaultTracks(now).associateBy { t -> t.id })
    }

    fun rename(mine: List<DemoPart>, id: String, title: String, now: Long) =
        upsert(mine, id) { it.copy(title = title, titleAt = now) }

    fun delete(mine: List<DemoPart>, id: String, now: Long) = upsert(mine, id) { it.copy(deletedAt = now) }

    /** Spur anlegen oder ändern (Name, Symbol). */
    fun setTrack(mine: List<DemoPart>, id: String, track: TrackDef) =
        upsert(mine, id) { it.copy(tracks = it.tracks + (track.id to track)) }

    fun deleteTrack(mine: List<DemoPart>, id: String, track: TrackDef, now: Long) =
        setTrack(mine, id, track.copy(at = now, deletedAt = now))

    /**
     * Sicherheitskopie: In jedem eigenen Teil eines Songs auch Titel und Spuren mitführen
     * (mit ihren ursprünglichen Zeitpunkten). Fehlt später der Stand des Erstellers
     * (z. B. Handy verloren), bleiben Titel und Spuren trotzdem für alle sichtbar.
     */
    fun backup(band: Band, me: Profile, mine: List<DemoPart>): List<DemoPart> {
        val others = band.members.values.flatMap { it.demos }.groupBy { it.id }
        return mine.map { p ->
            val all = others[p.id].orEmpty() + p
            val best = all.filter { it.titleAt > 0 }.maxByOrNull { it.titleAt }
            val tracks = all.flatMap { it.tracks.values }.groupBy { it.id }.mapValues { (_, d) -> d.maxBy { it.at } }
            p.copy(
                title = if (best != null && best.titleAt > p.titleAt) best.title else p.title,
                titleAt = maxOf(p.titleAt, best?.titleAt ?: 0),
                tracks = tracks,
            )
        }
    }

    /**
     * Mitglied wird entfernt (gewünscht 17.12.2026): Seine Demo-Beiträge (Songs, Spuren, Aufnahmen,
     * Kommentare, Notizen, Texte) übernimmt, wer entfernt – sonst verschwänden sie für alle, weil
     * der Stand entfernter Mitglieder nicht mehr gelesen wird. „von …“ bleibt erhalten.
     * Löschungen des Entfernten werden nur für seine eigenen Aufnahmen übernommen, damit sie durch
     * die Übernahme keine Gründer-Rechte bekommen.
     */
    fun adopt(mine: List<DemoPart>, theirs: List<DemoPart>, goneId: String): List<DemoPart> {
        val byId = mine.associateBy { it.id }.toMutableMap()
        theirs.forEach { t ->
            val ownUploads = t.uploads.filter { it.by == goneId }.map { it.id }.toSet()
            val tClean = t.copy(
                deletedAt = 0,
                removedUploads = t.removedUploads.filterKeys { it in ownUploads },
            )
            val m = byId[t.id]
            byId[t.id] = if (m == null) tClean else combine(m, tClean)
        }
        // Reihenfolge: eigene zuerst wie bisher, übernommene hinten an
        return mine.map { byId.getValue(it.id) } + theirs.map { it.id }.distinct().filter { id -> mine.none { it.id == id } }.map { byId.getValue(it) }
    }

    /** Zwei Fassungen desselben Songs zusammenlegen; je Eintrag gewinnt die neueste. */
    private fun combine(a: DemoPart, b: DemoPart): DemoPart {
        fun <T> newest(x: List<T>, y: List<T>, id: (T) -> String, at: (T) -> Long) =
            (x + y).groupBy(id).map { (_, all) -> all.maxBy(at) }
        val created = listOf(a.created, b.created).filter { it > 0 }.minOrNull() ?: 0
        return a.copy(
            created = created,
            title = if (b.titleAt > a.titleAt) b.title else a.title,
            titleAt = maxOf(a.titleAt, b.titleAt),
            tracks = (a.tracks.values + b.tracks.values).groupBy { it.id }.mapValues { (_, d) -> d.maxBy { it.at } },
            uploads = (a.uploads + b.uploads).distinctBy { it.id },
            snapshots = (a.snapshots + b.snapshots).distinctBy { it.id },
            removedSnapshots = b.removedSnapshots + a.removedSnapshots,
            sections = newest(a.sections, b.sections, { it.id }, { it.at }),
            sheetLog = (a.sheetLog + b.sheetLog).sortedBy { it.at },
            songKey = if (b.songKeyAt > a.songKeyAt) b.songKey else a.songKey,
            songKeyAt = maxOf(a.songKeyAt, b.songKeyAt),
            bpm = if (b.bpmAt > a.bpmAt) b.bpm else a.bpm,
            bpmFine = if (b.bpmAt > a.bpmAt) b.bpmFine else a.bpmFine,
            bpmAt = maxOf(a.bpmAt, b.bpmAt),
            notes = newest(a.notes, b.notes, { it.id }, { it.at }),
            comments = newest(a.comments, b.comments, { it.id }, { it.at }),
            replies = newest(a.replies, b.replies, { it.id }, { it.at }),
            downbeats = (a.downbeats.keys + b.downbeats.keys).associateWith { k ->
                listOfNotNull(a.downbeats[k], b.downbeats[k]).maxBy { it.at }
            },
            removedUploads = b.removedUploads + a.removedUploads,
            promoted = (a.promoted.keys + b.promoted.keys).associateWith { maxOf(a.promoted[it] ?: 0, b.promoted[it] ?: 0) },
            finished = if (b.finishedAt > a.finishedAt) b.finished else a.finished,
            finishedAt = maxOf(a.finishedAt, b.finishedAt),
            offsets = (a.offsets.keys + b.offsets.keys).associateWith { k ->
                listOfNotNull(a.offsets[k], b.offsets[k]).maxBy { it.at }
            },
            movedTo = if (b.movedAt > a.movedAt) b.movedTo else a.movedTo,
            movedAt = maxOf(a.movedAt, b.movedAt),
            position = if (b.positionAt > a.positionAt) b.position else a.position,
            positionAt = maxOf(a.positionAt, b.positionAt),
        )
    }

    /** Songs als „Fertig“ bzw. wieder „In Arbeit“ markieren */
    fun setFinished(mine: List<DemoPart>, id: String, on: Boolean, now: Long) =
        upsert(mine, id) { it.copy(finished = on, finishedAt = now) }

    /** Versatz einer Aufnahme setzen (begrenzt auf ±[MAX_MOVE_MS]) */
    fun setOffset(mine: List<DemoPart>, id: String, uploadId: String, ms: Long, now: Long) = upsert(mine, id) {
        it.copy(offsets = it.offsets + (uploadId to OffsetMark(ms.coerceIn(-MAX_MOVE_MS, MAX_MOVE_MS), now)))
    }

    /** So weit geht der Regler „Versatz“ (gleicht verzögerte Aufnahmen aus) … */
    const val MAX_OFFSET_MS = 500L
    /** … und so weit lässt sich eine Spur in der Wellenform verschieben */
    const val MAX_MOVE_MS = 30_000L

    /** Erste „Eins“ für eine oder mehrere Aufnahmen setzen ([marks]: Upload-ID → ms) */
    fun setDownbeats(mine: List<DemoPart>, id: String, marks: Map<String, Long>, now: Long) = upsert(mine, id) {
        it.copy(downbeats = it.downbeats + marks.mapValues { (_, ms) -> OffsetMark(ms, now) })
    }

    /** Antwort anlegen, ändern oder löschen (deleted = true) */
    fun saveReply(mine: List<DemoPart>, id: String, reply: CommentReply) =
        upsert(mine, id) { p -> p.copy(replies = p.replies.filter { it.id != reply.id } + reply) }

    private val timeMark = Regex("(?<![\\d:.,])(\\d{1,3}):([0-5]\\d)(?![\\d:])")

    /**
     * Zeiten wie „1:23“ in einem Text → Stelle in ms, zum Antippen. Uhrzeiten („19:30 Uhr“) und
     * alles hinter dem Ende der Aufnahme ([maxMs], 0 = unbekannt) zählen nicht.
     */
    fun timeMarks(text: String, maxMs: Long = 0): List<Pair<IntRange, Long>> = timeMark.findAll(text).mapNotNull { m ->
        val ms = (m.groupValues[1].toLong() * 60 + m.groupValues[2].toLong()) * 1000
        val clock = text.substring(m.range.last + 1).trimStart().startsWith("Uhr", ignoreCase = true)
        if (clock || (maxMs > 0 && ms >= maxMs)) null else m.range to ms
    }.toList()

    /**
     * Gefilterte Liste umsortiert: neue Gesamt-Reihenfolge. Die sichtbaren Songs ([moved], neue
     * Reihenfolge) tauschen nur untereinander die Plätze; ausgeblendete bleiben, wo sie sind.
     */
    fun mergeOrder(all: List<String>, moved: List<String>): List<String> {
        val set = moved.toSet()
        val queue = ArrayDeque(moved.filter { it in all })
        return all.map { if (it in set) queue.removeFirst() else it }
    }

    /** Neue Reihenfolge der Demo-Liste (IDs von oben nach unten) */
    fun setPositions(mine: List<DemoPart>, ids: List<String>, now: Long): List<DemoPart> =
        ids.foldIndexed(mine) { i, acc, id -> upsert(acc, id) { it.copy(position = i.toDouble(), positionAt = now) } }

    /** Neue Reihenfolge der Spuren (Gesamt bleibt oben) */
    fun setTrackOrder(mine: List<DemoPart>, id: String, tracks: List<TrackDef>, now: Long): List<DemoPart> =
        tracks.foldIndexed(mine) { i, acc, t -> setTrack(acc, id, t.copy(order = i + 1.0, at = now)) }

    /** Wird [name] in [text] mit „@Name“ erwähnt? */
    fun mentions(text: String, name: String): Boolean = mentionRanges(text, name).isNotEmpty()

    /**
     * Stellen von „@Name“ in [text] (Groß/klein egal), danach kein weiterer Buchstabe/Ziffer.
     * Ohne Regex: Das iPhone kennt `\p{L}` in regulären Ausdrücken nicht.
     */
    fun mentionRanges(text: String, name: String): List<IntRange> {
        val n = name.trim()
        if (n.isEmpty()) return emptyList()
        val needle = "@$n"
        val out = mutableListOf<IntRange>()
        var i = text.indexOf(needle, ignoreCase = true)
        while (i >= 0) {
            val end = i + needle.length
            if (end >= text.length || !text[end].isLetterOrDigit()) out += i until end
            i = text.indexOf(needle, i + 1, ignoreCase = true)
        }
        return out
    }

    fun setKey(mine: List<DemoPart>, id: String, key: String, now: Long) =
        upsert(mine, id) { it.copy(songKey = key, songKeyAt = now) }

    fun setBpm(mine: List<DemoPart>, id: String, bpm: Double, now: Long): List<DemoPart> {
        val fine = fineBpm(bpm)
        return upsert(mine, id) { it.copy(bpm = (fine + 50) / 100, bpmFine = fine, bpmAt = now) }
    }

    /** Tempo in Hundertsteln, im erlaubten Bereich; 0 = keins */
    fun fineBpm(bpm: Double): Int =
        if (bpm <= 0) 0 else kotlin.math.round(bpm.coerceIn(MIN_BPM.toDouble(), MAX_BPM.toDouble()) * 100).toInt()

    const val MIN_BPM = 20
    const val MAX_BPM = 400

    /** Notiz anlegen oder ändern (auch fremde: die eigene Fassung mit neuerem Zeitpunkt gewinnt) */
    fun saveNote(mine: List<DemoPart>, id: String, note: DemoNote) =
        upsert(mine, id) { p -> p.copy(notes = p.notes.filter { it.id != note.id } + note) }

    /** Aufnahme (Version) löschen: verschwindet aus dem Verlauf; die vorige wird wieder aktuell. */
    fun removeUpload(mine: List<DemoPart>, id: String, uploadId: String, now: Long) =
        upsert(mine, id) { it.copy(removedUploads = it.removedUploads + (uploadId to now)) }

    /** Darf [memberId] (mit Schlüssel [pub]) die Aufnahme [u] löschen? Eigene immer, sonst Gründer/Co-Gründer. */
    fun canRemoveUpload(band: Band, memberId: String, pub: String, u: TrackUpload) =
        u.by == memberId || band.roleOf(pub) != Role.MEMBER

    /** Kommentar anlegen, ändern oder löschen (deleted = true) */
    fun saveComment(mine: List<DemoPart>, id: String, comment: TrackComment) =
        upsert(mine, id) { p -> p.copy(comments = p.comments.filter { it.id != comment.id } + comment) }

    fun addUpload(mine: List<DemoPart>, id: String, upload: TrackUpload) =
        upsert(mine, id) { it.copy(uploads = it.uploads + upload) }

    fun addSnapshot(mine: List<DemoPart>, id: String, snapshot: DemoSnapshot) =
        upsert(mine, id) { it.copy(snapshots = it.snapshots + snapshot) }

    fun removeSnapshot(mine: List<DemoPart>, id: String, snapshotId: String, now: Long) =
        upsert(mine, id) { it.copy(removedSnapshots = it.removedSnapshots + (snapshotId to now)) }

    /**
     * Notenblatt speichern: geänderte und neue Abschnitte übernehmen, entfernte als gelöscht
     * markieren. [before] = Stand beim Öffnen, [after] = Entwurf beim Speichern.
     */
    fun saveSheet(
        mine: List<DemoPart>, id: String, before: List<SheetSection>, after: List<SheetSection>, now: Long,
    ) = upsert(mine, id) { part ->
        val old = before.associateBy { it.id }
        val changed = after.mapIndexedNotNull { i, s ->
            val placed = s.copy(order = i.toDouble())
            val prev = old[s.id]
            if (prev != null && prev.copy(at = 0) == placed.copy(at = 0)) null else placed.copy(at = now)
        }
        val gone = before.filter { b -> after.none { it.id == b.id } }.map { it.copy(deleted = true, at = now) }
        val updates = (changed + gone).associateBy { it.id }
        if (updates.isEmpty()) return@upsert part
        part.copy(
            sections = part.sections.filter { it.id !in updates } + updates.values,
            sheetLog = logEdit(part.sheetLog, before, changed + gone, now),
        )
    }

    /** Wie lange Änderungen am selben Blatt zu einem Verlaufseintrag zusammengefasst werden */
    private const val LOG_MERGE_MS = 30 * 60 * 1000L
    private const val LOG_MAX = 40

    private fun logEdit(
        log: List<SheetEdit>, before: List<SheetSection>, changes: List<SheetSection>, now: Long,
    ): List<SheetEdit> {
        var out = log
        changes.groupBy { it.sheet }.forEach { (sheet, list) ->
            val wasEmpty = before.none { it.sheet == sheet && !it.deleted }
            val instruments = if (sheet != "tabs") emptyList() else {
                val old = before.associateBy { it.id }
                list.flatMap { s ->
                    val prev = old[s.id]?.allParts.orEmpty()
                    s.allParts.filter { p -> prev.none { it.instrument == p.instrument && it.text == p.text } }
                        .map { it.instrument } +
                        prev.filter { p -> s.allParts.none { it.instrument == p.instrument } }.map { it.instrument }
                }.filter { it.isNotBlank() }.distinct()
            }
            val last = out.lastOrNull()
            out = if (last != null && last.sheet == sheet && now - last.at < LOG_MERGE_MS) {
                out.dropLast(1) + last.copy(at = now, instruments = (last.instruments + instruments).distinct())
            } else {
                out + SheetEdit(sheet, now, wasEmpty, instruments)
            }
        }
        return out.takeLast(LOG_MAX)
    }

    /** Überschrift eines Abschnitts: „Verse 1“, „Chorus 2“, „Intro“ … */
    fun title(all: List<SheetSection>, s: SheetSection): String {
        if (s.kind == "custom") {
            val label = s.label.trim().ifBlank { return "Abschnitt" }
            // Mehrere Teile mit gleichem eigenen Namen werden nummeriert („Prechorus 1“, „Prechorus 2“)
            val same = all.filter { it.kind == "custom" && it.label.trim().equals(label, ignoreCase = true) }
            return if (same.size > 1) "$label ${same.indexOfFirst { it.id == s.id } + 1}" else label
        }
        val name = KINDS.firstOrNull { it.first == s.kind }?.second ?: s.kind
        val same = all.filter { it.kind == s.kind }
        val single = s.kind in setOf("intro", "outro") && same.size == 1
        return if (single) name else "$name ${same.indexOfFirst { it.id == s.id } + 1}"
    }

    /** Tab-Spuren: Kennung → (Name, leere Saiten) */
    val TAB_PARTS = listOf(
        "rhythm" to "Rhythmus-Gitarre",
        "lead" to "Lead-Gitarre",
        "bass" to "Bass",
    )

    /** Kurze Namen für den Umschalter */
    val TAB_SHORT = mapOf("rhythm" to "Rhythmus", "lead" to "Lead", "bass" to "Bass")

    fun tabTemplate(instrument: String): String =
        (if (instrument == "bass") listOf("G", "D", "A", "E") else listOf("e", "B", "G", "D", "A", "E"))
            .joinToString("\n") { "$it|----------------|" }

    /** Platzhalter-Name für einen neuen eigenen Teil */
    const val CUSTOM_DEFAULT = "Eigener Teil"

    /**
     * Eigene Teil-Namen, die es in der Band gerade gibt (alle Songs, alle Blätter) –
     * als Vorschläge beim Anlegen. Verschwindet der letzte Teil mit dem Namen, fällt er weg.
     */
    fun customLabels(band: Band, extra: List<SheetSection> = emptyList()): List<String> =
        (band.myDemos + band.members.values.flatMap { it.demos })
            .flatMap { it.sections }.groupBy { it.id }.map { (_, l) -> l.maxBy { it.at } }
            .filter { !it.deleted }
            .let { saved -> saved.filter { s -> extra.none { it.id == s.id } } + extra }
            .filter { it.kind == "custom" }
            .map { it.label.trim() }
            .filter { it.isNotBlank() && it != CUSTOM_DEFAULT }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }

    val KINDS = listOf(
        "verse" to "Verse", "chorus" to "Chorus", "bridge" to "Bridge", "interlude" to "Interlude",
        "intro" to "Intro", "outro" to "Outro", "custom" to "Eigener Name",
    )

    /** Version erneut zur aktuellen machen (neuer Eintrag, alte bleiben erhalten). */
    fun restore(old: TrackUpload, newId: String, me: String, now: Long) =
        TrackUpload(newId, old.trackId, old.file, now, me, restoredFrom = old.id)

    /** Ältere Version wieder nach oben schieben (wird zur aktuellen, ohne Kopie; gewünscht 21.12.2026). */
    fun promote(mine: List<DemoPart>, demoId: String, uploadId: String, now: Long) =
        upsert(mine, demoId) { it.copy(promoted = it.promoted + (uploadId to now)) }

    /** Neue Versionen, mit denen alle Spuren wieder so klingen wie im Stand [snap]. */
    fun restoreSnapshot(view: DemoView, snap: DemoSnapshot, me: String, now: Long, newId: () -> String) =
        snap.picks.mapNotNull { (trackId, uploadId) ->
            val old = view.upload(uploadId) ?: return@mapNotNull null
            if (view.current[trackId]?.file?.id == old.file.id) return@mapNotNull null
            restore(old, newId(), me, now)
        }
}
