package io.github.fabiannxt.bandplan.ui

import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Funktionen kennenlernen (gewünscht 21.12.2026): Knopf neben dem Zahnrad → Funktion wählen →
 * kurze Anleitung Schritt für Schritt, mit „Ausprobieren“, das direkt an die Stelle springt.
 * Laufend pflegen (abgesprochen 21.12.2026): jede neue Funktion bekommt hier eine Anleitung,
 * geänderte Bedienung → Schritte anpassen.
 */
data class Guide(
    val title: String,
    val icon: ImageVector,
    /** Was ist das? (ein Satz) */
    val what: String,
    /** So geht's (Schritte) */
    val steps: List<String>,
    /** Wohin „Ausprobieren“ führt */
    val target: GuideTarget,
    /** Nur am PC sinnvoll */
    val computerOnly: Boolean = false,
)

enum class GuideTarget { HOME, CALENDAR, SETLISTS, DEMOS, IDEAS, TOGETHER, NEWS, SETTINGS }

val Guides = listOf(
    Guide(
        "Neuigkeiten und Verlauf", Icons.Default.Notifications,
        "Zeigt, was in deinen Bands passiert ist, auch das Vergangene.",
        listOf(
            "Unten „Neues“ oder oben die Glocke antippen.",
            "Ganz oben steht, was du noch beantworten oder ansehen kannst, darunter die Proben.",
            "Unter „Verlauf“ steht alles Bisherige, das Neueste zuerst. „Ältere anzeigen“ holt mehr.",
            "Einträge zu Songs, Ideen und Setlists öffnest du durch Antippen.",
            "Die Zahl zählt nur, was du noch nicht gesehen hast. Offene Proben bleiben oben stehen, bis du antwortest.",
        ),
        GuideTarget.NEWS,
    ),
    Guide(
        "Dateien hineinziehen", Instruments.Upload,
        "Am PC lädst du alles auch per Ziehen aus dem Explorer hoch.",
        listOf(
            "Song: Datei auf eine Spur ziehen = neue Aufnahme; daneben = BandPlan fragt nach Song und Spur.",
            "Songideen: auf die Liste ziehen = neue Idee, in eine offene Idee = neue Spur. Mehrere Dateien gehen auch.",
            "Profil- und Bandbild: Bild auf das alte Bild ziehen. Sicherung: Datei auf „Sicherung“ in den Einstellungen.",
        ),
        GuideTarget.IDEAS,
        computerOnly = true,
    ),
    Guide(
        "Songideen", Instruments.Record,
        "Kurze Schnipsel (Riff, Melodie, Basslinie) sammeln, gemeinsam ausbauen und zum Song machen.",
        listOf(
            "Demos öffnen → ganz oben „Songideen“.",
            "„+“ → aufnehmen oder Datei hochladen, dann einen Namen geben.",
            "Idee öffnen → „Spur dazu“: Die vorhandenen Spuren laufen beim Aufnehmen mit.",
            "Klingt die neue Spur verzögert? Regler „Versatz“ nach links schieben.",
            "In der Liste lange drücken und mehrere wählen → „Zusammenlegen“.",
            "Wird mehr daraus: Idee öffnen → „In Demo umwandeln“.",
        ),
        GuideTarget.IDEAS,
    ),
    Guide(
        "Zusammen aufnehmen", Instruments.Record,
        "Eure Handys werden zum Mehrspur-Aufnahmegerät: Jedes nimmt ein Instrument auf, BandPlan legt alles übereinander.",
        listOf(
            "Alle ins selbe WLAN – oder eine Person macht einen Hotspot an und die anderen verbinden sich damit. Internet braucht ihr dafür nicht.",
            "Demos → „Zusammen aufnehmen“ → eigenes Instrument wählen. Eine Person tippt „Sitzung starten“, die anderen „Beitreten“.",
            "Handy vor das eigene Instrument legen → „Soundcheck“: alle spielen kurz laut, bis überall „gut“ steht.",
            "Der große rote Knopf startet und stoppt alle Handys gleichzeitig. Der Bildschirm darf ausgehen.",
            "Wer die Sitzung leitet, kann vorzählen lassen, den Vorlauf einschalten (rettet die letzten 30 Sekunden vor dem Start) oder die ganze Probe mitschneiden.",
            "„Gute Stelle!“ merkt sich einen Moment. Er wird später zum Kommentar.",
            "Danach richtet BandPlan die Spuren aus. Aufnahme öffnen → anhören und mischen → „Behalten“ macht daraus eine Songidee oder Spuren einer Demo.",
            "Nicht Behaltenes bleibt nur auf dem Gerät der leitenden Person und lässt sich in den Papierkorb legen (30 Tage, unten auf der Seite). Lange drücken wählt mehrere aus.",
            "Hat jeder selbst auf Aufnahme gedrückt? Spuren in eine Songidee legen → Mischpult → „Mehr“ → „Spuren nach Klang ausrichten“.",
        ),
        GuideTarget.TOGETHER,
    ),
    Guide(
        "Klang einer Spur", Instruments.Mix,
        "Macht Aufnahmen sauberer und ausgewogener. Die Aufnahme selbst bleibt dabei unverändert.",
        listOf(
            "Mischpult abspielen → bei einer Spur „Klang“ antippen.",
            "„Vorschlag“ stellt alles passend zum Instrument ein. Mit „Original hören“ vergleichst du.",
            "Jedes Werkzeug hat einen Schalter. Antippen klappt seine Regler auf; ausgeschaltet merkt es sich die Werte.",
            "„Tiefen-Filter“ nimmt Brummen weg, „Hintergrund absenken“ macht Spielpausen leiser. Der Strich im Pegel ist die Grenze.",
            "„Übersprechen mindern“ macht andere Instrumente auf der Spur leiser. Klingt es künstlich, nimm weniger.",
            "„Klangregler“ ändert Bässe, Mitten und Höhen, „Gleichmäßiger“ gleicht laute und leise Stellen an.",
            "Deine Einstellungen merkt sich dieses Gerät je Aufnahme. Sie gelten auch für „Fertiger Mix“.",
        ),
        GuideTarget.DEMOS,
    ),
    Guide(
        "Wellenform und Taktgitter", Instruments.Mix,
        "Zeigt alle Spuren einer Songidee untereinander und hilft, sie genau auf den Takt zu legen.",
        listOf(
            "Songidee öffnen, oben bei „BPM?“ das Tempo angeben (auch 92,5) → „Wellenform“ aufklappen.",
            "Abspielen und „Eins hier“ tippen, wenn ein Takt beginnt. Mit − und + genau einstellen.",
            "„Größer“ und „Kleiner“ ändern den Ausschnitt, Ziehen verschiebt ihn, Antippen spielt ab der Stelle.",
            "„Verschieben“ einschalten, eine Spur an einem lauten Schlag anfassen und ziehen. Mit „Einrasten“ springt der Schlag auf die nächste Linie.",
            "Verschoben? „Rückgängig“ oder „Zurücksetzen“. Es gilt für die ganze Band, die Aufnahme selbst bleibt unverändert.",
        ),
        GuideTarget.IDEAS,
    ),
    Guide(
        "Songs: In Arbeit oder Fertig", Instruments.Mix,
        "Zeigt der ganzen Band, welche Songs fertig sind und an welchen ihr noch arbeitet.",
        listOf(
            "Demos → Song öffnen → oben „Als fertig markieren“; noch mal antippen macht es rückgängig.",
            "Mehrere auf einmal: in der Liste lange drücken, weitere antippen → „✓ Fertig“.",
            "Fertige Songs haben eine gefüllte Taste mit Haken, die anderen nur einen Rahmen.",
            "Über der Liste filtern: „Alle“, „In Arbeit“, „Fertig“.",
        ),
        GuideTarget.DEMOS,
    ),
    Guide(
        "Musik-Schnittmenge", Instruments.Note,
        "Findet Songs, die mehrere von euch in ihren Spotify- oder TIDAL-Playlists haben.",
        listOf(
            "Einstellungen → Musikdienste: Spotify oder TIDAL verbinden.",
            "Setlists öffnen → „+“ → „Neue Musik-Schnittmenge“.",
            "Name und Genauigkeit wählen (ab wie vielen Leuten ein Song zählt) → „Starten“.",
            "Eigene Playlists oder „♥ Lieblingssongs“ anhaken → „Beitragen“.",
            "Die anderen bekommen eine Nachricht. Die Karte oben zeigt, wer schon gewählt hat; je Genauigkeit entsteht automatisch eine Setlist (bis zu 400 Songs).",
            "Der Stift auf der Karte ändert jederzeit deine Playlists, Name und Genauigkeit; die Listen passen sich an.",
            "Änderungen in deinen Playlists übernimmt BandPlan höchstens einmal am Tag, wenn du die Setlists öffnest. Sofort: Stift → „Jetzt aktualisieren“.",
            "In jeder Liste steht bei den Songs, wer sie hat. Tipp auf ein Cover öffnet den Song in Spotify bzw. TIDAL.",
            "„Statistik“ zeigt, wie viele Songs es bei welcher Genauigkeit gibt (auch 0), und für jedes Paar die gemeinsamen Songs.",
        ),
        GuideTarget.SETLISTS,
    ),
    Guide(
        "Paar: Playlists zu zweit", Instruments.Note,
        "Gemeinsame Playlists und Musik-Schnittmenge für zwei. BandPlan braucht dafür nur eine Person.",
        listOf(
            "Bands verwalten → „Gründen“ → „Paar“ wählen, Namen der zweiten Person eingeben. Auch dafür braucht ihr einen Gründungscode.",
            "Startseite → „Eure Konten“: Beide verbinden dort Spotify, TIDAL oder beides, auf demselben Gerät.",
            "Zweites Spotify-Konto? Im Browser auf „Nicht du?“ tippen und mit dem anderen Konto anmelden.",
            "Playlists → „+“ → „Neue Liste“: Sie erscheint in allen verbundenen Konten. Ändern könnt ihr sie hier oder direkt in Spotify und TIDAL.",
            "Playlists → „+“ → „Neue Musik-Schnittmenge“: Beide wählen nacheinander Playlists oder „♥ Lieblingssongs“.",
            "Das Ergebnis öffnen → „In alle Konten“ macht daraus eine Playlist für euch beide.",
            "Einstellungen → „Abgleich im Hintergrund“: wie oft BandPlan am Handy abgleicht, wenn es zu ist (15, 30, 60 Minuten oder aus).",
            "Spotify lehnt ein Konto ab? Dann muss es erst freigeschaltet werden. Frag die Person, von der du BandPlan hast.",
        ),
        GuideTarget.HOME,
    ),
    Guide(
        "Neue Band und Gründungscode", Icons2.People,
        "Zum Gründen einer neuen Band brauchst du einen Gründungscode.",
        listOf(
            "Bands verwalten → „Gründen“ → Namen eingeben.",
            "Den Gründungscode eingeben, den du bekommen hast. Er gilt für eine Band und 7 Tage.",
            "Einladen wie immer: Die anderen tippen nur auf den Link.",
            "Code für jemand anderen: als Gründer Einstellungen → Band → „Datenbank“ → „Gründungscode erstellen“.",
        ),
        GuideTarget.SETTINGS,
    ),
    Guide(
        "Proben finden und vorschlagen", Icons2.Calendar,
        "Der Bandkalender zeigt, wann alle frei sind – nur „belegt“, nie warum.",
        listOf(
            "Einstellungen → Band → „Dein Kalender“: deine Zeiten hochladen.",
            "Startseite → Kalender: freie Zeiten aller sehen (Tag, Woche, Monat).",
            "Auf eine freie Zeit tippen → Probe vorschlagen. Alle stimmen zu, dann steht sie fest.",
        ),
        GuideTarget.CALENDAR,
    ),
    Guide(
        "Setlists mit Spotify/TIDAL", Instruments.Note,
        "Setlists gemeinsam planen und als Playlist in Spotify oder TIDAL abgleichen.",
        listOf(
            "Setlists öffnen → „+“ für eine neue Liste.",
            "Songs suchen und hinzufügen, mit den Pfeilen verschieben. Tipp aufs Cover öffnet den Song.",
            "„Als Playlist übernehmen“: Änderungen werden in beide Richtungen abgeglichen.",
        ),
        GuideTarget.SETLISTS,
    ),
    Guide(
        "Demos und Mischpult", Instruments.Mix,
        "Aufnahmen je Spur hochladen und alle Spuren zusammen abspielen.",
        listOf(
            "Demos öffnen → Song wählen oder neu anlegen.",
            "Bei einer Spur „+“ → aufnehmen oder Datei hochladen.",
            "„Mischpult“: alle Spuren gleichzeitig, mit Lautstärke, Stumm (M) und Solo (S).",
            "Unter jedem Regler zeigt ein Balken den Pegel. Gleiche Ø-Zahlen heißen: ungefähr gleich laut.",
            "Eine Spur ist zu leise? „Verstärkung“ macht sie bis zu 18 dB lauter (oder leiser). Wird die Zahl rot, ist es zu viel: Laute Stellen können dann verzerren.",
            "„Auto-Mix“ stellt die Verstärkung so ein, dass alle Spuren ähnlich laut sind. „Panning“ schiebt Spuren nach links oder rechts. „Fertiger Mix“ macht daraus eine einzige Datei zum Speichern oder Teilen.",
            "Deine Einstellungen merkt sich dieses Gerät je Aufnahme. Unter „Mehr“ übernimmst du sie aus einer anderen oder setzt sie zurück.",
            "Unten im Mischpult: Kommentare aller Spuren. Antippen springt zur Stelle, alle Spuren laufen weiter.",
            "„Loop“ (Aufnahme oder Mischpult): alles wiederholen oder beim Hören „Start hier“ und „Ende hier“ tippen, mit − und + genau einstellen. Mit BPM auch ganze Takte.",
            "Loop im Takt: Tempo angeben → im Loop bei „Einrasten“ „Takte“ oder „Schläge“ wählen, dann beim Hören einmal „Eins hier“ tippen, wenn ein Takt beginnt. Das gilt für die ganze Band.",
            "Beim Aufnehmen: „Metronom“ zählt vor oder klickt durchgehend im Tempo des Songs.",
            "Tonart und Tempo: oben im Song „Tonart?“ und „BPM?“ antippen.",
            "Verlauf einer Spur: ältere Version antippen → wird wieder aktuell (nach oben geschoben).",
        ),
        GuideTarget.DEMOS,
    ),
    Guide(
        "Kommentare und Unterhaltungen", Instruments.Comment,
        "Stellen in Aufnahmen kommentieren, darauf antworten und direkt hinspringen.",
        listOf(
            "Aufnahme abspielen → „Kommentar bei …“ hält die aktuelle Stelle fest.",
            "Unter Kommentar oder Notiz „Antworten“ tippen – so entsteht eine Unterhaltung. Die Person bekommt Bescheid.",
            "Schreib Zeiten wie 1:23 in den Text: Antippen spielt die Spur ab dieser Stelle, bei Notizen die Spur „Gesamt“.",
            "In den Notizen springt auch ein Tipp auf die Zeitmarke ▶ eines Kommentars in seine Spur.",
            "Eigene Antwort antippen = ändern oder löschen, fremde antippen = darauf antworten.",
            "Das Kästchen hakt die ganze Unterhaltung ab.",
        ),
        GuideTarget.DEMOS,
    ),
    Guide(
        "Audio-Notizen", Instruments.Record,
        "Kurze Sprach- oder Musiknotiz zu einem Song, für die ganze Band.",
        listOf(
            "Demos → Song → Notizen.",
            "„Audio-Notiz aufnehmen“ → aufnehmen, Text dazuschreiben, hochladen.",
            "Mit ▶ abspielen, mit dem Kästchen abhaken.",
        ),
        GuideTarget.DEMOS,
    ),
    Guide(
        "Konten verknüpfen (Handy + PC)", Icons2.People,
        "Zwei Konten derselben Person zählen als eine: eine Stimme, ein Kalender, ein Name.",
        listOf(
            "Startseite → Mitglieder aufklappen → dein anderes Konto antippen.",
            "„Das bin auch ich“ wählen.",
            "Am anderen Gerät die Nachricht in den Neuigkeiten mit „Ja, das bin ich“ bestätigen.",
        ),
        GuideTarget.HOME,
    ),
    Guide(
        "Passive Mitglieder", Icons2.People,
        "Machen alles mit, stimmen aber nicht ab und blockieren keine Probenzeiten.",
        listOf(
            "Nur Gründer und Co-Gründer: Startseite → Mitglieder → Person antippen.",
            "„Passives Mitglied (stimmt nicht ab)“ wählen – rückgängig mit „Wieder aktives Mitglied“.",
        ),
        GuideTarget.HOME,
    ),
    Guide(
        "Design wechseln", Icons2.Palette,
        "Zwei Stile mit gleichen Funktionen: „TE“ und „Klassisch“.",
        listOf("Einstellungen → Anzeige → Design wählen.", "Dort auch Hell/Dunkel und Signalfarbe."),
        GuideTarget.SETTINGS,
    ),
    Guide(
        "Outlook am PC", Icons2.Calendar,
        "Am PC liest BandPlan deinen Outlook-Kalender über einen Abo-Link; Proben gibt es als Datei.",
        listOf(
            "Einstellungen → Band → „Dein Kalender“ → hochladen → Outlook-Abo-Link einfügen (Anleitung im Fenster).",
            "Link ändern oder trennen: an derselben Stelle „Outlook-Link ändern“.",
            "Bei festen Proben in den Neuigkeiten: „Als Kalenderdatei“ → Datei per Doppelklick öffnen.",
            "Ändert sich die Probe, erinnert dich BandPlan, die Datei neu zu speichern.",
        ),
        GuideTarget.SETTINGS,
        computerOnly = true,
    ),
    Guide(
        "Updates", Icons2.Palette,
        "BandPlan schaut beim Öffnen (am PC auch stündlich) selbst nach neuen Versionen – oder sofort auf Knopfdruck.",
        listOf(
            "Gibt es eine neue Version, erscheint ein Hinweis (Handy: oben auf der Startseite, PC: Fenster).",
            "Sofort nachschauen: Einstellungen → Über BandPlan → „Nach Updates suchen“.",
            "Handy: „Herunterladen“ (oder Obtainium). PC: „Jetzt aktualisieren“ – BandPlan startet neu, Daten bleiben.",
        ),
        GuideTarget.SETTINGS,
    ),
)

/** Ein paar Symbole, die es in den Material-Grundsymbolen gibt */
private object Icons2 {
    val Calendar get() = Icons.Default.DateRange
    val People get() = Icons.Default.Person
    val Palette get() = Icons.Default.Settings
}

/** Auswahl der Funktion, dann die Anleitung. [onTry]: an die passende Stelle springen. */
@Composable
fun GuidesDialog(isComputer: Boolean, pair: Boolean = false, onTry: (GuideTarget) -> Unit, onClose: () -> Unit) {
    var open by remember { mutableStateOf<Guide?>(null) }
    val c = MaterialTheme.colorScheme
    val g = open
    if (g == null) {
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text("Funktionen kennenlernen") },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    Guides.filter { (!pair || it.target in PAIR_TARGETS) && (isComputer || !it.computerOnly) && (io.github.fabiannxt.bandplan.together.TOGETHER_UI || it.target != GuideTarget.TOGETHER) }.forEach { guide ->
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { open = guide }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(guide.icon, contentDescription = null, tint = c.primary, modifier = Modifier.size(24.dp))
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(guide.title, style = MaterialTheme.typography.titleSmall)
                                Text(guide.what, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onClose) { Text("Schließen") } },
        )
    } else {
        var step by remember(g) { mutableStateOf(0) }
        AlertDialog(
            onDismissRequest = onClose,
            icon = {
                androidx.compose.foundation.layout.Box(
                    Modifier.size(56.dp).clip(CircleShape).background(c.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) { Icon(g.icon, contentDescription = null, tint = c.primary, modifier = Modifier.size(36.dp)) }
            },
            title = { Text(g.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(g.what, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Schritt ${step + 1} von ${g.steps.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.primary,
                    )
                    Text(g.steps[step], style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    // Fortschritt als Punkte
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        g.steps.indices.forEach { i ->
                            androidx.compose.foundation.layout.Box(
                                Modifier.size(if (i == step) 10.dp else 7.dp).clip(CircleShape)
                                    .background(if (i == step) c.primary else c.outlineVariant),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                if (step < g.steps.size - 1) {
                    TextButton(onClick = { step++ }) { Text("Weiter") }
                } else {
                    TextButton(onClick = { onTry(g.target); onClose() }) { Text("Ausprobieren") }
                }
            },
            dismissButton = {
                TextButton(onClick = { if (step > 0) step-- else open = null }) { Text(if (step > 0) "Zurück" else "Übersicht") }
            },
        )
    }
}
