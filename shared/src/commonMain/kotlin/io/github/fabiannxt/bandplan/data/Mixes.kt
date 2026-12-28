package io.github.fabiannxt.bandplan.data

import kotlinx.serialization.Serializable

/*
 * Mischpult-Einstellungen je Aufnahme (gewünscht 28.12.2026): Lautstärke, Verstärkung, Panning und Stumm bleiben auf
 * diesem Gerät gemerkt. Sie werden nie geteilt; die Aufnahmen selbst bleiben unverändert.
 */

/** Einstellungen einer Spur; [name] hilft beim Übernehmen in eine andere Aufnahme. */
@Serializable
data class MixSetting(
    val name: String = "",
    val volume: Float = 1f,
    /** Verstärkung in dB */
    val gain: Float = 0f,
    /** −1 links .. 1 rechts */
    val pan: Float = 0f,
    val mute: Boolean = false,
    /** Klang-Werkzeuge */
    val fx: TrackFx = TrackFx(),
) {
    val untouched: Boolean get() = volume == 1f && gain == 0f && pan == 0f && !mute && fx == TrackFx()
}

/** Gemerkte Einstellungen eines Songs, einer Idee oder einer gemeinsamen Aufnahme (Spur-ID → Einstellung). */
@Serializable
data class SavedMix(
    val bandId: String,
    val title: String,
    val at: Long,
    val tracks: Map<String, MixSetting>,
)

object Mixes {
    /** So viele Aufnahmen werden gemerkt (älteste fallen weg) */
    private const val MAX = 300

    /** [now] zu [id] merken. Spuren, die gerade nicht im Mischpult sind, behalten ihre Einstellung. */
    fun put(all: Map<String, SavedMix>, id: String, bandId: String, title: String, now: Map<String, MixSetting>, at: Long): Map<String, SavedMix> {
        val tracks = (all[id]?.tracks.orEmpty() + now).filterValues { !it.untouched }
        if (tracks.isEmpty()) return all - id
        val next = all + (id to SavedMix(bandId, title, at, tracks))
        return if (next.size <= MAX) next else next.entries.sortedByDescending { it.value.at }.take(MAX).associate { it.key to it.value }
    }

    /** Einstellungen von [from] an [to] weitergeben (z. B. Aufnahme behalten); [ids] = alte → neue Spur-ID */
    fun copy(all: Map<String, SavedMix>, from: String, to: String, title: String, at: Long, ids: Map<String, String>? = null): Map<String, SavedMix> {
        val old = all[from] ?: return all
        val tracks = old.tracks.entries.mapNotNull { (id, s) ->
            val new = if (ids == null) id else ids[id] ?: return@mapNotNull null
            new to s
        }.toMap()
        return if (tracks.isEmpty()) all else put(all, to, old.bandId, title, tracks, at)
    }

    /**
     * Welche Einstellung von [source] passt zu welcher der [tracks] (ID, Name)? Gleiche Spur vor gleichem Namen vor
     * gleichem Instrument („Bass (Ben)“ und „Bass“). Mehrdeutiges bleibt weg.
     */
    fun match(tracks: List<Pair<String, String>>, source: SavedMix): Map<String, MixSetting> {
        fun plain(s: String) = s.substringBefore(" · ").trim().lowercase()
        fun kind(s: String) = plain(s).substringBefore(" (").trim()
        return tracks.mapNotNull { (id, name) ->
            val hit = source.tracks[id]
                ?: source.tracks.values.filter { plain(it.name) == plain(name) }.singleOrNull()
                ?: source.tracks.values.filter { kind(it.name) == kind(name) }.singleOrNull()
                    ?.takeIf { tracks.count { t -> kind(t.second) == kind(name) } == 1 }
            hit?.let { id to it }
        }.toMap()
    }
}
