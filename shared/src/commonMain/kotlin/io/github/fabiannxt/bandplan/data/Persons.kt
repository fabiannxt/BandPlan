package io.github.fabiannxt.bandplan.data

/**
 * Personen statt Konten (gewünscht 21.12.2026):
 * - **Verknüpfte Konten:** Zwei Konten derselben Person (z. B. Handy und PC) zählen als eine Person –
 *   bei Abstimmungen (eine Stimme, von welchem Gerät auch immer), im Kalender (Termine beider
 *   Geräte zusammen), bei der Musik-Schnittmenge und in der Mitgliederzahl. Eine Verknüpfung gilt
 *   nur, wenn **beide** Konten sie angeben – niemand kann sich einfach an jemanden „dranhängen“.
 * - **Passive Mitglieder:** können alles, müssen aber nicht abstimmen (z. B. Proben-Zustimmung)
 *   und blockieren keine Probenzeiten.
 */
object Persons {
    /** Konto-ID → ID der Person (kleinste ID der verknüpften Konten). */
    fun canonical(band: Band, me: Profile): Map<String, String> {
        val link = mapOf(me.id to band.myLinkedTo) + band.members.mapValues { it.value.linkedTo }
        val out = HashMap<String, String>()
        link.keys.forEach { id -> out[id] = id }
        link.forEach { (a, b) ->
            if (b != null && link[b] == a) {
                val c = minOf(a, b)
                out[a] = c
                out[b] = c
            }
        }
        return out
    }

    /** Meine Namen (auch der meines verknüpften Kontos) – @Erwähnungen gelten für beide. */
    fun myNames(band: Band, me: Profile): List<String> =
        listOfNotNull(me.name, partner(band, me, me.id)?.let { band.members[it]?.name }).distinct()

    /** Wurde ich (unter einem meiner Namen) erwähnt? */
    fun mentionsMe(band: Band, me: Profile, text: String) = myNames(band, me).any { Demos.mentions(text, it) }

    /** Wer möchte sein Konto mit meinem verknüpfen (hat mich gewählt, ich ihn noch nicht)? */
    fun linkRequests(band: Band, me: Profile): List<MemberState> =
        band.members.values.filter { it.linkedTo == me.id && band.myLinkedTo != it.id }

    /** Mit wem ist dieses Konto gegenseitig verknüpft? */
    fun partner(band: Band, me: Profile, id: String): String? {
        val c = canonical(band, me)
        return c.keys.firstOrNull { it != id && c[it] == c[id] }
    }

    fun isPassive(band: Band, me: Profile, id: String): Boolean {
        val passive = band.info?.passive.orEmpty()
        if (id in passive) return true
        return partner(band, me, id)?.let { it in passive } == true
    }

    /** Name einer Person: bei verknüpften Konten der kürzere Name (meist ohne „(PC)“). */
    fun name(band: Band, me: Profile, id: String): String {
        val names = listOfNotNull(
            if (id == me.id) me.name else band.members[id]?.name,
            partner(band, me, id)?.let { p -> if (p == me.id) me.name else band.members[p]?.name },
        )
        return names.minByOrNull { it.length } ?: "?"
    }

    /**
     * Wer zählt im Kalender (Konflikte, freie Zeiten): je Person ein Eintrag mit den belegten
     * Zeiten aller ihrer Konten. Ohne Demo-Zweitgeräte und ohne passive Mitglieder.
     * Ich stehe als „Du“ vorne.
     */
    fun calendarPeople(band: Band, me: Profile, meLabel: String = "Du"): List<Pair<String, List<Busy>>> {
        val c = canonical(band, me)
        val mine = c[me.id]
        val accounts = listOf(Triple(me.id, "Du", band.myBusy)) +
            band.calendarMembers.map { Triple(it.id, it.name, it.busy) }
        return accounts
            .filter { (id, _, _) -> !isPassive(band, me, id) }
            .groupBy { c[it.first] ?: it.first }
            .map { (person, list) ->
                val label = if (person == mine) meLabel else name(band, me, list.first().first)
                label to list.flatMap { it.third }
            }
    }
}
