package io.github.fabiannxt.bandplan.data

import kotlinx.serialization.Serializable

/*
 * Musik-Schnittmenge (gewünscht 18.12.2026): Jedes Mitglied wählt Playlists aus Spotify oder TIDAL.
 * BandPlan zählt, wie viele Mitglieder einen Song haben, und bildet Listen „genau k“, „genau k+1“ …
 * Die Songlisten gehen verschlüsselt an die Band; angezeigt wird nur das Ergebnis.
 */

/** Mein Beitrag zu einer Schnittmenge. Die startende Person legt Titel und Genauigkeit fest. */
@Serializable
data class BlendPart(
    val id: String,
    val title: String = "",
    /** Genauigkeit: ab wie vielen Mitgliedern ein Song in eine Liste kommt (nur beim Start gesetzt) */
    val k: Int = 0,
    val created: Long = 0,
    /** Habe ich meine Playlists gewählt? */
    val joined: Boolean = false,
    /**
     * Kompakt je Song: „Titel, Künstler, Spotify-ID, TIDAL-ID“ und seit 0.17.4 „Cover-Adresse, Länge,
     * ISRC“, mit Tabulator getrennt (alte Stände; neu: [file])
     */
    val songs: List<String> = emptyList(),
    /**
     * Songliste als verschlüsselte Datei im Speicher (seit 21.12.2026, abgesprochen): keine
     * Größengrenze durch den Bandstand. Inhalt wie [songs], eine Zeile je Song.
     */
    val file: DemoFile? = null,
    /** Anzahl Songs (zur Anzeige, ohne die Datei zu laden) */
    val count: Int = 0,
    /** Gewählte Playlists (nur Namen, zur Anzeige) */
    val sources: List<String> = emptyList(),
    /** Gewählte Playlists als „Dienst|ID“ – damit „Meine Auswahl ändern“ sie vorab anhakt */
    val picks: List<String> = emptyList(),
    val at: Long = 0,
    val deleted: Boolean = false,
    /** Nur bei der startenden Person: Genauigkeit → automatisch gepflegte Setlist */
    val lists: Map<Int, String> = emptyMap(),
)

/** Ein Ergebnis-Song mit allen bekannten Kennungen. */
data class BlendSong(
    val title: String,
    val artist: String,
    val spotifyId: String?,
    val tidalId: String?,
    val count: Int,
    val coverUrl: String? = null,
    val durationMs: Long = 0,
    val isrc: String? = null,
    /** Wer den Song in seinen Playlists hat (Personen-IDs) */
    val who: List<String> = emptyList(),
)

/** Zusammengesetzte Ansicht einer Schnittmenge. */
data class BlendView(
    val id: String,
    val title: String,
    val k: Int,
    val starterId: String,
    val created: Long,
    /** Mitglieds-IDs, die schon gewählt haben */
    val joined: List<String>,
    /** Alle Songs mit Anzahl der Mitglieder, die ihn haben */
    val songs: List<BlendSong>,
    /** Genauigkeit → automatisch gepflegte Setlist */
    val lists: Map<Int, String> = emptyMap(),
    /** Personen, deren Songliste noch nicht geladen ist (Zahlen noch unvollständig) */
    val loading: Set<String> = emptySet(),
) {
    /** Listen „genau c Leute“ für c = k … Anzahl Teilnehmende (nur nicht leere) */
    val levels: List<Pair<Int, List<BlendSong>>>
        get() = (maxOf(k, 1)..maxOf(joined.size, 1)).reversed()
            .map { c -> c to songs.filter { it.count == c }.sortedBy { it.title.lowercase() } }
            .filter { it.second.isNotEmpty() }
}

/** Übereinstimmung zweier Personen: gemeinsame Songs und wie viele jede insgesamt hat. */
data class BlendPair(val a: String, val b: String, val shared: Int, val totalA: Int, val totalB: Int) {
    val percentA get() = Blends.percent(shared, totalA)
    val percentB get() = Blends.percent(shared, totalB)
}

object Blends {
    /** Alle Paare aller, die ihre Playlists gewählt haben; die meisten gemeinsamen Songs zuerst (gewünscht 23.12.2026). */
    fun pairs(v: BlendView): List<BlendPair> {
        val index = v.joined.withIndex().associate { (i, id) -> id to i }
        val n = v.joined.size
        val shared = Array(n) { IntArray(n) }
        v.songs.forEach { s ->
            val who = s.who.mapNotNull { index[it] }
            who.forEach { a -> who.forEach { b -> shared[a][b]++ } }
        }
        return (0 until n).flatMap { a ->
            (a + 1 until n).map { b -> BlendPair(v.joined[a], v.joined[b], shared[a][b], shared[a][a], shared[b][b]) }
        }.sortedByDescending { it.shared }
    }

    /** Songs je Genauigkeit: „genau n Leute“ für alle Teilnehmenden bis 2, auch mit 0 Songs (gewünscht 23.12.2026). */
    fun perLevel(v: BlendView): List<Pair<Int, Int>> {
        val counts = v.songs.groupingBy { it.count }.eachCount()
        return (v.joined.size downTo 2).map { it to (counts[it] ?: 0) }
    }

    /** Wer hat die meisten Songs, die sonst niemand hat? Bei Gleichstand mehrere; leer = keine. */
    fun mostUnique(v: BlendView): Pair<List<String>, Int> {
        val counts = v.songs.filter { it.count == 1 }.groupingBy { it.who.first() }.eachCount()
        val max = counts.values.maxOrNull() ?: 0
        return v.joined.filter { max > 0 && counts[it] == max } to max
    }

    /** „24 %“, „unter 1 %“ statt „0 %“, wenn es doch welche gibt. */
    fun percent(part: Int, total: Int): String = when {
        part <= 0 || total <= 0 -> "0 %"
        part * 100L < total -> "unter 1 %"
        else -> "${minOf(100L, (part * 200L + total) / (2L * total))} %"
    }

    /**
     * Höchstens so viele Songs je automatischer Setlist (gewünscht 23.12.2026, vorher 150). Die Listen liegen
     * im Bandstand der startenden Person, und der hat eine Grenze ([Sync.MAX_STATE]) – ein Song braucht
     * rund 500 Zeichen. Deshalb sind nur [AUTO_LIST_SURE] sicher, mehr gibt es, solange Platz ist.
     */
    const val AUTO_LIST_MAX = 400
    const val AUTO_LIST_SURE = 150

    /** Bis zu dieser Größe des Bandstands (Zeichen) kommen Songs über [AUTO_LIST_SURE] dazu … */
    const val STATE_FILL = 220_000
    /** … und ab dieser fallen sie wieder weg (Abstand, damit die Listen nicht hin und her springen). */
    const val STATE_FULL = 270_000

    /** Ungefährer Platz eines Setlist-Eintrags im verschlüsselten Bandstand (Zeichen), eher zu viel. */
    fun chars(s: SongInfo): Int {
        val text = listOf(s.key, s.key, s.title, s.artist, s.isrc, s.spotifyId, s.tidalId, s.coverUrl)
        return (text.sumOf { it?.encodeToByteArray()?.size ?: 0 } + 200) * 4 / 3
    }

    /**
     * Songs für eine automatische Setlist. [have] = Schlüssel, die schon drinstehen: Die bleiben, damit
     * verknüpfte Playlists ruhig bleiben. [room] = freie Zeichen für Songs über [AUTO_LIST_SURE];
     * [full] = Bandstand fast voll. Ergebnis: Songs und was von [room] übrig ist.
     */
    fun autoSongs(songs: List<SongInfo>, have: Set<String>, room: Int, full: Boolean): Pair<List<SongInfo>, Int> {
        val max = if (full) AUTO_LIST_SURE else AUTO_LIST_MAX
        val out = songs.filter { it.key in have }.take(max).toMutableList()
        var left = room
        for (s in songs) {
            if (out.size >= max) break
            if (s.key in have) continue
            if (out.size >= AUTO_LIST_SURE) {
                val need = chars(s)
                if (need > left) break
                left -= need
            }
            out += s
        }
        return out to left
    }

    /** Nur für Songs direkt im Bandstand (alte Stände/Tests); als Datei gibt es keine Grenze */
    const val MAX_SONGS = 1500

    /** Geladene Songlisten-Dateien (Datei-ID → Zeilen); lädt AppCore im Hintergrund. */
    val cache = kotlinx.coroutines.flow.MutableStateFlow<Map<String, List<String>>>(emptyMap())

    /** Meine Playlists für eine Schnittmenge höchstens einmal am Tag prüfen (gewünscht 24.12.2026) */
    const val CHECK_MS = 24 * 3_600_000L
    /** Nach einem Fehler schon früher wieder */
    const val RETRY_MS = 3_600_000L

    fun checkDue(last: BlendCheck?, now: Long) = last == null || now - last.at !in 0 until CHECK_MS

    /** Stehen in [new] andere Songs als in [old]? (Reihenfolge, Cover und Fassung zählen nicht) */
    fun songsChanged(old: List<String>, new: List<String>): Boolean {
        fun keys(lines: List<String>) = lines.map { l -> unpack(l).let { matchKey(it[0], it[1]) } }.toSet()
        return keys(old) != keys(new)
    }

    /** Alle Songs als Zeilen (doppelte nach Titel/Künstler entfernt), ohne Grenze. */
    fun packAll(songs: List<SongInfo>): List<String> = songs.distinctBy { matchKey(it.title, it.artist) }.map(::pack)

    /** Beitrag mit Songliste als Datei. */
    fun contributeFile(
        mine: List<BlendPart>, id: String, file: DemoFile, count: Int, sources: List<String>, now: Long,
        picks: List<String> = emptyList(),
    ): List<BlendPart> {
        val existing = mine.firstOrNull { it.id == id }
        val part = (existing ?: BlendPart(id)).copy(
            joined = true, songs = emptyList(), file = file, count = count, sources = sources, picks = picks, at = now,
        )
        return if (existing == null) mine + part else mine.map { if (it.id == id) part else it }
    }

    /** Ergebnis-Song als Setlist-Eintrag (Spotify/TIDAL-Kennungen bleiben erhalten). */
    fun songInfo(s: BlendSong) = SongInfo(
        key = s.spotifyId?.let { "spotify:$it" } ?: s.tidalId?.let { "tidal:$it" } ?: ("blend:" + matchKey(s.title, s.artist)),
        title = s.title,
        artist = s.artist,
        spotifyId = s.spotifyId,
        tidalId = s.tidalId,
        coverUrl = s.coverUrl,
        durationMs = s.durationMs,
        isrc = s.isrc,
    )

    fun pack(s: SongInfo): String =
        listOf(
            s.title.take(80), s.artist.take(60), s.spotifyId.orEmpty(), s.tidalId.orEmpty(),
            s.coverUrl.orEmpty(), if (s.durationMs > 0) "${s.durationMs}" else "", s.isrc.orEmpty(),
        ).joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }

    /** Songliste aus einer Version vor 0.17.4 (ohne Cover)? */
    fun withoutDetails(lines: List<String>) = lines.isNotEmpty() && lines.none { it.count { c -> c == '\t' } >= 6 }

    /** Cover, Länge und ISRC aus [songs] ergänzen; welche Songs es sind, ändert sich nicht. */
    fun addDetails(lines: List<String>, songs: List<SongInfo>): List<String> {
        val byKey = songs.groupBy { matchKey(it.title, it.artist) }
        return lines.map { line ->
            val f = unpack(line)
            val hits = byKey[matchKey(f[0], f[1])].orEmpty()
            val hit = hits.firstOrNull { it.coverUrl != null } ?: hits.firstOrNull()
            pack(
                SongInfo(
                    key = "", title = f[0], artist = f[1],
                    spotifyId = f[2].ifBlank { hit?.spotifyId.orEmpty() }, tidalId = f[3].ifBlank { hit?.tidalId.orEmpty() },
                    coverUrl = hit?.coverUrl, durationMs = hit?.durationMs ?: 0, isrc = hit?.isrc,
                ),
            )
        }
    }

    private fun unpack(line: String): List<String> = line.split('\t').let { it + List(7 - minOf(7, it.size)) { "" } }

    /**
     * Schlüssel zum Vergleichen über Fassungen und Dienste hinweg: Titel ohne Zusätze
     * („- Remastered 2011“, „(feat. …)“, „[Live]“) + erster Künstler, nur Buchstaben/Ziffern.
     */
    fun matchKey(title: String, artist: String): String {
        var t = title.lowercase()
        t = t.replace(Regex("\\s*[(\\[].*?[)\\]]"), "")
        t = t.substringBefore(" - ")
        t = t.replace(Regex("\\s(feat\\.?|ft\\.?|featuring)\\s.*"), "")
        val a = artist.lowercase().split(",", "&", " feat", " ft.", " x ", " and ", " und ").first()
        fun clean(s: String) = s.filter { it.isLetterOrDigit() }
        return clean(t) + "|" + clean(a)
    }

    fun start(mine: List<BlendPart>, id: String, title: String, k: Int, now: Long) =
        mine + BlendPart(id, title.trim(), k.coerceAtLeast(2), created = now, at = now)

    fun contribute(mine: List<BlendPart>, id: String, songs: List<SongInfo>, sources: List<String>, now: Long): List<BlendPart> {
        val packed = songs.distinctBy { matchKey(it.title, it.artist) }.take(MAX_SONGS).map(::pack)
        val existing = mine.firstOrNull { it.id == id }
        val part = (existing ?: BlendPart(id)).copy(joined = true, songs = packed, sources = sources, at = now)
        return if (existing == null) mine + part else mine.map { if (it.id == id) part else it }
    }

    fun delete(mine: List<BlendPart>, id: String, now: Long): List<BlendPart> {
        val existing = mine.firstOrNull { it.id == id }
        val part = (existing ?: BlendPart(id)).copy(deleted = true, songs = emptyList(), file = null, at = now)
        return if (existing == null) mine + part else mine.map { if (it.id == id) part else it }
    }

    /**
     * Automatische Setlist einer Schnittmenge: Song ([matchKey]) → wer ihn in seinen Playlists hat.
     * null = normale Setlist.
     */
    fun ownersOf(band: Band, me: Profile, listId: String): Map<String, List<String>>? =
        merge(band, me).firstOrNull { listId in it.lists.values }
            ?.songs?.associate { s -> matchKey(s.title, s.artist) to s.who.map { Persons.name(band, me, it) } }

    /** Setlists, die BandPlan aus Schnittmengen selbst pflegt (auch von gelöschten Schnittmengen). */
    fun autoLists(band: Band): Set<String> =
        (band.myBlends + band.members.values.flatMap { it.blends }).flatMap { it.lists.values }.toSet()

    /** Schnittmengen, für die ich (bzw. meine Person) noch keine Playlists gewählt habe. */
    fun waitingForMe(band: Band, me: Profile): List<BlendView> {
        val mine = Persons.canonical(band, me)[me.id] ?: me.id
        // Passive Mitglieder werden nicht gefragt (gewünscht 21.12.2026)
        if (me.demosOnly || Persons.isPassive(band, me, me.id)) return emptyList()
        return merge(band, me).filter { mine !in it.joined }
    }

    /** Alle Schnittmengen der Band (ich + Mitglieder), neueste zuerst. */
    fun merge(band: Band, me: Profile): List<BlendView> {
        // Verknüpfte Konten zählen als eine Person
        val person = Persons.canonical(band, me)
        val parts: List<Pair<String, BlendPart>> =
            (band.myBlends.map { me.id to it } + band.members.values.flatMap { m -> m.blends.map { m.id to it } })
                .map { (who, p) -> (person[who] ?: who) to p }
        return parts.groupBy { it.second.id }.mapNotNull { (id, all) ->
            if (all.any { it.second.deleted }) return@mapNotNull null
            val start = all.filter { it.second.k > 0 }.minByOrNull { it.second.created } ?: return@mapNotNull null
            val joined = all.filter { it.second.joined }
            // Je Song: wie viele verschiedene Mitglieder haben ihn?
            val byKey = LinkedHashMap<String, MutableList<Pair<String, List<String>>>>()
            joined.forEach { (who, p) ->
                val lines = p.songs.ifEmpty { p.file?.let { cache.value[it.id] }.orEmpty() }
                lines.forEach { line ->
                    val f = unpack(line)
                    byKey.getOrPut(matchKey(f[0], f[1])) { mutableListOf() } += who to f
                }
            }
            val songs = byKey.values.map { hits ->
                val f = hits.first().second
                BlendSong(
                    title = f[0],
                    artist = f[1],
                    spotifyId = hits.map { it.second[2] }.firstOrNull { it.isNotBlank() },
                    tidalId = hits.map { it.second[3] }.firstOrNull { it.isNotBlank() },
                    count = hits.map { it.first }.distinct().size,
                    who = hits.map { it.first }.distinct(),
                    coverUrl = hits.map { it.second[4] }.firstOrNull { it.isNotBlank() },
                    durationMs = hits.firstNotNullOfOrNull { it.second[5].toLongOrNull() } ?: 0,
                    isrc = hits.map { it.second[6] }.firstOrNull { it.isNotBlank() },
                )
            }
            BlendView(
                id = id,
                title = start.second.title,
                k = start.second.k,
                starterId = start.first,
                created = start.second.created,
                joined = joined.map { it.first }.distinct(),
                songs = songs,
                lists = start.second.lists,
                loading = joined.filter { (_, p) -> p.songs.isEmpty() && p.file != null && p.file.id !in cache.value }
                    .map { it.first }.toSet(),
            )
        }.sortedByDescending { it.created }
    }
}
