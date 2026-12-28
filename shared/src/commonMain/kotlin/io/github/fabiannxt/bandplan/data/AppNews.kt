package io.github.fabiannxt.bandplan.data

import io.github.fabiannxt.bandplan.ui.GuideTarget

/**
 * „Neu in BandPlan“ auf der Startseite (gewünscht 21.12.2026). Bei jedem Release hier die neuen
 * Funktionen eintragen (Version, Wichtigkeit, kurzer Titel, ein Satz „wie benutzen“).
 * Angezeigt wird alles, was seit der zuletzt gelesenen Version dazukam – wer zwei Versionen auf
 * einmal überspringt, sieht beide. Sortiert nach Wichtigkeit (3 = groß, 1 = klein).
 * Angezeigt werden nur die für Nutzer wichtigsten (Wichtigkeit 3, höchstens [MAX_SHOWN]) –
 * gewünscht 21.12.2026. Kleinere Einträge (1–2) bleiben als Merkliste hier stehen.
 */
object AppNews {
    data class Entry(
        val version: String,
        val importance: Int,
        val title: String,
        val text: String,
        /** Wohin „Ausprobieren“ führt */
        val target: GuideTarget = GuideTarget.HOME,
    )

    const val MAX_SHOWN = 4

    /** Nur solange „Zusammen aufnehmen“ eingeschaltet ist */
    private val together = listOf(
        Entry("0.18.5", 3, "Zusammen aufnehmen",
            "Demos → „Zusammen aufnehmen“: Alle Handys der Band nehmen gleichzeitig auf, jedes sein Instrument. BandPlan richtet die Spuren aus.",
            GuideTarget.TOGETHER),
        Entry("0.18.5", 3, "Auto-Mix und Mix als Datei",
            "Im Mischpult: „Auto-Mix“ macht alle Spuren ähnlich laut, „Fertiger Mix“ macht aus allen Spuren eine Datei.",
            GuideTarget.DEMOS),
        Entry("0.18.5", 3, "Klang je Spur",
            "Im Mischpult „Klang“ antippen: Brummen entfernen, Hintergrund absenken, Bässe und Höhen regeln und mehr.",
            GuideTarget.DEMOS),
        Entry("0.18.5", 2, "Nach Klang ausrichten",
            "Mischpult → „Mehr“ → „Spuren nach Klang ausrichten“: schiebt Spuren passend, die gleichzeitig im selben Raum entstanden sind.",
            GuideTarget.IDEAS),
    )

    val entries = (if (io.github.fabiannxt.bandplan.together.TOGETHER_UI) together else emptyList()) + listOf(
        Entry("0.19.0", 3, "BandPlan für Paare",
            "Bands verwalten → „Gründen“ → „Paar“: gemeinsame Playlists und Musik-Schnittmenge zu zweit, beide Konten auf einem Gerät."),
        Entry("0.18.4", 3, "Neuigkeiten mit Verlauf",
            "Unter „Neues“ siehst du jetzt auch alles Vergangene. Die Zahl zeigt nur, was du noch nicht gesehen hast.",
            GuideTarget.NEWS),
        Entry("0.18.3", 3, "Wellenform mit Taktgitter",
            "Songidee öffnen → „Wellenform“. Mit „Verschieben“ ziehst du eine Spur auf den Takt, auf Wunsch rastet sie ein.",
            GuideTarget.IDEAS),
        Entry("0.18.3", 3, "Kommentare im Mischpult",
            "Unter den Spuren stehen jetzt alle Kommentare. Antippen spielt die Stelle mit allen Spuren zusammen.",
            GuideTarget.DEMOS),
        Entry("0.18.3", 2, "Schnittmengen bleiben aktuell",
            "Änderungen in deinen Playlists übernimmt BandPlan einmal am Tag, wenn du die Setlists öffnest."),
        Entry("0.18.3", 1, "Tempo mit Komma", "Beim Tempo gehen jetzt auch Werte wie 92,5 BPM."),
        Entry("0.18.3", 2, "Längere Schnittmengen-Listen",
            "Die automatischen Setlists einer Musik-Schnittmenge fassen jetzt bis zu 400 statt 150 Songs.",
            GuideTarget.SETLISTS),
        Entry("0.18.2", 2, "Songs je Genauigkeit",
            "Setlists → Musik-Schnittmenge aufklappen → „Statistik“: zeigt, wie viele Songs genau 2, 3, 4 … von euch haben.",
            GuideTarget.SETLISTS),
        Entry("0.18.0", 3, "Wer mit wem? Statistik zur Schnittmenge",
            "Setlists → Musik-Schnittmenge aufklappen → „Statistik“: für jedes Paar die gemeinsamen Songs und Prozente.",
            GuideTarget.SETLISTS),
        Entry("0.17.8", 2, "Update-Hinweis beim Öffnen",
            "BandPlan schaut jetzt wirklich bei jedem Öffnen nach neuen Versionen und zeigt sie ganz oben auf der Startseite."),
        Entry("0.17.7", 3, "Auf Kommentare antworten",
            "Unter jedem Kommentar und jeder Notiz: „Antworten“. So entsteht eine Unterhaltung, und die Person bekommt Bescheid.",
            GuideTarget.DEMOS),
        Entry("0.17.7", 3, "Zeiten antippen",
            "Schreib „1:23“ in einen Kommentar, eine Antwort oder Notiz: Antippen spielt die passende Spur ab dieser Stelle.",
            GuideTarget.DEMOS),
        Entry("0.17.7", 3, "Loop im Takt",
            "Tempo angegeben? Dann im Loop bei „Einrasten“ „Takte“ oder „Schläge“ wählen und einmal „Eins hier“ tippen.",
            GuideTarget.DEMOS),
        Entry("0.17.6", 3, "Metronom beim Aufnehmen",
            "Beim Aufnehmen „Metronom“ wählen: nur vorzählen oder durchgehend klicken, im Tempo des Songs.", GuideTarget.DEMOS),
        Entry("0.17.6", 3, "Genauer Loop, auch für einzelne Aufnahmen",
            "Aufnahme oder Mischpult abspielen → „Loop“. Start und Ende mit − und + fein einstellen oder ganze Takte wählen.",
            GuideTarget.DEMOS),
        Entry("0.17.6", 2, "Wer hat den Song?",
            "In den Setlists einer Musik-Schnittmenge steht unter jedem Song, wer ihn in seinen Playlists hat.", GuideTarget.SETLISTS),
        Entry("0.17.5", 3, "Loop im Mischpult",
            "Song oder Songidee mit mehreren Spuren → Mischpult ▶ → „Loop“: wiederholt alles oder die Stelle zwischen Start und Ende.",
            GuideTarget.DEMOS),
        Entry("0.17.5", 3, "Tonart und Tempo",
            "Im Song, in der Songidee und bei den Notizen: „Tonart?“ und „BPM?“ antippen. Tempo unbekannt? Einfach im Takt tippen.",
            GuideTarget.DEMOS),
        Entry("0.17.5", 2, "Dateien am PC hineinziehen",
            "Am PC: Tonspuren, Songideen, Profilbilder und Sicherungen einfach aus dem Explorer an die passende Stelle ziehen."),
        Entry("0.17.4", 3, "Songideen",
            "Demos → ganz oben „Songideen“: Riff oder Melodie aufnehmen, die Band spielt Spuren dazu – daraus wird eine Demo.",
            GuideTarget.IDEAS),
        Entry("0.17.4", 3, "Songs als „Fertig“ markieren",
            "Song öffnen → oben „Als fertig markieren“. In der Demo-Liste siehst du es sofort und kannst danach filtern.",
            GuideTarget.DEMOS),
        Entry("0.17.4", 2, "Setlists besser lesbar",
            "Titel und Interpret stehen jetzt in voller Breite unter Cover und Tasten.", GuideTarget.SETLISTS),
        Entry("0.17.4", 2, "Schnittmenge mit Covern",
            "Cover auch in Schnittmengen, ein Tipp darauf öffnet den Song. Neu anlegen über „+“ auf der Setlist-Seite.",
            GuideTarget.SETLISTS),
        Entry("0.17.4", 1, "Neu verbinden mit einem Tipp",
            "Läuft die Anmeldung bei Spotify/TIDAL ab, steht der Knopf „Neu verbinden“ in den Neuigkeiten.", GuideTarget.NEWS),
        Entry("0.17.3", 2, "Nach Updates suchen",
            "Einstellungen → Über BandPlan → „Nach Updates suchen“ schaut sofort nach einer neuen Version."),
        Entry("0.17.1", 3, "Funktionen kennenlernen",
            "Startseite oben: das ⓘ neben dem Zahnrad – Funktion wählen, Schritt-für-Schritt-Anleitung, „Ausprobieren“."),
        Entry("0.17.1", 3, "Update-Hinweis",
            "Beim Öffnen schaut BandPlan, ob es eine neue Version gibt, und zeigt sie oben auf der Startseite."),
        Entry("0.17.1", 1, "Konten verknüpfen klappt rund",
            "Verknüpfte Konten (Handy + PC) teilen Kalender-Status, Playlists und @Erwähnungen – nichts doppelt."),
        Entry("0.17.1", 2, "Schnittmenge bearbeiten",
            "Stift auf der Karte der Schnittmenge: „Name / Genauigkeit ändern“; die Setlists passen sich an."),
        Entry("0.17.1", 1, "Großer Bildschirm",
            "Am PC steht das Menü fest links, Leisten unten bleiben mittig, der Kalender wird breiter."),
        Entry("0.17.1", 1, "Speicher-Aufteilung",
            "Demos → Speicher antippen: wie viel Aufnahmen, Audio-Notizen, Schnittmengen und jeder Song belegen."),
        Entry("0.17.1", 1, "Mitglieder sortiert",
            "Die Mitgliederliste ist nach Rang sortiert (Gründer, Co-Gründer, Mitglied, passiv), darin alphabetisch."),
        Entry("0.17.0", 3, "Musik-Schnittmenge",
            "Setlists → „+“ → „Neue Musik-Schnittmenge“: Alle wählen Playlists aus Spotify/TIDAL, BandPlan findet gemeinsame Songs."),
        Entry("0.17.0", 3, "Konten verknüpfen und passive Mitglieder",
            "Mitglied antippen → „Das bin auch ich“ für Handy + PC; Gründer können Mitglieder passiv stellen."),
        Entry("0.17.0", 2, "Audio-Notizen",
            "Song → Notizen → „Audio-Notiz aufnehmen“: kurze Aufnahme mit Text, abhakbar."),
        Entry("0.17.0", 2, "Klassisches Design",
            "Einstellungen → Anzeige → Design: „Klassisch“ oder „TE“ – gleiche Funktionen, anderer Look."),
        Entry("0.17.0", 1, "Neuigkeiten an Song-Kacheln",
            "Jede Song-Kachel zeigt, wie viel neu ist („3 neu“)."),
    )

    /** Versionen vergleichen („0.17.1“ > „0.17.0“). */
    fun newer(a: String, b: String): Boolean {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /**
     * Was ist neu seit [seen] (zuletzt gelesen) bis [current] (installiert)? Leeres [seen]
     * (neu installiert): nur die aktuelle Version. Wichtiges zuerst, darin neueste Version zuerst.
     */
    fun since(seen: String, current: String): List<Entry> =
        entries.filter { e ->
            e.importance >= 3 && !newer(e.version, current) &&
                (if (seen.isBlank()) e.version == latest(current) else newer(e.version, seen))
        }.sortedWith { a, b -> if (newer(a.version, b.version)) -1 else if (newer(b.version, a.version)) 1 else 0 }
            .take(MAX_SHOWN)

    /** Neueste Version mit Einträgen, die nicht neuer als [current] ist. */
    fun latest(current: String): String =
        entries.filter { it.importance >= 3 }.map { it.version }.filter { !newer(it, current) }.maxWithOrNull { a, b -> if (newer(a, b)) 1 else if (newer(b, a)) -1 else 0 } ?: current
}
