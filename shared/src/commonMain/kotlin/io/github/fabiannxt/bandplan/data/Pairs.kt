package io.github.fabiannxt.bandplan.data

/**
 * Paare (gewünscht 28.12.2026): eine „Band“ zu zweit, nur mit gemeinsamen Playlists und Musik-Schnittmenge.
 * Beide Personen benutzen **ein** Gerät: Der Partner ist ein Mitglied ohne eigenes Gerät
 * ([MemberState.local]) und steht nur hier, nie auf dem Server.
 *
 * Konten: Jede Person kann je ein Konto bei Spotify und TIDAL verbinden. Die Konten der Person, der das
 * Gerät gehört, heißen wie bisher „spotify“/„tidal“; die des Partners „spotify~<Band-ID>“. Dieser
 * Konto-Schlüssel steht überall, wo sonst der Dienst steht (Zugang, Verknüpfung, gewählte Playlists).
 */
object Pairs {
    const val PARTNER_ID = "partner"
    private const val SEP = '~'

    /** Wählbare Abstände für den Abgleich im Hintergrund (Minuten, 0 = aus) */
    val INTERVALS = listOf(15, 30, 60, 0)

    /** Ein Konto einer Person: [key] = Konto-Schlüssel, [service] = „spotify“ oder „tidal“ */
    data class Account(val key: String, val service: String, val person: String, val partner: Boolean)

    /** Dienst eines Konto-Schlüssels („spotify~abc“ → „spotify“) */
    fun service(account: String) = account.substringBefore(SEP)

    fun isPartner(account: String) = SEP in account

    /** Band-ID eines Partner-Kontos, sonst null */
    fun bandId(account: String): String? = account.substringAfter(SEP, "").ifEmpty { null }

    fun partnerAccount(service: String, bandId: String) = "$service$SEP$bandId"

    fun create(id: String, title: String, key: String, founderKey: String, server: DbServer?, partner: String) = Band(
        id = id, name = title, key = key, founderKey = founderKey, server = server, pair = true,
        members = mapOf(PARTNER_ID to MemberState(PARTNER_ID, partner, local = true)),
    )

    fun partner(band: Band): MemberState? = if (band.pair) band.members.values.firstOrNull { it.local } else null

    /** Den Beitrag des Partners ändern (bleibt auf diesem Gerät) */
    fun change(band: Band, change: (MemberState) -> MemberState): Band {
        val p = partner(band) ?: return band
        return band.copy(members = band.members + (p.id to change(p)))
    }

    /** Alle Konten, die in dieser Band möglich sind (ob verbunden oder nicht). Ohne Paar: nur meine. */
    fun accounts(band: Band, me: Profile): List<Account> {
        val services = listOf(MusicAuth.SPOTIFY, MusicAuth.TIDAL)
        val mine = services.map { Account(it, it, me.name, partner = false) }
        val p = partner(band) ?: return mine
        return mine + services.map { Account(partnerAccount(it, band.id), it, p.name, partner = true) }
    }

    /** Je Dienst ein Konto zum Suchen und Öffnen: meins, sonst das des Partners. */
    fun onePerService(accounts: List<Account>): List<Account> =
        accounts.sortedBy { it.partner }.distinctBy { it.service }

    /**
     * Welche gemeinsamen Playlists fehlen noch in welchem Konto? Jedes verbundene Konto bekommt jede
     * gemeinsame Playlist von selbst – außer sie wurde dort gelöst ([Band.linkOff]). Ergebnisse der
     * Schnittmenge werden nur auf Wunsch übertragen.
     */
    fun missingLinks(band: Band, me: Profile, connected: (String) -> Boolean): List<Pair<String, String>> {
        if (!band.pair) return emptyList()
        val keys = accounts(band, me).map { it.key }.filter(connected)
        if (keys.isEmpty()) return emptyList()
        val auto = Blends.autoLists(band)
        return Setlists.merge(band, me).filter { it.id !in auto }.flatMap { list ->
            keys.filter { k -> linkKey(list.id, k).let { it !in band.myLinks && it !in band.linkOff } }.map { list.id to it }
        }
    }

    /** Stand einer Liste, wie ihn [PlaylistLink.bandHash] merkt */
    fun listHash(list: SetlistView) = (list.title + list.songs.joinToString { it.key }).hashCode()

    /** Hintergrund: Seit dem letzten Abgleich weder dort ([stamp]) noch in BandPlan etwas geändert? */
    fun unchanged(link: PlaylistLink, list: SetlistView, stamp: String?) =
        stamp != null && stamp == link.stamp && listHash(list) == link.bandHash
}

/** Verknüpfung lösen; bei Paaren merken, damit sie nicht von selbst neu entsteht. */
fun Band.withoutLink(key: String): Band =
    copy(myLinks = myLinks - key, linkOff = if (pair) linkOff + key else linkOff)
