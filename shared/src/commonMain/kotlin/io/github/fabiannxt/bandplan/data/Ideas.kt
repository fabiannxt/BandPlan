package io.github.fabiannxt.bandplan.data

/*
 * Songideen (gewünscht 21.12.2026): kleine Schnipsel (Riffs, Melodien, Basslinien), die die ganze
 * Band anhören, ergänzen, zusammenlegen und in eine Demo umwandeln kann.
 *
 * Eine Idee ist aufgebaut wie eine Demo ([DemoPart]): Jedes Mitglied schreibt nur seinen Teil
 * ([Band.myIdeas], [MemberState.ideas]); Spuren, Notizen und Kommentare werden genauso
 * zusammengeführt. Die Kennung beginnt mit [PREFIX] – daran erkennt die App eine Idee.
 *
 * Zusammenlegen: Die Quell-Idee zeigt mit [DemoPart.movedTo] auf die Ziel-Idee. Beim Lesen landen
 * alle Teile beim Ziel – auch eine Spur, die jemand ohne Netz noch an die alte Idee gehängt hat.
 */
object Ideas {
    const val PREFIX = "idea-"
    private const val TO_DEMO = "demo:"

    fun isIdea(id: String) = id.startsWith(PREFIX)

    /** Dieselbe Band, aber mit den Ideen an der Stelle der Demos (für die Funktionen in [Demos]). */
    fun asDemos(band: Band): Band = band.copy(
        myDemos = band.myIdeas,
        members = band.members.mapValues { (_, m) -> m.copy(demos = m.ideas) },
    )

    /** Alle Ideen der Band, neueste zuerst. */
    fun merge(band: Band, me: Profile): List<DemoView> {
        val all = band.myIdeas + band.members.values.flatMap { it.ideas }
        if (all.isEmpty()) return emptyList()
        val moved = all.filter { it.movedTo.isNotEmpty() }.groupBy { it.id }
            .mapValues { (_, l) -> l.maxBy { it.movedAt }.movedTo }

        /** Wo liegt die Idee jetzt? null = in eine Demo umgewandelt */
        fun home(id: String): String? {
            val seen = LinkedHashSet<String>()
            var cur = id
            while (true) {
                val next = moved[cur] ?: return cur
                if (next.startsWith(TO_DEMO)) return null
                // Zwei haben gleichzeitig A → B und B → A zusammengelegt: bei allen dieselbe wählen
                if (!seen.add(cur)) return seen.toList().dropWhile { it != cur }.min()
                cur = next
            }
        }

        fun place(parts: List<DemoPart>) = parts.mapNotNull { p ->
            val to = home(p.id) ?: return@mapNotNull null
            if (to == p.id) p
            // Titel, Ersteller und Löschung gelten nur für die Quelle, nicht für das Ziel
            else p.copy(id = to, created = 0, title = "", titleAt = 0, deletedAt = 0)
        }
        val placed = band.copy(
            myDemos = place(band.myIdeas),
            members = band.members.mapValues { (_, m) -> m.copy(demos = place(m.ideas)) },
        )
        return Demos.merge(placed, me).sortedByDescending { it.created }
    }

    /**
     * Neue Idee mit ihrer ersten Aufnahme. Die Spur heißt wie die Idee und steht
     * nach dem Zusammenlegen in der Reihenfolge des Anlegens.
     */
    fun create(
        mine: List<DemoPart>, id: String, title: String, trackId: String, upload: TrackUpload, now: Long,
        notes: List<DemoNote> = emptyList(),
    ): List<DemoPart> = mine + DemoPart(
        id = id, created = now, title = title, titleAt = now,
        tracks = mapOf(trackId to TrackDef(trackId, title, "note", now / 1000.0, now)),
        uploads = listOf(upload),
        notes = notes,
    )

    /** Ideen [sources] in [target] aufgehen lassen. */
    fun mergeInto(mine: List<DemoPart>, target: String, sources: List<String>, now: Long): List<DemoPart> =
        sources.filter { it != target }.fold(mine) { acc, id -> move(acc, id, target, now) }

    /** Idee ist jetzt die Demo [demoId] und verschwindet aus der Sammlung. */
    fun markConverted(mine: List<DemoPart>, id: String, demoId: String, now: Long) = move(mine, id, TO_DEMO + demoId, now)

    private fun move(mine: List<DemoPart>, id: String, to: String, now: Long): List<DemoPart> =
        if (mine.any { it.id == id }) mine.map { if (it.id == id) it.copy(movedTo = to, movedAt = now) else it }
        else mine + DemoPart(id, movedTo = to, movedAt = now)

    /**
     * Demo aus einer Idee: eine Spur wird die Gesamtspur, mehrere werden je eine eigene Spur.
     * Aufnahmen (dieselben Dateien), Kommentare, Notizen, Antworten, Versatz und „Eins“ gehen mit;
     * „von …“ bleibt.
     */
    fun toDemo(idea: DemoView, demoId: String, now: Long): DemoPart {
        val used = idea.tracks.filter { idea.current[it.id] != null }
        val single = used.singleOrNull()
        val tracks = if (single != null) Demos.defaultTracks(now) else {
            Demos.defaultTracks(now).take(1) + used.mapIndexed { i, t -> t.copy(order = i + 1.0, at = now) }
        }
        val ids = used.map { it.id }.toSet()
        val uploads = idea.uploads.filter { it.trackId in ids }
            .map { if (single != null) it.copy(trackId = Demos.MIX) else it }
        val uploadIds = uploads.map { it.id }.toSet()
        return DemoPart(
            id = demoId, created = now, title = idea.title, titleAt = now,
            tracks = tracks.associateBy { it.id },
            uploads = uploads,
            comments = idea.comments.filter { it.uploadId in uploadIds },
            notes = idea.notes,
            songKey = idea.songKey, songKeyAt = if (idea.songKey.isEmpty()) 0 else now,
            bpm = (Demos.fineBpm(idea.bpm) + 50) / 100, bpmFine = Demos.fineBpm(idea.bpm),
            bpmAt = if (idea.bpm <= 0) 0 else now,
            promoted = idea.promoted.filterKeys { it in uploadIds },
            offsets = idea.offsets.filter { it.key in uploadIds && it.value != 0L }.mapValues { OffsetMark(it.value, now) },
            // Antworten auf weggefallene Kommentare blendet Demos.merge aus
            replies = idea.replies,
            downbeats = idea.downbeats.filterKeys { it in uploadIds },
        )
    }

    /** Darf [memberId] diese Spur löschen? Wer sie hochgeladen hat, sonst Gründer/Co-Gründer. */
    fun canDeleteTrack(band: Band, idea: DemoView, trackId: String, memberId: String, pub: String): Boolean =
        band.roleOf(pub) != Role.MEMBER || idea.historyOf(trackId).all { it.by == memberId }
}
